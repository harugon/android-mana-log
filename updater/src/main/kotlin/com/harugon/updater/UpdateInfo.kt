package com.harugon.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 配信 Worker の `GET /{appId}.json` のレスポンス。
 * Release に update.json を置いていない項目は null で返ってくる（取れない項目は端末側で検証を省く）。
 */
@Serializable
internal data class UpdateJson(
    val appId: String? = null,
    val name: String? = null,
    val packageName: String? = null,
    val versionName: String? = null,
    val versionCode: Long? = null,
    val releaseTag: String? = null,
    val downloadUrl: String? = null,
    val apkAssetName: String? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val signingCertificateSha256: String? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val publishedAt: String? = null,
    val releaseNotes: String? = null,
)

/** 配信エラー（Worker は本文にプレーンテキストを返すので、HTTP ステータスだけを見る）。 */
internal data class ApiError(val code: String = "UNKNOWN", val message: String = "")

/** 更新の対象となるリリース。sha256 と signingCertificateSha256 は update.json があるときだけ入る。 */
@Serializable
data class UpdateInfo(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val releaseTag: String,
    /** 0 は不明（update.json なし）。APK 自身の minSdk は検証で別に確かめる。 */
    val minSdk: Int,
    val targetSdk: Int,
    val sizeBytes: Long,
    val sha256: String? = null,
    val signingCertificateSha256: String? = null,
    val downloadUrl: String,
    val forceUpdate: Boolean = false,
    val publishedAt: String? = null,
    val releaseNotes: String = "",
)

/** 更新履歴の1件（16章「更新履歴」）。 */
@Serializable
data class UpdateHistoryEntry(
    @SerialName("at") val atEpochMillis: Long,
    val versionName: String,
    val versionCode: Long,
    val result: String,
    val message: String? = null,
)
