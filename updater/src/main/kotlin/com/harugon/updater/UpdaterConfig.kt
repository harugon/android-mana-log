package com.harugon.updater

import androidx.annotation.DrawableRes

/**
 * updater の設定。アプリの Application.onCreate で [Updater.initialize] に渡す。
 *
 * @param baseUrl 配信コントローラーの API ベース URL（例: `https://updates.example.com/api/v1`）。https 必須。
 * @param appId 配信コントローラーに登録したアプリ ID（APPS_CONFIG のキー）。
 * @param isDebugBuild アプリの `BuildConfig.DEBUG`。true の間は自動更新を一切行わない（6.3）。
 */
data class UpdaterConfig(
    val baseUrl: String,
    val appId: String,
    val isDebugBuild: Boolean,
    val channel: String = "stable",
    /** バックグラウンド確認の間隔（15章）。WorkManager の下限は 15 分。 */
    val checkIntervalMinutes: Long = 6 * 60,
    /** 起動時確認の最短間隔（15章）。 */
    val launchCheckMinIntervalMinutes: Long = 15,
    /** バックグラウンド処理の連続リトライ上限（15章）。 */
    val maxRetries: Int = 5,
    /** 通知の小アイコン。アプリ側のモノクロアイコンを渡すとよい。 */
    @DrawableRes val notificationIcon: Int = android.R.drawable.stat_sys_download_done,
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 30_000,
) {
    init {
        require(baseUrl.startsWith("https://")) { "baseUrl must use https" }
        require(APP_ID.matches(appId)) { "invalid appId" }
        require(checkIntervalMinutes >= 15) { "checkIntervalMinutes must be >= 15" }
    }

    /** 末尾のスラッシュを除いたベース URL。 */
    internal val apiBase: String get() = baseUrl.trimEnd('/')

    private companion object {
        val APP_ID = Regex("^[a-z0-9][a-z0-9-]{0,62}$")
    }
}
