package com.harugon.manalog

import android.content.pm.PackageManager
import io.sentry.Sentry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], application = ManaLogApp::class)
class SentryConfigurationTest {
    @Test
    fun debugBuildDoesNotInitializeSentry() {
        val app = RuntimeEnvironment.getApplication() as ManaLogApp
        val info = app.packageManager.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        assertEquals("", BuildConfig.SENTRY_DSN)
        assertFalse(info.metaData.getBoolean("io.sentry.auto-init", true))
        assertFalse(Sentry.isEnabled())
    }
}
