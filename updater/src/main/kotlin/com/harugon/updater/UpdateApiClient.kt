package com.harugon.updater

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/** 配信コントローラーが返したエラー（9.4）。 */
class UpdateApiException(val httpStatus: Int, val code: String, message: String) : IOException("$httpStatus $code: $message") {
    /** 時間をおけば直る可能性がある失敗か（リトライの判断に使う）。 */
    val isTransient: Boolean get() = httpStatus == 429 || httpStatus >= 500
}

/**
 * 配信コントローラーとの通信（12.2）。GitHub には直接つながず、認証情報も持たない。
 * HTTPS 以外の URL は扱わない（17.2）。
 */
internal class UpdateApiClient(
    private val config: UpdaterConfig,
    private val tokenProvider: suspend () -> String?,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun check(versionCode: Long, sdkInt: Int): CheckResponse = withContext(Dispatchers.IO) {
        val url = "${config.apiBase}/apps/${enc(config.appId)}/check" +
            "?versionCode=$versionCode&sdkInt=$sdkInt&channel=${enc(config.channel)}"
        getJson(url, CheckResponse.serializer())
    }

    /**
     * APK を開く。呼び出し側がストリームを閉じる。
     * @return 本体のストリームと Content-Length（不明なら -1）
     */
    suspend fun openApk(downloadUrl: String): Pair<InputStream, Long> = withContext(Dispatchers.IO) {
        if (!UpdateChecker.isAllowedDownloadUrl(downloadUrl, config.apiBase)) throw IOException("download URL is not allowed")
        val conn = open(downloadUrl, accept = "application/vnd.android.package-archive")
        val status = conn.responseCode
        if (status != 200) {
            val err = readError(conn)
            conn.disconnect()
            throw UpdateApiException(status, err.code, err.message)
        }
        conn.inputStream to conn.contentLengthLong
    }

    private suspend fun <T> getJson(url: String, serializer: KSerializer<T>): T {
        val conn = open(url, accept = "application/json")
        try {
            val status = conn.responseCode
            if (status != 200) {
                val err = readError(conn)
                throw UpdateApiException(status, err.code, err.message)
            }
            val text = conn.inputStream.use { it.readBounded(MAX_JSON_BYTES) }
            val envelope = json.decodeFromString(ApiEnvelope.serializer(serializer), text)
            return envelope.data ?: throw UpdateApiException(status, envelope.error?.code ?: "EMPTY", "empty response")
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun open(url: String, accept: String): HttpURLConnection {
        val u = URL(url)
        require(u.protocol == "https") { "https is required" }
        val conn = u.openConnection() as HttpsURLConnection
        conn.connectTimeout = config.connectTimeoutMs
        conn.readTimeout = config.readTimeoutMs
        // リダイレクトで別ホストへ飛ばない（認証ヘッダーを他所へ送らない）
        conn.instanceFollowRedirects = false
        conn.useCaches = false
        conn.setRequestProperty("Accept", accept)
        conn.setRequestProperty("User-Agent", "harugon-updater/${BuildInfo.VERSION}")
        tokenProvider()?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        return conn
    }

    private fun readError(conn: HttpURLConnection): ApiError {
        val text = runCatching { conn.errorStream?.use { it.readBounded(MAX_JSON_BYTES) } }.getOrNull() ?: return ApiError("HTTP_${conn.responseCode}")
        return runCatching { json.decodeFromString(ApiEnvelope.serializer(ApiError.serializer()), text).error }.getOrNull()
            ?: ApiError("HTTP_${conn.responseCode}")
    }

    private fun InputStream.readBounded(max: Int): String {
        val bytes = readNBytesCompat(max + 1)
        if (bytes.size > max) throw IOException("response too large")
        return String(bytes, Charsets.UTF_8)
    }

    private fun InputStream.readNBytesCompat(n: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < n) {
            val r = read(buf, 0, minOf(buf.size, n - total))
            if (r < 0) break
            out.write(buf, 0, r)
            total += r
        }
        return out.toByteArray()
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private companion object {
        const val MAX_JSON_BYTES = 256 * 1024
    }
}

internal object BuildInfo {
    const val VERSION = "1.0.0"
}
