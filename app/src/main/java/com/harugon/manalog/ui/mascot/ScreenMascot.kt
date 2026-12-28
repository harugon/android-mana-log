package com.harugon.manalog.ui.mascot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.StatsBundle

private val SCREEN_MASCOT = 100.dp

/** 各画面のいちばん上で出迎えるともしび。タップで別のひとこと、続けてタップでくすぐったがる */
@Composable
fun ScreenMascot(place: ScreenTalk.Place, s: StatsBundle, modifier: Modifier = Modifier) {
    ScreenMascot(s, if (s.today.achieved) MascotMood.CELEBRATE else MascotMood.CHEER, modifier) { ScreenTalk.line(place, it) }
}

/** 日ごとの記録を開いたときのともしび。その日の結果に合わせた表情で話す */
@Composable
fun DayMascot(status: DayStatus, learned: Boolean, s: StatsBundle, modifier: Modifier = Modifier) {
    ScreenMascot(s, ScreenTalk.dayMood(status, learned), modifier) { ScreenTalk.day(status, learned, it) }
}

@Composable
private fun ScreenMascot(s: StatsBundle, mood: MascotMood, modifier: Modifier, line: (Int) -> String) {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    MascotCard(
        message = line(taps),
        mood = mood,
        aiGenerated = false,
        celebrateKey = 0,
        onTap = { taps++ },
        modifier = modifier,
        level = s.growth.level.level,
        animate = s.snapshot.settings.growth.animation,
        size = SCREEN_MASCOT,
    )
}
