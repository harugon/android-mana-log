package com.harugon.manalog.data.usage

import androidx.room.withTransaction
import com.harugon.manalog.data.local.CollectionStateEntity
import com.harugon.manalog.data.local.ManaLogDatabase
import com.harugon.manalog.data.local.UsageSessionEntity
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.data.repository.ManaLogRepository
import com.harugon.manalog.domain.logic.ProcessorState
import com.harugon.manalog.domain.logic.TimeInterval
import com.harugon.manalog.domain.logic.TrackingWindow
import com.harugon.manalog.domain.logic.UsageEventProcessor
import com.harugon.manalog.domain.model.CoverageStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 使用状況イベントを取得して Room に永続化する（仕様 5.1 / 5.2）。
 *
 * - 前回のチェックポイント（取得終了時刻の5分前）から再取得し、その時点のアプリ状態を復元して処理する。
 * - 区間は「アプリ＋開始時刻」の一意キーで upsert するため、再取得しても二重計上しない。
 * - 区間の保存・計測区間（coverage）・チェックポイント更新は同一トランザクションで行う。
 * - 画面からの即時取得と定期Workerの取得は同じ Mutex で排他する。
 */
class UsageCollector(
    private val db: ManaLogDatabase,
    private val repository: ManaLogRepository,
    private val settingsRepository: SettingsRepository,
    private val usageAccess: UsageAccess,
    private val processor: UsageEventProcessor = UsageEventProcessor(),
) {
    sealed interface Result {
        data class Success(val sessions: Int, val status: CoverageStatus) : Result
        data object NotReady : Result
        data object NoPermission : Result
        data class Failed(val error: Throwable) : Result
    }

    private val stateDao = db.collectionStateDao()
    private val usageDao = db.usageSessionDao()

    suspend fun collect(now: Long = System.currentTimeMillis()): Result = mutex.withLock {
        withContext(Dispatchers.IO) { collectLocked(now) }
    }

    private suspend fun collectLocked(now: Long): Result {
        val settings = settingsRepository.current()
        if (!settings.onboardingCompleted) return Result.NotReady
        val row = stateDao.get()

        if (!usageAccess.hasPermission()) {
            stateDao.upsert(
                (row ?: emptyState()).copy(lastAttemptAt = now, coverageStatus = CoverageStatus.NO_PERMISSION.name)
            )
            return Result.NoPermission
        }

        val setupAt = settings.setupAt ?: now
        var checkpoint = row?.checkpointAt ?: maxOf(setupAt, now - TRUST_WINDOW_MILLIS)
        var state = ProcessorState.decode(row?.checkpointPayload)
        var clockAnomaly = false

        // 端末時刻が巻き戻された：未来側の区間は異常として破棄し、現在から計測し直す
        if (now < checkpoint - CLOCK_TOLERANCE_MILLIS) {
            clockAnomaly = true
            checkpoint = now
            state = ProcessorState()
        }
        // OSのイベント保存期間を超えた可能性がある：信頼できる範囲だけ再取得し、それ以前は未計測のまま
        if (now - checkpoint > TRUST_WINDOW_MILLIS) {
            checkpoint = now - TRUST_WINDOW_MILLIS
            state = ProcessorState()
        }

        val apps = db.trackedAppDao().getAll()
        val windows = apps
            .filter { it.enabled || (it.disabledAt != null && it.disabledAt > checkpoint) }
            .map { TrackingWindow(it.packageName, it.registeredAt, if (it.enabled) null else it.disabledAt) }

        val events = try {
            usageAccess.queryEvents(checkpoint, now, windows.map { it.packageName }.toSet())
        } catch (e: SecurityException) {
            stateDao.upsert((row ?: emptyState()).copy(lastAttemptAt = now, coverageStatus = CoverageStatus.NO_PERMISSION.name))
            return Result.NoPermission
        } catch (e: Exception) {
            stateDao.upsert((row ?: emptyState()).copy(lastAttemptAt = now, coverageStatus = CoverageStatus.ERROR.name))
            return Result.Failed(e)
        }

        val settleAt = maxOf(checkpoint, now - REFETCH_MILLIS)
        val result = processor.process(state, events, windows, queryEnd = now, settleAt = settleAt)
        val status = if (apps.none { it.enabled }) CoverageStatus.NO_APPS else CoverageStatus.OK

        db.withTransaction {
            if (clockAnomaly) usageDao.deleteFutureSessions(now)
            usageDao.markOpenAsCut()
            for (s in result.sessions) {
                val existing = usageDao.findByKey(s.sourceKey)
                if (existing == null) {
                    usageDao.insert(
                        UsageSessionEntity(
                            packageName = s.packageName,
                            startAt = s.start,
                            endAt = s.end,
                            quality = s.quality.name,
                            sourceEventKey = s.sourceKey,
                            updatedAt = now,
                        )
                    )
                } else {
                    usageDao.updateEnd(existing.id, s.end, s.quality.name, now)
                }
            }
            repository.addCoverage(TimeInterval(checkpoint, now), clipEnd = now)
            stateDao.upsert(
                CollectionStateEntity(
                    lastSuccessAt = now,
                    lastAttemptAt = now,
                    checkpointAt = settleAt,
                    checkpointPayload = result.settledState.encode(),
                    coverageStatus = status.name,
                )
            )
        }
        return Result.Success(result.sessions.size, status)
    }

    /** 計測を現在時刻からやり直す（履歴削除後など） */
    suspend fun resetCheckpoint(now: Long) = mutex.withLock {
        stateDao.upsert(emptyState().copy(checkpointAt = now, lastAttemptAt = now))
    }

    private fun emptyState() = CollectionStateEntity(
        lastSuccessAt = null,
        lastAttemptAt = null,
        checkpointAt = null,
        checkpointPayload = null,
        coverageStatus = CoverageStatus.NEVER.name,
    )

    companion object {
        private val mutex = Mutex()

        /** 前回取得位置より何ミリ秒前から再取得するか（遅れて記録されるイベント対策） */
        const val REFETCH_MILLIS = 5 * 60_000L
        /** OSにイベントが確実に残っているとみなす期間 */
        const val TRUST_WINDOW_MILLIS = 3 * 24 * 60 * 60_000L
        const val CLOCK_TOLERANCE_MILLIS = 60_000L
    }
}
