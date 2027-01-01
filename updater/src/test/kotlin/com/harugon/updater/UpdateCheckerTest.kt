package com.harugon.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val base = "https://updates.example.com"
    private val local = LocalAppInfo("com.harugon.manalog.app", 1001, 37)

    /** Worker の `GET /manalog.json` が返す形（update.json があるとき）。 */
    private fun res(
        code: Long? = 1012,
        pkg: String? = "com.harugon.manalog.app",
        minSdk: Int? = 37,
        url: String? = "$base/manalog.apk",
        sha: String? = "A".repeat(64),
        cert: String? = "b".repeat(64),
        tag: String? = "v1.4.0",
        size: Long? = 100,
    ) = UpdateJson(
        appId = "manalog",
        name = "ともしびログ",
        packageName = pkg,
        versionName = "1.4.0",
        versionCode = code,
        releaseTag = tag,
        downloadUrl = url,
        apkAssetName = "manalog-1.4.0.apk",
        sizeBytes = size,
        sha256 = sha,
        signingCertificateSha256 = cert,
        minSdk = minSdk,
        targetSdk = 37,
        publishedAt = "2026-12-12T09:00:00Z",
        releaseNotes = "notes",
    )

    @Test fun newerVersionIsAvailable() {
        val d = UpdateChecker.decide(local, res(), base)
        assertTrue(d is CheckDecision.Available)
        d as CheckDecision.Available
        assertEquals(1012L, d.info.versionCode)
        assertEquals("1.4.0", d.info.versionName)
        assertEquals("a".repeat(64), d.info.sha256) // 小文字にそろえる
        assertEquals("$base/manalog.apk", d.info.downloadUrl)
    }

    @Test fun sameOrLowerVersionIsNotAnUpdate() { // TC-003・TC-020
        assertEquals(CheckDecision.UpToDate, UpdateChecker.decide(local, res(code = 1001), base))
        assertEquals(CheckDecision.UpToDate, UpdateChecker.decide(local, res(code = 900), base))
    }

    @Test fun missingVersionCodeIsInvalid() { // update.json が無いリリースは版の新旧を決められない
        assertTrue(UpdateChecker.decide(local, res(code = null), base) is CheckDecision.Invalid)
    }

    @Test fun releaseWithoutDigestsStillWorks() { // sha256・署名証明書は null でもよい（端末側は APK 自身の署名で確かめる）
        val d = UpdateChecker.decide(local, res(sha = null, cert = null, minSdk = null), base)
        assertTrue(d is CheckDecision.Available)
        d as CheckDecision.Available
        assertNull(d.info.sha256)
        assertNull(d.info.signingCertificateSha256)
        assertEquals(0, d.info.minSdk)
    }

    @Test fun otherPackageIsRejected() { // TC-007
        assertTrue(UpdateChecker.decide(local, res(pkg = "com.evil"), base) is CheckDecision.Invalid)
        assertTrue(UpdateChecker.decide(local, res(pkg = null), base) is CheckDecision.Invalid)
    }

    @Test fun unsupportedSdkIsNotApplicable() { // TC-025
        assertEquals(CheckDecision.NotApplicable("INCOMPATIBLE_SDK"), UpdateChecker.decide(local, res(minSdk = 38), base))
    }

    @Test fun malformedFieldsAreRejected() {
        assertTrue(UpdateChecker.decide(local, res(sha = "xyz"), base) is CheckDecision.Invalid)
        assertTrue(UpdateChecker.decide(local, res(cert = "xyz"), base) is CheckDecision.Invalid)
        assertTrue(UpdateChecker.decide(local, res(tag = "build-18"), base) is CheckDecision.Invalid)
        assertTrue(UpdateChecker.decide(local, res(size = null), base) is CheckDecision.Invalid)
        assertTrue(UpdateChecker.decide(local, res(url = null), base) is CheckDecision.Invalid)
    }

    @Test fun downloadMustStayOnTheConfiguredHost() {
        assertTrue(UpdateChecker.decide(local, res(url = "https://evil.example.com/manalog.apk"), base) is CheckDecision.Invalid)
        assertFalse(UpdateChecker.isAllowedDownloadUrl("http://updates.example.com/manalog.apk", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com:8443/manalog.apk", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://user@updates.example.com/manalog.apk", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com/../x", base))
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://UPDATES.example.com/manalog.apk", base))
        // ベース URL にパスがあるときは、その配下だけ
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com/other/manalog.apk", "https://updates.example.com/updates"))
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com/updates/manalog.apk", "https://updates.example.com/updates/"))
    }

    @Test fun workerResponseIsParsed() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val body = """{"appId":"manalog","name":"ともしびログ","packageName":"com.harugon.manalog.app","versionName":"1.4.0","versionCode":1012,
            |"releaseTag":"v1.4.0","downloadUrl":"$base/manalog.apk","apkAssetName":"manalog-1.4.0.apk","sizeBytes":100,"sha256":null,
            |"signingCertificateSha256":null,"minSdk":37,"targetSdk":37,"publishedAt":null,"releaseNotes":""}""".trimMargin()
        val parsed = json.decodeFromString(UpdateJson.serializer(), body)
        assertEquals(1012L, parsed.versionCode)
        assertNull(parsed.sha256)
        assertTrue(UpdateChecker.decide(local, parsed, base) is CheckDecision.Available)
    }
}
