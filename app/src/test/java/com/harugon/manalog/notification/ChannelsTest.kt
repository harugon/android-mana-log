package com.harugon.manalog.notification

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import com.harugon.manalog.haptics.HapticPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 振動を変えるためにチャンネルを作り直しても、ユーザーの設定を引き継ぐ */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ChannelsTest {
    private val nm = ApplicationProvider.getApplicationContext<Application>().getSystemService(NotificationManager::class.java)

    private fun fresh() = NotificationChannel("new", "新", NotificationManager.IMPORTANCE_HIGH).apply {
        setVibrationEffect(HapticPlayer.notice())
        enableVibration(true)
    }

    @Test
    fun newInstallJustCreates() {
        nm.replaceChannel("old", fresh(), keepVibrationOff = true)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel("new").importance)
        assertTrue(nm.getNotificationChannel("new").shouldVibrate())
    }

    @Test
    fun keepsWhatTheUserTurnedOff() {
        nm.createNotificationChannel(NotificationChannel("old", "旧", NotificationManager.IMPORTANCE_NONE).apply { enableVibration(false) })
        nm.replaceChannel("old", fresh(), keepVibrationOff = true)
        assertNull(nm.getNotificationChannel("old"))
        assertEquals(NotificationManager.IMPORTANCE_NONE, nm.getNotificationChannel("new").importance)
        assertFalse(nm.getNotificationChannel("new").shouldVibrate())
    }

    @Test
    fun addsVibrationWhereThereWasNone() {
        nm.createNotificationChannel(NotificationChannel("old", "旧", NotificationManager.IMPORTANCE_DEFAULT))
        nm.replaceChannel("old", fresh(), keepVibrationOff = false)
        assertTrue(nm.getNotificationChannel("new").shouldVibrate())
    }
}
