package com.harugon.manalog.data.repository

import androidx.room.withTransaction
import com.harugon.manalog.data.local.CoverageIntervalEntity
import com.harugon.manalog.data.local.GroupGoalEntity
import com.harugon.manalog.data.local.StudyGroupAppEntity
import com.harugon.manalog.data.local.StudyGroupEntity
import com.harugon.manalog.data.local.GoalSettingEntity
import com.harugon.manalog.data.local.ManaLogDatabase
import com.harugon.manalog.data.local.ManualSessionEntity
import com.harugon.manalog.data.local.ManualSource
import com.harugon.manalog.data.local.RestDayEntity
import com.harugon.manalog.data.local.TrackedAppEntity
import com.harugon.manalog.data.prefs.AppSettings
import com.harugon.manalog.data.prefs.SettingsRepository
import com.harugon.manalog.domain.logic.Intervals
import com.harugon.manalog.domain.logic.SessionQuality
import com.harugon.manalog.domain.logic.StatsInput
import com.harugon.manalog.domain.logic.TimeInterval
import com.harugon.manalog.domain.model.GoalSetting
import com.harugon.manalog.domain.model.ManualSessionData
import com.harugon.manalog.domain.model.StudyGroup
import com.harugon.manalog.domain.model.TrackedApp
import com.harugon.manalog.domain.model.UsageSessionData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** 集計用のデータ一式（現在時刻を除く） */
data class DataSnapshot(
    val settings: AppSettings,
    val apps: List<TrackedApp>,
    val usage: List<UsageSessionData>,
    val manual: List<ManualSessionData>,
    val goals: List<GoalSetting>,
    val coverage: List<TimeInterval>,
    val restDays: Set<LocalDate>,
    val groups: List<StudyGroup> = emptyList(),
) {
    fun toStatsInput(now: Long) = StatsInput(
        zone = settings.zone,
        now = now,
        setupAt = settings.setupAt,
        usageSessions = usage,
        manualSessions = manual,
        goals = goals,
        coverage = coverage,
        restDays = restDays,
        groups = groups,
        achievementMode = settings.achievementMode,
    )
}

class ManaLogRepository(
    private val db: ManaLogDatabase,
    private val settingsRepository: SettingsRepository,
) {
    private val appDao = db.trackedAppDao()
    private val usageDao = db.usageSessionDao()
    private val manualDao = db.manualSessionDao()
    private val goalDao = db.goalSettingDao()
    private val coverageDao = db.coverageDao()
    private val restDao = db.restDayDao()
    private val groupDao = db.studyGroupDao()

    val groups: Flow<List<StudyGroup>> = combine(groupDao.observeGroups(), groupDao.observeApps(), groupDao.observeGoals()) { g, a, goals ->
        buildGroups(g, a, goals)
    }

    val trackedApps: Flow<List<TrackedApp>> = appDao.observeAll().map { list -> list.map { it.toModel() } }

    /** 画面表示用：すべてのテーブルを監視し、変更があれば再集計できるようにする */
    val snapshot: Flow<DataSnapshot> = combine(
        settingsRepository.settings,
        trackedApps,
        usageDao.observeAll(),
        manualDao.observeAll(),
        combine(goalDao.observeAll(), coverageDao.observeAll(), restDao.observeAll(), groups) { g, c, r, gr -> Quad(g, c, r, gr) },
    ) { settings, apps, usage, manual, (goals, coverage, rest, groupList) ->
        DataSnapshot(
            settings = settings,
            apps = apps,
            usage = usage.map { it.toModel() },
            manual = manual.map { it.toModel() },
            goals = goals.mapNotNull { it.toModel() },
            coverage = coverage.map { TimeInterval(it.startAt, it.endAt) },
            restDays = rest.mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }.toSet(),
            groups = groupList,
        )
    }

    suspend fun loadSnapshot(): DataSnapshot = DataSnapshot(
        settings = settingsRepository.current(),
        apps = appDao.getAll().map { it.toModel() },
        usage = usageDao.getAll().map { it.toModel() },
        manual = manualDao.getAll().map { it.toModel() },
        goals = goalDao.getAll().mapNotNull { it.toModel() },
        coverage = coverageDao.getAll().map { TimeInterval(it.startAt, it.endAt) },
        restDays = restDao.getAll().mapNotNull { runCatching { LocalDate.parse(it.localDate) }.getOrNull() }.toSet(),
        groups = buildGroups(groupDao.getGroups(), groupDao.getApps(), groupDao.getGoals()),
    )

    private fun buildGroups(
        groups: List<StudyGroupEntity>,
        apps: List<StudyGroupAppEntity>,
        goals: List<GroupGoalEntity>,
    ): List<StudyGroup> {
        val appsBy = apps.groupBy { it.groupId }
        val goalsBy = goals.groupBy { it.groupId }
        return groups.map { g ->
            val gGoals = goalsBy[g.id].orEmpty().mapNotNull { e ->
                runCatching { GoalSetting(LocalDate.parse(e.effectiveDate), e.goalSeconds) }.getOrNull()
            }
            StudyGroup(
                id = g.id,
                name = g.name,
                colorKey = g.colorKey,
                packages = appsBy[g.id].orEmpty().map { it.packageName }.toSet(),
                goals = gGoals,
                sortOrder = g.sortOrder,
                createdDate = gGoals.minOfOrNull { it.effectiveDate } ?: LocalDate.MIN,
            )
        }
    }

    // ---- 学習グループ ----

    /**
     * 学習グループを作成・更新する。
     * - アプリは1グループにだけ所属する（他のグループから外して移す）。
     * - 目標は作成時は当日から、変更は翌日から適用する（全体の目標と同じルール）。
     * @return グループID
     */
    suspend fun saveGroup(
        id: Long?,
        name: String,
        colorKey: String,
        goalMinutes: Int,
        packages: Set<String>,
        today: LocalDate,
        now: Long,
    ): Long = db.withTransaction {
        val seconds = goalMinutes.coerceIn(MIN_GOAL_MIN, MAX_GOAL_MIN) * 60
        val groupId = if (id == null) {
            val newId = groupDao.insertGroup(StudyGroupEntity(name = name.trim(), colorKey = colorKey, sortOrder = groupDao.maxSortOrder() + 1, createdAt = now))
            groupDao.upsertGoal(GroupGoalEntity(newId, today.toString(), seconds))
            newId
        } else {
            val existing = groupDao.getGroups().first { it.id == id }
            groupDao.upsertGroup(existing.copy(name = name.trim(), colorKey = colorKey))
            val goals = groupDao.goalsOf(id)
            val todayGoal = goals.filter { it.effectiveDate <= today.toString() }.maxByOrNull { it.effectiveDate }?.goalSeconds
            groupDao.deleteGoalsAfter(id, today.toString())
            if (todayGoal != seconds) groupDao.upsertGoal(GroupGoalEntity(id, today.plusDays(1).toString(), seconds))
            id
        }
        groupDao.clearApps(groupId)
        if (packages.isNotEmpty()) {
            groupDao.removePackages(packages.toList())
            groupDao.insertApps(packages.map { StudyGroupAppEntity(it, groupId) })
        }
        groupId
    }

    /** 学習グループを削除する（記録自体は残り、グループ指定の手動記録はグループなしに戻る） */
    suspend fun deleteGroup(id: Long) = db.withTransaction {
        groupDao.detachManual(id)
        groupDao.deleteGroup(id)
    }

    // ---- 対象アプリ ----

    /**
     * 対象アプリの選択結果を反映する。
     * 新規・再登録は registered_at を現在時刻にし、それ以降のみ計測する。
     * 解除は disabled_at を記録し、過去履歴は保持する。
     */
    suspend fun setTrackedApps(selected: Map<String, String>, now: Long) = db.withTransaction {
        val existing = appDao.getAll().associateBy { it.packageName }
        selected.forEach { (pkg, label) ->
            val e = existing[pkg]
            when {
                e == null -> appDao.upsert(TrackedAppEntity(pkg, label, now, null, true))
                !e.enabled -> appDao.upsert(e.copy(displayName = label, registeredAt = now, disabledAt = null, enabled = true))
                e.displayName != label -> appDao.upsert(e.copy(displayName = label))
            }
        }
        existing.values.filter { it.enabled && it.packageName !in selected }.forEach {
            appDao.upsert(it.copy(enabled = false, disabledAt = now))
        }
    }

    suspend fun deleteAppHistory(pkg: String) = db.withTransaction {
        usageDao.deleteByPackage(pkg)
        val e = appDao.get(pkg)
        if (e != null && !e.enabled) appDao.delete(pkg)
    }

    suspend fun lastUsedPackage(candidates: List<String>): String? =
        if (candidates.isEmpty()) null else usageDao.lastUsedPackage(candidates)

    // ---- 手動記録 ----

    suspend fun saveManual(id: Long?, start: Long, end: Long, memo: String?, now: Long, groupId: Long? = null) {
        val existing = id?.let { manualDao.get(it) }
        manualDao.upsert(
            ManualSessionEntity(
                id = id ?: 0,
                startAt = start,
                endAt = end,
                memo = memo?.trim()?.takeIf { it.isNotEmpty() },
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                groupId = groupId,
                // 編集しても記録元（タイマー）は変えない
                source = existing?.source ?: ManualSource.MANUAL,
            )
        )
    }

    /**
     * 勉強タイマーの集中区間を記録する（区間ごとに1件。一時停止・休憩の時間は含まない）。
     * 削除済みの学習グループは「グループなし」にする。
     */
    suspend fun saveTimerSessions(segments: List<TimeInterval>, groupId: Long?, memo: String?, now: Long) = db.withTransaction {
        val gid = groupId?.takeIf { id -> groupDao.getGroups().any { it.id == id } }
        val text = memo?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
        segments.filter { !it.isEmpty }.forEach { seg ->
            manualDao.upsert(
                ManualSessionEntity(
                    startAt = seg.start,
                    endAt = seg.end,
                    memo = text,
                    createdAt = now,
                    updatedAt = now,
                    groupId = gid,
                    source = ManualSource.TIMER,
                )
            )
        }
    }

    /** 学習グループ（教科）の一覧 */
    suspend fun loadGroups(): List<StudyGroup> = buildGroups(groupDao.getGroups(), groupDao.getApps(), groupDao.getGoals())

    suspend fun deleteManual(id: Long) = manualDao.delete(id)

    // ---- 目標 ----

    /**
     * 目標を設定する。初回は当日から、変更は翌日から適用する（過去・当日の目標は保持）。
     */
    suspend fun setGoal(minutes: Int, today: LocalDate, now: Long) = db.withTransaction {
        val seconds = minutes.coerceIn(MIN_GOAL_MIN, MAX_GOAL_MIN) * 60
        val goals = goalDao.getAll()
        if (goals.isEmpty()) {
            goalDao.upsert(GoalSettingEntity(today.toString(), seconds, now))
        } else {
            val todayGoal = goals.filter { it.effectiveDate <= today.toString() }.maxByOrNull { it.effectiveDate }?.goalSeconds
            goalDao.deleteAfter(today.toString())
            if (todayGoal != seconds) {
                goalDao.upsert(GoalSettingEntity(today.plusDays(1).toString(), seconds, now))
            }
        }
    }

    // ---- 休息日（P1） ----

    suspend fun setRestDay(date: LocalDate, rest: Boolean, now: Long) {
        if (rest) restDao.upsert(RestDayEntity(date.toString(), now)) else restDao.delete(date.toString())
    }

    // ---- 計測区間 ----

    /** 取得成功区間を追加し、和集合に正規化する。clipEnd より後ろは削除（端末時刻の巻き戻し対策）。 */
    suspend fun addCoverage(interval: TimeInterval?, clipEnd: Long) {
        val current = coverageDao.getAll().map { TimeInterval(it.startAt, it.endAt) }
        val merged = Intervals.clip(
            Intervals.union(current + listOfNotNull(interval), gapMillis = 1_000),
            TimeInterval(Long.MIN_VALUE, clipEnd),
        )
        if (merged == current) return
        coverageDao.deleteAll()
        coverageDao.insertAll(merged.map { CoverageIntervalEntity(startAt = it.start, endAt = it.end) })
    }

    // ---- 削除 ----

    /**
     * 学習履歴（自動・手動・計測区間・通知履歴）を削除し、現在時刻から記録をやり直す。
     * 対象アプリと目標は保持する。削除前の日は「対象外」になる。
     * ともしびのレベル・森・アイテムは履歴から算出するため初期状態に戻り、確認済みの報酬も初期化する。
     */
    suspend fun deleteHistory(now: Long) {
        db.withTransaction {
            usageDao.deleteAll()
            manualDao.deleteAll()
            coverageDao.deleteAll()
            db.notificationLogDao().deleteAll()
            db.collectionStateDao().deleteAll()
        }
        settingsRepository.resetSetupAt(now)
        settingsRepository.resetGrowthProgress()
    }

    /** 全データ初期化 */
    suspend fun resetAll() {
        db.clearAllTables()
        settingsRepository.clearAll()
    }

    companion object {
        const val MIN_GOAL_MIN = 1
        const val MAX_GOAL_MIN = 180
        const val DEFAULT_GOAL_MIN = 10
    }
}

internal fun TrackedAppEntity.toModel() = TrackedApp(packageName, displayName, registeredAt, disabledAt, enabled)

internal fun com.harugon.manalog.data.local.UsageSessionEntity.toModel() = UsageSessionData(
    id = id,
    packageName = packageName,
    start = startAt,
    end = endAt,
    quality = runCatching { SessionQuality.valueOf(quality) }.getOrDefault(SessionQuality.CUT),
)

internal fun ManualSessionEntity.toModel() = ManualSessionData(id, startAt, endAt, memo, groupId, fromTimer = source == ManualSource.TIMER)

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

internal fun GoalSettingEntity.toModel(): GoalSetting? =
    runCatching { GoalSetting(LocalDate.parse(effectiveDate), goalSeconds) }.getOrNull()
