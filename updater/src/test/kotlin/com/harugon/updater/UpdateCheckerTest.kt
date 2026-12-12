package com.harugon.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val base = "https://updates.example.com/api/v1"
    private val local = LocalAppInfo("com.harugon.ocapture", 1001, 37)

    private fun res(
        latest: Long = 1012,
        pkg: String? = "com.harugon.ocapture",
        minSdk: Int? = 37,
        url: String? = "$base/apps/ocapture/releases/v0.4.0/apk",
        sha: String? = "A".repeat(64),
        available: Boolean = true,
        reason: String? = null,
    ) = CheckResponse(
        updateAvailable = available,
        currentVersionCode = local.versionCode,
        latestVersionCode = latest,
        latestVersionName = "0.4.0",
        releaseTag = "v0.4.0",
        downloadUrl = url,
        packageName = pkg,
        minSdk = minSdk,
        targetSdk = 37,
        sizeBytes = 100,
        sha256 = sha,
        signingCertificateSha256 = "b".repeat(64),
        reason = reason,
    )

    @Test fun newerVersionIsAvailable() {
        val d = UpdateChecker.decide(local, res(), base)
        assertTrue(d is CheckDecision.Available)
        d as CheckDecision.Available
        assertEquals(1012L, d.info.versionCode)
        assertEquals("a".repeat(64), d.info.sha256) // 小文字にそろえる
    }

    @Test fun sameOrLowerVersionIsNotAnUpdate() { // TC-003・TC-020
        assertEquals(CheckDecision.UpToDate, UpdateChecker.decide(local, res(latest = 1001), base))
        assertEquals(CheckDecision.UpToDate, UpdateChecker.decide(local, res(latest = 900), base))
    }

    @Test fun serverSaysNoUpdate() {
        assertEquals(CheckDecision.UpToDate, UpdateChecker.decide(local, res(available = false), base))
        assertEquals(CheckDecision.NotApplicable("RELEASE_BLOCKED"), UpdateChecker.decide(local, res(available = false, reason = "RELEASE_BLOCKED"), base))
    }

    @Test fun otherPackageIsRejected() { // TC-007
        assertTrue(UpdateChecker.decide(local, res(pkg = "com.evil"), base) is CheckDecision.Invalid)
    }

    @Test fun unsupportedSdkIsNotApplicable() { // TC-025
        assertEquals(CheckDecision.NotApplicable("INCOMPATIBLE_SDK"), UpdateChecker.decide(local, res(minSdk = 38), base))
    }

    @Test fun malformedDigestIsRejected() {
        assertTrue(UpdateChecker.decide(local, res(sha = "xyz"), base) is CheckDecision.Invalid)
    }

    @Test fun downloadMustStayOnTheConfiguredHost() {
        assertTrue(UpdateChecker.decide(local, res(url = "https://evil.example.com/api/v1/apps/ocapture/releases/v0.4.0/apk"), base) is CheckDecision.Invalid)
        assertFalse(UpdateChecker.isAllowedDownloadUrl("http://updates.example.com/api/v1/x", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com:8443/api/v1/x", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://user@updates.example.com/api/v1/x", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com/api/v1/../../x", base))
        assertFalse(UpdateChecker.isAllowedDownloadUrl("https://updates.example.com/other/x", base))
        assertTrue(UpdateChecker.isAllowedDownloadUrl("https://UPDATES.example.com/api/v1/apps/a/releases/v1.0.0/apk", base))
    }
}
