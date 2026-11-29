package com.harugon.manalog

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.harugon.manalog.ui.ManaLogRoot
import com.harugon.manalog.ui.theme.ManaLogTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    /** 通知などから指定された遷移先 */
    private val routeRequest = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) routeRequest.value = intent?.getStringExtra(EXTRA_ROUTE)
        val container = (application as ManaLogApp).container
        setContent {
            ManaLogTheme {
                ManaLogRoot(container = container, routeRequest = routeRequest, onRouteConsumed = { routeRequest.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        routeRequest.value = intent.getStringExtra(EXTRA_ROUTE)
    }

    companion object {
        const val EXTRA_ROUTE = "route"
        const val ROUTE_APPS = "apps"
        /** ウィジェットの「学習する」：学習セッションを開始して対象アプリを開く */
        const val ROUTE_STUDY = "study"
        /** 勉強タイマー（通知のタップ先） */
        const val ROUTE_TIMER = "timer"
        /** 学習の森（ともしび育成ウィジェットから） */
        const val ROUTE_FOREST = "forest"
    }
}
