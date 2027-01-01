package com.harugon.manalog.data.ai

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Candidate
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ModelPreference
import com.google.mlkit.genai.prompt.ModelReleaseStage
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.genai.prompt.generationConfig
import com.google.mlkit.genai.prompt.modelConfig
import com.harugon.manalog.BuildConfigInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.cancellation.CancellationException

/**
 * 応援文を作る AI の窓口。テストでは偽物に差し替える。
 */
interface CheerGenerator {
    enum class Status {
        /** 使えないと確かめられた（AICore が端末に入っていない） */
        UNSUPPORTED,

        /** AICore が「使えない」と答えた。非対応のほか、AICore が設定を取得し終えていないときもこの答えになる */
        UNAVAILABLE,

        /** 状態を確かめられなかった（部品を起動できない・接続できない・時間切れなど）。対応しているかは分からない */
        CHECK_FAILED,
        DOWNLOADABLE,
        DOWNLOADING,
        AVAILABLE,
    }

    /** 状態。確認自体が失敗したときは [errorCode] に理由が入る */
    data class StatusResult(val status: Status, val errorCode: Int? = null)

    /** モデル取得の結果。完了の知らせが来たら [completed] が true */
    data class DownloadResult(val completed: Boolean, val errorCode: Int? = null)

    sealed interface Result {
        /** [truncated] は、出力の上限に達して途中で切れた返事 */
        data class Text(val text: String, val truncated: Boolean = false) : Result
        data class Failed(val errorCode: Int?) : Result
    }

    suspend fun status(): StatusResult

    /** モデルの取得を依頼して、完了か失敗の知らせまで待つ */
    suspend fun download(): DownloadResult

    suspend fun modelName(): String?

    suspend fun generate(system: String, prompt: String): Result

    /** 使えない原因を調べるための情報（端末・AICore・エラーの種類）。学習記録や個人の情報は含めない */
    suspend fun diagnostics(): String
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
class NanoCheerGenerator(private val context: Context) : CheerGenerator {

    private var model: GenerativeModel? = null

    /** 直近の checkStatus() の値。例外のときは null */
    @Volatile private var lastCheck: Int? = null

    /** 直近の失敗。うまくいったら消す */
    @Volatile private var lastFailure: Throwable? = null

    /** モデルの取得の失敗。取得のあとに状態を調べ直しても消えないように分けて持つ */
    @Volatile private var downloadFailure: Throwable? = null

    /** AI の窓口。作れなかったときは覚えておかず、次に呼ばれたときに作り直す */
    @Synchronized
    private fun client(): GenerativeModel? = model ?: try {
        Generation.getClient().also { model = it }
    } catch (e: Throwable) {
        lastFailure = e
        null
    }

    override suspend fun status(): CheerGenerator.StatusResult = withContext(Dispatchers.IO) {
        withTimeoutOrNull(STATUS_TIMEOUT_MILLIS) { statusNow() }
            ?: CheerGenerator.StatusResult(CheerGenerator.Status.CHECK_FAILED, ErrorCodes.TIMEOUT)
    }

    private suspend fun statusNow(): CheerGenerator.StatusResult {
        lastCheck = null
        lastFailure = null
        if (aiCoreVersion() == null) {
            return CheerGenerator.StatusResult(CheerGenerator.Status.UNSUPPORTED, ErrorCodes.AICORE_MISSING)
        }
        val m = client() ?: return CheerGenerator.StatusResult(CheerGenerator.Status.CHECK_FAILED, ErrorCodes.CLIENT_UNAVAILABLE)
        return try {
            val s = when (m.checkStatus().also { lastCheck = it }) {
                FeatureStatus.AVAILABLE -> CheerGenerator.Status.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> CheerGenerator.Status.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> CheerGenerator.Status.DOWNLOADING
                else -> CheerGenerator.Status.UNAVAILABLE
            }
            if (s != CheerGenerator.Status.DOWNLOADABLE && s != CheerGenerator.Status.DOWNLOADING) downloadFailure = null
            CheerGenerator.StatusResult(s, if (s == CheerGenerator.Status.UNAVAILABLE) ErrorCodes.STATUS_UNAVAILABLE else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GenAiException) {
            // AICore の設定の取得が終わっていない・AICore に接続できないなどは、ここで例外になる
            lastFailure = e
            CheerGenerator.StatusResult(CheerGenerator.Status.CHECK_FAILED, ErrorCodes.of(e))
        } catch (e: Throwable) {
            lastFailure = e
            CheerGenerator.StatusResult(CheerGenerator.Status.CHECK_FAILED, ErrorCodes.UNKNOWN)
        }
    }

    /**
     * モデルの取得を AICore に依頼して、完了か失敗の知らせまで待つ（取得自体はシステム側が行う）。
     * 失敗は例外ではなく DownloadFailed として流れてくることがあるので、ここで見分ける。
     */
    override suspend fun download(): CheerGenerator.DownloadResult = withContext(Dispatchers.IO) { downloadNow() }

    private suspend fun downloadNow(): CheerGenerator.DownloadResult {
        val m = client() ?: return CheerGenerator.DownloadResult(false, ErrorCodes.CLIENT_UNAVAILABLE)
        var completed = false
        var failed = false
        var error: Int? = null
        try {
            m.download().collect { s ->
                when (s) {
                    is DownloadStatus.DownloadCompleted -> completed = true
                    is DownloadStatus.DownloadFailed -> {
                        failed = true
                        downloadFailure = s.e
                        error = ErrorCodes.of(s.e)
                    }
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GenAiException) {
            failed = true
            downloadFailure = e
            error = ErrorCodes.of(e)
        } catch (e: Throwable) {
            failed = true
            downloadFailure = e
        }
        // 理由の決まった説明がない番号は「取得に失敗」とだけ出す（番号は詳しい情報に残る）
        if (failed && !ErrorCodes.hasDescription(error)) error = ErrorCodes.DOWNLOAD_FAILED
        return CheerGenerator.DownloadResult(completed && !failed, error)
    }

    override suspend fun modelName(): String? = withContext(Dispatchers.IO) { modelNameNow() }

    private suspend fun modelNameNow(): String? = try {
        client()?.getBaseModelName()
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
        val m = client() ?: return CheerGenerator.Result.Failed(ErrorCodes.CLIENT_UNAVAILABLE)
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
        val candidate = m.generateContent(request).candidates.firstOrNull()
        val text = candidate?.text
        if (text.isNullOrBlank()) {
            lastFailure = IllegalStateException("返事が空（候補${if (candidate == null) "なし" else "あり"}、終わり方 ${candidate?.finishReason}）")
            CheerGenerator.Result.Failed(ErrorCodes.EMPTY_RESPONSE)
        } else {
            CheerGenerator.Result.Text(text, truncated = candidate.finishReason == Candidate.FinishReason.MAX_TOKENS)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: GenAiException) {
        lastFailure = e
        CheerGenerator.Result.Failed(ErrorCodes.of(e))
    } catch (e: Throwable) {
        lastFailure = e
        CheerGenerator.Result.Failed(ErrorCodes.UNKNOWN)
    }

    private fun GenerateContentRequest.Builder.configure(compact: Boolean) {
        temperature = 0.9f
        topK = 40
        candidateCount = 1
        // 5場面ぶんの日本語に、前置きなどの余分が付いても切れないように多めに取る。
        // 再試行では、出力の上限が小さい古いモデル（256）でも断られない値にする
        maxOutputTokens = if (compact) 256 else 1024
    }

    override suspend fun diagnostics(): String = withContext(Dispatchers.IO) {
        buildString {
            appendLine("アプリ: ${BuildConfigInfo.versionName(context)}")
            appendLine("端末: ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
            appendLine("AICore: ${aiCoreVersion() ?: "なし"}")
            appendLine("checkStatus: ${lastCheck?.let(::statusName) ?: "取得できず"}")
            if (lastCheck == FeatureStatus.UNAVAILABLE) {
                // 標準のモデルだけが使えないのか、AI 全体が使えないのかを見分ける
                appendLine("速いモデル: ${probe(ModelReleaseStage.STABLE, ModelPreference.FAST)}")
                appendLine("試用版のモデル: ${probe(ModelReleaseStage.PREVIEW, ModelPreference.FAST)}")
            }
            (lastFailure ?: downloadFailure)?.let { append(AiFailureText.describe(it)) }
            append("調べた時刻: ${ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))}")
        }
    }

    private suspend fun probe(stage: Int, pref: Int): String {
        var m: GenerativeModel? = null
        return try {
            withTimeoutOrNull(PROBE_TIMEOUT_MILLIS) {
                val client = Generation.getClient(
                    generationConfig {
                        modelConfig = modelConfig {
                            releaseStage = stage
                            preference = pref
                        }
                    },
                )
                m = client
                statusName(client.checkStatus())
            } ?: "返事なし"
        } catch (e: CancellationException) {
            throw e
        } catch (e: GenAiException) {
            "エラー ${e.errorCode}（AICore ${e.aiCoreErrorType}-${e.aiCoreErrorCode}）"
        } catch (e: Throwable) {
            "エラー ${e.javaClass.simpleName}"
        } finally {
            runCatching { m?.close() }
        }
    }

    private fun statusName(status: Int): String = when (status) {
        FeatureStatus.UNAVAILABLE -> "UNAVAILABLE"
        FeatureStatus.DOWNLOADABLE -> "DOWNLOADABLE"
        FeatureStatus.DOWNLOADING -> "DOWNLOADING"
        FeatureStatus.AVAILABLE -> "AVAILABLE"
        else -> "不明"
    } + "（$status）"

    /** AICore の版。入っていなければ null（見えるようにする <queries> は ML Kit が追加する） */
    private fun aiCoreVersion(): String? = try {
        val info = context.packageManager.getPackageInfo(AICORE_PACKAGE, PackageManager.PackageInfoFlags.of(0))
        "${info.versionName}（${info.longVersionCode}）"
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    @Synchronized
    fun close() {
        runCatching { model?.close() }
        model = null
    }

    private companion object {
        const val STATUS_TIMEOUT_MILLIS = 15_000L
        const val GENERATE_TIMEOUT_MILLIS = 90_000L
        const val PROBE_TIMEOUT_MILLIS = 5_000L
        const val AICORE_PACKAGE = "com.google.android.aicore"
    }
}

/** 失敗の内容を、写して送れる短い文にする */
object AiFailureText {
    private const val MAX_DEPTH = 4
    private const val MAX_MESSAGE = 200

    fun describe(e: Throwable): String = buildString {
        var t: Throwable? = e
        var depth = 0
        while (t != null && depth < MAX_DEPTH) {
            append(if (depth == 0) "エラー: " else "原因: ")
            append(t.javaClass.simpleName)
            if (t is GenAiException) append(" ${t.errorCode}（AICore ${t.aiCoreErrorType}-${t.aiCoreErrorCode}）")
            t.message?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { append(" ").append(it.take(MAX_MESSAGE)) }
            appendLine()
            t = t.cause.takeIf { it !== t }
            depth++
        }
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
    const val BINDING_FAILURE = 601
    const val NEEDS_SYSTEM_UPDATE = 604
    const val FEATURE_NOT_FOUND = 606
    const val AICORE_INCOMPATIBLE = -101

    // アプリ側で決めた番号（ML Kit の番号と重ならない値）
    const val CLIENT_UNAVAILABLE = -9001
    const val DOWNLOAD_FAILED = -9002
    const val EMPTY_RESPONSE = -9003
    const val UNUSABLE_RESPONSE = -9004
    const val TIMEOUT = -9005
    const val AICORE_MISSING = -9006
    const val STATUS_UNAVAILABLE = -9007
    const val UNKNOWN = -9008

    /** 例外から番号を選ぶ。AICore への接続失敗と設定の未取得は、AICore の番号のほうが原因をよく表すので、そちらを使う */
    fun of(e: GenAiException): Int = pick(e.errorCode, e.aiCoreErrorCode)

    fun pick(code: Int, aiCoreCode: Int): Int = if (aiCoreCode in setOf(BINDING_FAILURE, FEATURE_NOT_FOUND)) aiCoreCode else code

    /** システム指示が原因かもしれない失敗か。混雑・回数制限・前面でない・取り消しは、やり直しても同じなので除く */
    fun shouldRetryWithoutSystemInstruction(code: Int?): Boolean =
        code !in setOf(BUSY, PER_APP_BATTERY_USE_QUOTA_EXCEEDED, BACKGROUND_USE_BLOCKED, CANCELLED, CLIENT_UNAVAILABLE, NOT_ENOUGH_DISK_SPACE, TIMEOUT, BINDING_FAILURE, FEATURE_NOT_FOUND)

    fun hasDescription(code: Int?): Boolean = knownReason(code) != null

    /** 設定画面に出す、利用者向けの理由 */
    fun describe(code: Int?): String? = if (code == null) null else knownReason(code) ?: "エラー番号 $code"

    private fun knownReason(code: Int?): String? = when (code) {
        BUSY -> "AIが混み合っていました。少し時間をおくと作れます"
        PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> "今日のAIの利用回数の上限に達しました。明日また作ります"
        BACKGROUND_USE_BLOCKED -> "アプリを開いている間だけ作れます"
        NOT_ENOUGH_DISK_SPACE -> "端末の空き容量が足りず、AIモデルを準備できません"
        NEEDS_SYSTEM_UPDATE, AICORE_INCOMPATIBLE -> "システム（AICore・Android）の更新が必要です"
        AICORE_MISSING -> "AIを動かすシステムアプリ（Android AICore）が、この端末に入っていません"
        STATUS_UNAVAILABLE, NOT_AVAILABLE ->
            "端末のAI（AICore）が「使えない」と答えました。AICoreの準備が終わっていないか、この端末がまだ対応していない可能性があります。" +
                "ネットにつないだまま数時間おいてから、もう一度調べてください"
        FEATURE_NOT_FOUND ->
            "AICoreが設定を取得し終えていないようです。ネットにつないだまま数分〜数時間おいてから、もう一度調べてください。端末の再起動で早まることがあります"
        BINDING_FAILURE -> "AICoreに接続できませんでした。AICoreの更新を確かめて、端末を再起動してから、もう一度調べてください"
        CLIENT_UNAVAILABLE -> "ともしびログの中のAIの部品を起動できませんでした。端末ではなく、アプリの不具合かもしれません"
        UNKNOWN -> "予想していないエラーが起きました"
        DOWNLOAD_FAILED -> "AIモデルの取得に失敗しました。ネットワークにつないで、しばらくしてから開き直してください"
        EMPTY_RESPONSE -> "AIの返事が空でした"
        UNUSABLE_RESPONSE -> "AIの返事を、ひとこととして使えませんでした"
        TIMEOUT -> "AIから返事がありませんでした。開き直すともう一度試します"
        else -> null
    }
}
