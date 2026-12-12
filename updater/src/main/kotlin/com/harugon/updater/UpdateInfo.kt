package com.harugon.updater

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 配信コントローラーのレスポンス（9章）。 */
@Serializable
internal data class ApiEnvelope<T>(
    val success: Boolean,
    val data: T? = null,
    val error: ApiError? = null,
)

@Serializable
internal data class ApiError(val code: String = "UNKNOWN", val message: String = "")

/** `GET /apps/{appId}/check` の data（9.2）。 */
@Serializable
internal data class CheckResponse(
    val updateAvailable: Boolean,
    val currentVersionCode: Long,
    val latestVersionCode: Long,
    val latestVersionName: String? = null,
    val releaseTag: String? = null,
    val forceUpdate: Boolean = false,
    val downloadUrl: String? = null,
    val packageName: String? = null,
    val minSdk: Int? = null,
    val targetSdk: Int? = null,
    val sizeBytes: Long? = null,
    val sha256: String? = null,
    val signingCertificateSha256: String? = null,
    val publishedAt: String? = null,
    val releaseNotes: String? = null,
    val reason: String? = null,
)

/** 更新の対象となるリリース。端末側の検証（13章）に必要な値をすべて持つ。 */
@Serializable
data class UpdateInfo(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val releaseTag: String,
    val minSdk: Int,
    val targetSdk: Int,
    val sizeBytes: Long,
    val sha256: String,
    val signingCertificateSha256: String,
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
