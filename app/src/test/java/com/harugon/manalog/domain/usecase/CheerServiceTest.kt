package com.harugon.manalog.domain.usecase

import com.harugon.manalog.data.ai.AiFailureText
import com.harugon.manalog.data.ai.CheerGenerator
import com.harugon.manalog.data.ai.ErrorCodes
import com.harugon.manalog.data.prefs.AppSettings
import com.harugon.manalog.data.prefs.CheerCache
import com.harugon.manalog.domain.logic.CheerContext
import com.harugon.manalog.domain.logic.CheerPrompt
import com.harugon.manalog.domain.logic.CheerSituation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 端末内 AI の状態の移り変わり（実機の AICore と DataStore は使わず、偽物で確かめる） */
class CheerServiceTest {
    private val date = LocalDate.of(2026, 12, 12)
    private val ctx = CheerContext(date, 9 * 60, 3, 30, 0, false, 0, true)
    private val now = 1_800_000_000_000L
    private val repo = FakeStore()

    /** 保存した内容を AppSettings として読み返せる偽の保存先 */
    private class FakeStore : CheerStore {
        var settings = AppSettings(zoneId = "Asia/Tokyo")
        override suspend fun recordAttempt(at: Long) { settings = settings.copy(cheerLastAttemptAt = at) }
        override suspend fun saveCache(cache: CheerCache) { settings = settings.copy(cheerCache = cache) }
        override suspend fun setEnabled(enabled: Boolean) { settings = settings.copy(aiCheerEnabled = enabled) }
        fun current() = settings
        fun setAiCheerEnabled(v: Boolean) { settings = settings.copy(aiCheerEnabled = v) }
    }

    private val goodText = """
        1. 朝：おはよう、今日もいっしょに進もうね。
        2. 未学習：まだ間に合うよ、ちょっとのぞいてみよう。
        3. あと少し：もうすぐゴールだよ、その調子！
        4. 連続：今日も続けられたら、すてきだね。
        5. 達成：やったね、今日のゴールに届いたよ！
    """.trimIndent()

    private class FakeGenerator(
        var status: CheerGenerator.StatusResult = CheerGenerator.StatusResult(CheerGenerator.Status.AVAILABLE),
        var download: CheerGenerator.DownloadResult = CheerGenerator.DownloadResult(true),
        var statusAfterDownload: CheerGenerator.Status? = null,
        var result: CheerGenerator.Result = CheerGenerator.Result.Failed(null),
    ) : CheerGenerator {
        var downloads = 0
        var generations = 0
        var gate: CompletableDeferred<Unit>? = null

        /** 何回目の頼みかに応じた返事 */
        var next: (Int) -> CheerGenerator.Result = { result }

        override suspend fun status(): CheerGenerator.StatusResult =
            if (downloads > 0 && statusAfterDownload != null) CheerGenerator.StatusResult(statusAfterDownload!!) else status

        override suspend fun download(): CheerGenerator.DownloadResult {
            downloads++
            gate?.await()
            return download
        }

        override suspend fun modelName(): String = "nano-test"

        override suspend fun generate(system: String, prompt: String): CheerGenerator.Result {
            generations++
            return next(generations)
        }

        override suspend fun diagnostics(): String = "診断"
    }

    /** 場面を何回に分けて頼むか */
    private val batches = CheerPrompt.batches(ctx).size

    private fun service(gen: CheerGenerator) = CheerService(repo, gen)

    @Test
    fun generatesAndSavesTodaysLines() = runBlocking {
        val gen = FakeGenerator(result = CheerGenerator.Result.Text(goodText))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
        val settings = repo.current()
        assertEquals(date.toString(), settings.cheerCache?.date)
        assertEquals("おはよう、今日もいっしょに進もうね。", s.line(settings, ctx, CheerSituation.MORNING))
        assertTrue(s.isAiLine(settings, ctx, CheerSituation.MORNING))
        assertNull(s.lastError.value)
    }

    @Test
    fun downloadsModelThenGenerates() = runBlocking {
        val gen = FakeGenerator(
            status = CheerGenerator.StatusResult(CheerGenerator.Status.DOWNLOADABLE),
            statusAfterDownload = CheerGenerator.Status.AVAILABLE,
            result = CheerGenerator.Result.Text(goodText),
        )
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(1, gen.downloads)
        assertEquals("場面を分けて頼む", batches, gen.generations)
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
    }

    @Test
    fun failedDownloadIsReportedWithReason() = runBlocking {
        val gen = FakeGenerator(
            status = CheerGenerator.StatusResult(CheerGenerator.Status.DOWNLOADABLE),
            download = CheerGenerator.DownloadResult(false, ErrorCodes.DOWNLOAD_FAILED),
            statusAfterDownload = CheerGenerator.Status.DOWNLOADABLE,
        )
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.FAILED, s.aiState.value)
        assertEquals(ErrorCodes.DOWNLOAD_FAILED, s.lastError.value)
        assertEquals(0, gen.generations)
    }

    @Test
    fun unavailableKeepsTheReason() = runBlocking {
        val gen = FakeGenerator(status = CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, ErrorCodes.STATUS_UNAVAILABLE))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.UNAVAILABLE, s.aiState.value)
        assertEquals(ErrorCodes.STATUS_UNAVAILABLE, s.lastError.value)
        assertEquals("診断", s.details.value)
    }

    /** 確かめられなかっただけのときに「この端末では利用できません」と言い切らない */
    @Test
    fun checkFailureIsNotReportedAsUnsupported() = runBlocking {
        val gen = FakeGenerator(status = CheerGenerator.StatusResult(CheerGenerator.Status.CHECK_FAILED, ErrorCodes.CLIENT_UNAVAILABLE))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.CHECK_FAILED, s.aiState.value)
        assertEquals("診断", s.details.value)

        gen.status = CheerGenerator.StatusResult(CheerGenerator.Status.UNSUPPORTED, ErrorCodes.AICORE_MISSING)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.UNSUPPORTED, s.aiState.value)
    }

    /** 使えないという判定は残さず、調べ直して使えるようになっていればそのまま作る */
    @Test
    fun retryAfterUnavailableGenerates() = runBlocking {
        val gen = FakeGenerator(
            status = CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, ErrorCodes.STATUS_UNAVAILABLE),
            result = CheerGenerator.Result.Text(goodText),
        )
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.UNAVAILABLE, s.aiState.value)

        gen.status = CheerGenerator.StatusResult(CheerGenerator.Status.AVAILABLE)
        s.refreshInForeground(repo.current(), ctx, now, force = true)
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
        assertNull(s.lastError.value)
        assertNull(s.details.value)
    }

    @Test
    fun errorCodesExplainWhatIsKnown() {
        // AICore の番号のほうが原因をよく表すときは、そちらを使う
        assertEquals(ErrorCodes.FEATURE_NOT_FOUND, ErrorCodes.pick(ErrorCodes.NOT_AVAILABLE, ErrorCodes.FEATURE_NOT_FOUND))
        assertEquals(ErrorCodes.BUSY, ErrorCodes.pick(ErrorCodes.BUSY, 0))
        assertEquals("エラー番号 12345", ErrorCodes.describe(12345))
        assertNull(ErrorCodes.describe(null))
    }

    @Test
    fun failureTextFollowsCauses() {
        val text = AiFailureText.describe(IllegalStateException("外側", NullPointerException("内側\n2行目")))
        assertEquals("エラー: IllegalStateException 外側\n原因: NullPointerException 内側\n", text)
    }

    @Test
    fun generationFailureFallsBackToTemplates() = runBlocking {
        val gen = FakeGenerator(result = CheerGenerator.Result.Failed(ErrorCodes.BUSY))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.FAILED, s.aiState.value)
        assertEquals(ErrorCodes.BUSY, s.lastError.value)
        val settings = repo.current()
        assertTrue(s.line(settings, ctx, CheerSituation.MORNING).isNotBlank())
        assertTrue(!s.isAiLine(settings, ctx, CheerSituation.MORNING))
    }

    @Test
    fun unreadableAnswerIsReported() = runBlocking {
        val gen = FakeGenerator(result = CheerGenerator.Result.Text("ごめんなさい、うまく作れませんでした。"))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.FAILED, s.aiState.value)
        assertEquals(ErrorCodes.UNUSABLE_RESPONSE, s.lastError.value)
        assertEquals("足りない分をもう一度だけ頼む", batches + 1, gen.generations)
        // 次に直せるように、返事の様子が詳しい情報に残る
        val details = s.details.value.orEmpty()
        assertTrue(details, details.contains("使えた文: 0（必要 4）"))
        assertTrue(details, details.contains("返事の先頭: ごめんなさい、うまく作れませんでした。"))
    }

    /** 途中で AI を使えなくなっても、そこまでの文が足りていれば使う */
    @Test
    fun keepsLinesMadeBeforeAFailure() = runBlocking {
        val gen = FakeGenerator(result = CheerGenerator.Result.Text(goodText)).apply {
            next = { n -> if (n == 1) result else CheerGenerator.Result.Failed(ErrorCodes.BACKGROUND_USE_BLOCKED) }
        }
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(2, gen.generations)
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
        assertNull(s.lastError.value)
    }

    /** 最初の返事が崩れていても、頼み直して足りれば使う */
    @Test
    fun askingAgainFillsMissingLines() = runBlocking {
        val gen = FakeGenerator().apply {
            next = { n -> CheerGenerator.Result.Text(if (n == batches + 1) goodText else "うまく作れませんでした。") }
        }
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
        assertNull(s.details.value)
    }

    @Test
    fun secondCallWhileDownloadingDoesNotQueue() = runBlocking {
        val gen = FakeGenerator(
            status = CheerGenerator.StatusResult(CheerGenerator.Status.DOWNLOADABLE),
            statusAfterDownload = CheerGenerator.Status.AVAILABLE,
            result = CheerGenerator.Result.Text(goodText),
        ).apply { gate = CompletableDeferred() }
        val s = service(gen)
        val settings = repo.current()
        val first = async { s.refreshInForeground(settings, ctx, now) }
        while (gen.downloads == 0) kotlinx.coroutines.yield()
        // 取得待ちの間に画面を開き直しても、もう一度取得を頼んだり待たされたりしない
        s.refreshInForeground(settings, ctx, now, force = true)
        assertEquals(1, gen.downloads)
        assertEquals(CheerService.AiState.DOWNLOADING, s.aiState.value)
        gen.gate!!.complete(Unit)
        first.await()
        assertEquals(CheerService.AiState.ACTIVE, s.aiState.value)
        assertEquals(batches, gen.generations)
    }

    @Test
    fun disabledDoesNothing() = runBlocking {
        repo.setAiCheerEnabled(false)
        val gen = FakeGenerator(result = CheerGenerator.Result.Text(goodText))
        val s = service(gen)
        s.refreshInForeground(repo.current(), ctx, now)
        assertEquals(CheerService.AiState.OFF, s.aiState.value)
        assertEquals(0, gen.generations)
    }
}
