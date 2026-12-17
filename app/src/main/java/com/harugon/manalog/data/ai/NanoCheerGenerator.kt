package com.harugon.manalog.data.ai

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/**
 * 応援文を作る AI の窓口。テストでは偽物に差し替える。
 */
interface CheerGenerator {
    enum class Status { UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE }

    /** 状態。確認自体が失敗したときは [errorCode] に理由が入る */
    data class StatusResult(val status: Status, val errorCode: Int? = null)

    /** モデル取得の結果。完了の知らせが来たら [completed] が true */
    data class DownloadResult(val completed: Boolean, val errorCode: Int? = null)

    sealed interface Result {
        data class Text(val text: String) : Result
        data class Failed(val errorCode: Int?) : Result
    }

    suspend fun status(): StatusResult

    /** モデルの取得を依頼して、完了か失敗の知らせまで待つ */
    suspend fun download(): DownloadResult

    suspend fun modelName(): String?

    suspend fun generate(system: String, prompt: String): Result
}

/**
 * 端末内の Gemini Nano（ML Kit GenAI Prompt API / AICore）で文章を生成する。
 *
 * - 入力・推論・出力はすべて端末内で処理され、外部へ送信しない。
 * - 推論はアプリが前面にあるときだけ許可される（バックグラウンドでは BACKGROUND_USE_BLOCKED）。
 *   そのため画面を開いたときにまとめて作って保存し、通知では保存した文を使う。
 * - 非対応端末・モデル未取得・クォータ超過などでは失敗を返し、呼び出し側はテンプレートを使う。
 * - AICore への接続はメインスレッドを止めることがあるため、呼び出しはすべて IO スレッドで行う。
 *   応答が返らないときは時間で打ち切る（状態の確認 15 秒、生成 90 秒）。
 */
class NanoCheerGenerator : CheerGenerator {

    private val model: GenerativeModel? by lazy { runCatching { Generation.getClient() }.getOrNull() }

    override suspend fun status(): CheerGenerator.StatusResult = withContext(Dispatchers.IO) {
        withTimeoutOrNull(STATUS_TIMEOUT_MILLIS) { statusNow() }
            ?: CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, ErrorCodes.TIMEOUT)
    }

    private suspend fun statusNow(): CheerGenerator.StatusResult {
        val m = model ?: return CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, ErrorCodes.CLIENT_UNAVAILABLE)
        return try {
            val s = when (m.checkStatus()) {
                FeatureStatus.AVAILABLE -> CheerGenerator.Status.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> CheerGenerator.Status.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> CheerGenerator.Status.DOWNLOADING
                else -> CheerGenerator.Status.UNAVAILABLE
            }
            CheerGenerator.StatusResult(s)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GenAiException) {
            // AICore の設定の取得が終わっていない・AICore に接続できないなどは、ここで例外になる
            CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, e.errorCode)
        } catch (e: Throwable) {
            CheerGenerator.StatusResult(CheerGenerator.Status.UNAVAILABLE, null)
        }
    }

    /**
     * モデルの取得を AICore に依頼して、完了か失敗の知らせまで待つ（取得自体はシステム側が行う）。
     * 失敗は例外ではなく DownloadFailed として流れてくることがあるので、ここで見分ける。
     */
    override suspend fun download(): CheerGenerator.DownloadResult = withContext(Dispatchers.IO) { downloadNow() }

    private suspend fun downloadNow(): CheerGenerator.DownloadResult {
        val m = model ?: return CheerGenerator.DownloadResult(false, ErrorCodes.CLIENT_UNAVAILABLE)
        var completed = false
        var failed = false
        var error: Int? = null
        try {
            m.download().collect { s ->
                when (s) {
                    is DownloadStatus.DownloadCompleted -> completed = true
                    is DownloadStatus.DownloadFailed -> failed = true
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GenAiException) {
            failed = true
            error = e.errorCode
        } catch (e: Throwable) {
            failed = true
        }
        if (failed && error == null) error = ErrorCodes.DOWNLOAD_FAILED
        return CheerGenerator.DownloadResult(completed && !failed, error)
    }

    override suspend fun modelName(): String? = withContext(Dispatchers.IO) { modelNameNow() }

    private suspend fun modelNameNow(): String? = try {
        model?.getBaseModelName()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        null
    }

    /**
     * 文章を作る。システム指示（SystemInstruction）は Gemini Nano v3 以降だけが対応するため、
     * 断られたときは、指示を本文の先頭に入れてもう一度だけ試す。
     */
    override suspend fun generate(system: String, prompt: String): CheerGenerator.Result = withContext(Dispatchers.IO) {
        withTimeoutOrNull(GENERATE_TIMEOUT_MILLIS) { generateNow(system, prompt) }
            ?: CheerGenerator.Result.Failed(ErrorCodes.TIMEOUT)
    }

    private suspend fun generateNow(system: String, prompt: String): CheerGenerator.Result {
        val m = model ?: return CheerGenerator.Result.Failed(ErrorCodes.CLIENT_UNAVAILABLE)
        val first = request(m, system, prompt, inlineSystem = false)
        if (first is CheerGenerator.Result.Failed && ErrorCodes.shouldRetryWithoutSystemInstruction(first.errorCode)) {
            return request(m, system, prompt, inlineSystem = true)
        }
        return first
    }

    private suspend fun request(m: GenerativeModel, system: String, prompt: String, inlineSystem: Boolean): CheerGenerator.Result = try {
        val request = if (inlineSystem) {
            generateContentRequest(TextPart("$system\n\n$prompt")) { configure(compact = true) }
        } else {
            generateContentRequest(SystemInstruction(system), TextPart(prompt)) { configure(compact = false) }
        }
        val text = m.generateContent(request).candidates.firstOrNull()?.text
        if (text.isNullOrBlank()) CheerGenerator.Result.Failed(ErrorCodes.EMPTY_RESPONSE) else CheerGenerator.Result.Text(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GenAiException) {
        CheerGenerator.Result.Failed(e.errorCode)
    } catch (e: Throwable) {
        CheerGenerator.Result.Failed(null)
    }

    private fun GenerateContentRequest.Builder.configure(compact: Boolean) {
        temperature = 0.9f
        topK = 40
        candidateCount = 1
        // 15場面ぶんの日本語を1回で作るため多めに取る。
        // 再試行では、出力の上限が小さい古いモデル（256）でも断られない値にする
        maxOutputTokens = if (compact) 256 else 1024
    }

    fun close() {
        runCatching { model?.close() }
    }

    private companion object {
        const val STATUS_TIMEOUT_MILLIS = 15_000L
        const val GENERATE_TIMEOUT_MILLIS = 90_000L
    }
}

/**
 * ML Kit GenAI のエラー番号（GenAiException.ErrorCode の値）と、アプリ側で決めた番号。
 * ライブラリの版によって定数の有無が変わるため、値で持つ。
 */
object ErrorCodes {
    const val CANCELLED = 7
    const val NOT_AVAILABLE = 8
    const val BUSY = 9
    const val PER_APP_BATTERY_USE_QUOTA_EXCEEDED = 27
    const val BACKGROUND_USE_BLOCKED = 30
    const val NOT_ENOUGH_DISK_SPACE = 501
    const val NEEDS_SYSTEM_UPDATE = 604
    const val AICORE_INCOMPATIBLE = -101

    // アプリ側で決めた番号（ML Kit の番号と重ならない値）
    const val CLIENT_UNAVAILABLE = -9001
    const val DOWNLOAD_FAILED = -9002
    const val EMPTY_RESPONSE = -9003
    const val UNUSABLE_RESPONSE = -9004
    const val TIMEOUT = -9005

    /** システム指示が原因かもしれない失敗か。混雑・回数制限・前面でない・取り消しは、やり直しても同じなので除く */
    fun shouldRetryWithoutSystemInstruction(code: Int?): Boolean =
        code !in setOf(BUSY, PER_APP_BATTERY_USE_QUOTA_EXCEEDED, BACKGROUND_USE_BLOCKED, CANCELLED, CLIENT_UNAVAILABLE, NOT_ENOUGH_DISK_SPACE, TIMEOUT)

    /** 設定画面に出す、利用者向けの理由 */
    fun describe(code: Int?): String? = when (code) {
        null -> null
        BUSY -> "AIが混み合っていました。少し時間をおくと作れます"
        PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> "今日のAIの利用回数の上限に達しました。明日また作ります"
        BACKGROUND_USE_BLOCKED -> "アプリを開いている間だけ作れます"
        NOT_ENOUGH_DISK_SPACE -> "端末の空き容量が足りず、AIモデルを準備できません"
        NEEDS_SYSTEM_UPDATE, AICORE_INCOMPATIBLE -> "システム（AICore・Android）の更新が必要です"
        NOT_AVAILABLE, CLIENT_UNAVAILABLE -> "この端末ではAIを使えません"
        DOWNLOAD_FAILED -> "AIモデルの取得に失敗しました。ネットワークにつないで、しばらくしてから開き直してください"
        EMPTY_RESPONSE, UNUSABLE_RESPONSE -> "AIの返事をうまく読み取れませんでした"
        TIMEOUT -> "AIから返事がありませんでした。開き直すともう一度試します"
        else -> "エラー番号 $code"
    }
}
