package com.harugon.manalog.ui

import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import com.harugon.manalog.data.ai.ErrorCodes
import com.harugon.manalog.domain.usecase.CheerService.AiState
import com.harugon.manalog.ui.settings.AiCheerStatus
import com.harugon.manalog.ui.theme.ManaLogTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 設定画面の「AI でひとことを作る」の状態表示。言い切り方・調べ直し・コピーを確かめる */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class AiCheerStatusTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File(System.getProperty("manalog.screenshotDir") ?: "build/screenshots").apply { mkdirs() }

    private val details = """
        アプリ: 1.4.6
        端末: samsung SM-S938Q / Android 17（API 37）
        AICore: 0.release.example（1）
        checkStatus: UNAVAILABLE（0）
        速いモデル: UNAVAILABLE（0）
        試用版のモデル: DOWNLOADABLE（1）
        調べた時刻: 2026-12-26 20:30:00
    """.trimIndent()

    @Test
    fun problemsShowReasonDetailsAndRetry() {
        var state by mutableStateOf(AiState.UNAVAILABLE)
        var error by mutableStateOf<Int?>(ErrorCodes.STATUS_UNAVAILABLE)
        var retries = 0
        compose.setContent {
            ManaLogTheme {
                Surface {
                    Column(Modifier.padding(vertical = 24.dp)) {
                        AiCheerStatus(state, error, details, onRetry = { retries++ })
                    }
                }
            }
        }
        compose.onNodeWithText("まだ使えません").assertExists()
        compose.onAllNodesWithText("この端末では利用できません").assertCountEquals(0)
        capture("60_ai_status_unavailable")

        compose.onNodeWithText("もう一度調べる").performClick()
        assertEquals(1, retries)
        compose.onNodeWithText("詳しい情報をコピー").performClick()
        val copied = compose.activity.getSystemService(ClipboardManager::class.java)
            .primaryClip?.getItemAt(0)?.text.toString()
        assertTrue(copied, copied.contains("checkStatus: UNAVAILABLE（0）"))

        state = AiState.CHECK_FAILED
        error = ErrorCodes.CLIENT_UNAVAILABLE
        compose.waitForIdle()
        compose.onNodeWithText("確認できませんでした").assertExists()
        compose.onAllNodesWithText("この端末では利用できません").assertCountEquals(0)
        capture("61_ai_status_check_failed")

        // 長い状態でも「状態」と重ならない（v1.4.6 では「状態」が縦に折れて重なっていた）
        state = AiState.FAILED
        error = ErrorCodes.UNUSABLE_RESPONSE
        compose.waitForIdle()
        val label = compose.onNodeWithText("状態", useUnmergedTree = true).getBoundsInRoot()
        val value = compose.onNodeWithText("作成できませんでした", substring = true, useUnmergedTree = true).getBoundsInRoot()
        assertTrue("$label $value", label.right <= value.left)
        assertTrue("「状態」が横1行に収まる: $label", label.right - label.left > label.bottom - label.top)
        capture("62_ai_status_failed")

        // 使えているときは、詳しい情報も「もう一度調べる」も出さない
        state = AiState.ACTIVE
        error = null
        compose.waitForIdle()
        compose.onNodeWithText("今日のひとことを作り直す").assertExists()
        compose.onAllNodesWithText("もう一度調べる").assertCountEquals(0)
        compose.onAllNodesWithText("詳しい情報をコピー").assertCountEquals(0)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val bitmap = compose.runOnUiThread { compose.activity.window.decorView.drawToBitmap() }
        File(outDir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
