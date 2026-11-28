package com.harugon.manalog.data.ai

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest

/**
 * 端末内の Gemini Nano（ML Kit GenAI Prompt API / AICore）で文章を生成する。
 *
 * - 入力・推論・出力はすべて端末内で処理され、外部へ送信しない。
 * - 推論はアプリが前面にあるときだけ許可される（バックグラウンドでは BACKGROUND_USE_BLOCKED）。
 *   そのため画面を開いたときにまとめて作って保存し、通知では保存した文を使う。
 * - 非対応端末・モデル未取得・クォータ超過などでは null を返し、呼び出し側はテンプレートを使う。
 */
class NanoCheerGenerator {

    enum class Status { UNAVAILABLE, DOWNLOADABLE, DOWNLOADING, AVAILABLE }

    private val model: GenerativeModel? by lazy { runCatching { Generation.getClient() }.getOrNull() }

    suspend fun status(): Status {
        val m = model ?: return Status.UNAVAILABLE
        return runCatching {
            when (m.checkStatus()) {
                FeatureStatus.AVAILABLE -> Status.AVAILABLE
                FeatureStatus.DOWNLOADABLE -> Status.DOWNLOADABLE
                FeatureStatus.DOWNLOADING -> Status.DOWNLOADING
                else -> Status.UNAVAILABLE
            }
        }.getOrDefault(Status.UNAVAILABLE)
    }

    /** モデルの取得を AICore に依頼して完了まで待つ（取得自体はシステム側が行う） */
    suspend fun download(): Boolean {
        val m = model ?: return false
        return runCatching { m.download().collect { } }.isSuccess && status() == Status.AVAILABLE
    }

    suspend fun modelName(): String? = runCatching { model?.getBaseModelName() }.getOrNull()

    sealed interface Result {
        data class Text(val text: String) : Result
        data class Failed(val errorCode: Int?) : Result
    }

    suspend fun generate(system: String, prompt: String): Result {
        val m = model ?: return Result.Failed(null)
        return try {
            val request = generateContentRequest(SystemInstruction(system), TextPart(prompt)) {
                temperature = 0.9f
                topK = 40
                candidateCount = 1
                maxOutputTokens = 512
            }
            val text = m.generateContent(request).candidates.firstOrNull()?.text
            if (text.isNullOrBlank()) Result.Failed(null) else Result.Text(text)
        } catch (e: GenAiException) {
            Result.Failed(e.errorCode)
        } catch (e: Exception) {
            Result.Failed(null)
        }
    }

    fun close() {
        runCatching { model?.close() }
    }
}
