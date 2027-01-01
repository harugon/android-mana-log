package com.harugon.manalog.ui.mascot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.HomeLife
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.domain.logic.ScreenTalk
import com.harugon.manalog.domain.model.DayStatus
import com.harugon.manalog.ui.StatsBundle
import kotlinx.coroutines.delay

private val SCREEN_MASCOT = 100.dp

/**
 * 各画面のいちばん上で出迎えるともしび。タップで別のひとこと、続けてタップでくすぐったがる
 * @param opening 最初に話すこと（null のときは、その画面のひとこと）
 * @param asks [opening] に返事ができる（「見せて」のボタンがある）
 * @param away 同じ画面の別の場所（グラフの横など）へ出向いている
 */
@Composable
fun ScreenMascot(place: ScreenTalk.Place, s: StatsBundle, modifier: Modifier = Modifier, opening: String? = null, asks: Boolean = false, away: Boolean = false) {
    ScreenMascot(s, screenMood(s), modifier, along = true, away = away, asks = asks && !away) { taps ->
        when {
            away -> ScreenTalk.AWAY
            opening == null -> ScreenTalk.line(place, taps)
            taps == 0 -> opening
            else -> ScreenTalk.line(place, taps - 1)
        }
    }
}

private fun screenMood(s: StatsBundle) = if (s.today.achieved) MascotMood.CELEBRATE else MascotMood.CHEER

/** 出迎えてから、ホームでしていたことの続きに戻るまでの時間 */
private const val GREETING_MILLIS = 6_000L

/**
 * ともしびが、ひとことに添えて手伝うときの返事のボタン。吹き出しの下に出す
 * @param no 断る言葉（null のときは、断るボタンを出さない）
 */
@Composable
internal fun MascotReplies(yes: String, onYes: () -> Unit, modifier: Modifier = Modifier, no: String? = null, onNo: () -> Unit = {}) {
    Row(modifier.tomoshibiAwaits(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (no != null) TextButton(onClick = onNo) { Text(no, maxLines = 1) }
        FilledTonalButton(onClick = onYes, contentPadding = ButtonDefaults.SmallContentPadding) { Text(yes, maxLines = 1) }
    }
}

/** 日ごとの記録を開いたときのともしび。その日の結果に合わせた表情で話す */
@Composable
fun DayMascot(status: DayStatus, learned: Boolean, s: StatsBundle, modifier: Modifier = Modifier) {
    ScreenMascot(s, ScreenTalk.dayMood(status, learned), modifier, along = false) { ScreenTalk.day(status, learned, it) }
}

@Composable
private fun ScreenMascot(s: StatsBundle, mood: MascotMood, modifier: Modifier, along: Boolean, away: Boolean = false, asks: Boolean = false, line: (Int) -> String) {
    var taps by rememberSaveable { mutableIntStateOf(0) }
    val day = LocalTomoshibiDay.current.takeIf { along }
    // まずはこちらを見て出迎え、話し終えたら、ホームでしていたことの続きに戻る
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(taps) {
        settled = false
        delay(GREETING_MILLIS)
        settled = true
    }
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
        habit = day?.along.takeIf { settled },
        pace = HomeLife.pace(day?.scene, reading = true),
        away = away,
        // タップされて別の話をしているあいだは、返事を待たない
        asks = asks && taps == 0,
    )
}
