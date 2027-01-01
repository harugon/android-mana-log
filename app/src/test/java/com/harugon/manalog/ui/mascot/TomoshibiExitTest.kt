package com.harugon.manalog.ui.mascot

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.harugon.manalog.domain.logic.MascotMood
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 本物の画面の切り替えで、ともしびが出ていき、帰ってくること */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class TomoshibiExitTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController
    private lateinit var traveler: TomoshibiTraveler

    private fun show() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            TravelLayer(Modifier.fillMaxSize()) {
                traveler = LocalTraveler.current!!
                nav = rememberNavController()
                NavHost(nav, startDestination = "home") {
                    composable("home") { Box(Modifier.padding(start = 20.dp, top = 60.dp)) { Tomoshibi(MascotMood.IDLE, 0, seat = true) } }
                    composable("day") { Box(Modifier.padding(start = 200.dp, top = 200.dp)) { Tomoshibi(MascotMood.IDLE, 0, seat = true) } }
                    composable("edit") { Box(Modifier.fillMaxSize()) }
                    composable("done") { Box(Modifier.fillMaxSize()) { TomoshibiAppearsHere() } }
                }
            }
        }
        run(1_500)
    }

    private fun run(millis: Int) = repeat(millis / 16) { compose.mainClock.advanceTimeBy(16) }

    /** 切り替えているあいだの移動を、順に集める */
    private fun trips(block: () -> Unit): List<Trip> {
        compose.runOnUiThread(block)
        val seen = ArrayList<Trip>()
        repeat(120) {
            compose.mainClock.advanceTimeBy(16)
            traveler.trip?.let { if (seen.lastOrNull() !== it) seen += it }
        }
        return seen
    }

    @Test
    fun runsOutWhenTheNextScreenHasNoSeatAndWalksBack() {
        show()
        val out = trips { nav.navigate("edit") }
        assertTrue("端へ駆けていく: ${out.size}", out.size == 1 && out[0].leaving && out[0].direction < 0)
        assertNull("出ていったあとは、どこにもいない", traveler.trip)
        val back = trips { nav.popBackStack() }
        assertTrue("同じ端から歩いて帰る: ${back.size}", back.size == 1 && back[0].walking && !back[0].leaving && back[0].direction > 0)
    }

    @Test
    fun leapsWithoutRunningOutWhenTheNextScreenHasASeat() {
        show()
        for (go in listOf<() -> Unit>({ nav.navigate("day") }, { nav.popBackStack() })) {
            val t = trips(go)
            assertTrue("跳び移るだけ: ${t.size}", t.size == 1 && !t[0].leaving && !t[0].walking)
        }
    }

    @Test
    fun doesNotRunOutWhenAnotherOneAppearsOrTheAppIsLeft() {
        show()
        assertTrue(trips { nav.navigate("done") }.isEmpty())
        assertFalse("戻るときも、二匹にならない", trips { nav.popBackStack() }.any { it.leaving })
        // ほかのアプリに切り替えて、戻る
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        run(400)
        assertNull(traveler.trip)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        run(400)
        assertNull("何もなかったように、そこにいる", traveler.trip)
    }
}
