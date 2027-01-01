package com.harugon.manalog.ui.home

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.HomeLife
import com.harugon.manalog.domain.logic.MascotHabit
import com.harugon.manalog.domain.logic.MascotTouch
import com.harugon.manalog.domain.logic.TomoshibiAgent
import com.harugon.manalog.domain.model.GrowthState
import com.harugon.manalog.ui.CheerUi
import com.harugon.manalog.ui.common.SectionCard
import com.harugon.manalog.ui.forest.ForestBackdrop
import com.harugon.manalog.ui.forest.ForestScene
import com.harugon.manalog.ui.forest.GrowthProgress
import com.harugon.manalog.ui.forest.drawLantern
import com.harugon.manalog.ui.forest.drawLanternGlow
import com.harugon.manalog.ui.mascot.MascotCard
import com.harugon.manalog.ui.mascot.MascotReplies
import com.harugon.manalog.ui.mascot.SpeechBubble
import com.harugon.manalog.ui.mascot.Tomoshibi
import com.harugon.manalog.ui.mascot.TOMOSHIBI_SPAN
import com.harugon.manalog.ui.mascot.mascotSemantics
import com.harugon.manalog.ui.mascot.rememberMascotChat
import com.harugon.manalog.ui.mascot.rememberTelling
import com.harugon.manalog.ui.mascot.rememberTomoshibiController
import com.harugon.manalog.ui.mascot.tomoshibiScale
import com.harugon.manalog.ui.mascot.tomoshibiTouch

/** ホームでのともしびの過ごし方。[habit] はくり返す動き、[arrivals] が変わるたびに [entrance] で登場する */
internal data class HomeMascot(
    val scene: HomeLife.Scene,
    val habit: MascotHabit?,
    val radiance: Float,
    val lantern: Boolean,
    val entrance: HomeLife.Entrance = HomeLife.Entrance.NONE,
    val arrivals: Int = 0,
)

/** ともしびの「手伝おうか？」への返事。[onYes] は、手伝う内容ごとに呼び出し側で決める */
internal class HelpReply(val help: TomoshibiAgent.Help?, val onYes: (TomoshibiAgent.Help) -> Unit, val onNo: () -> Unit)

/** 手伝うことがあるときだけ、返事のボタンを出す。断れるのは、勉強の誘いだけ（ほかは、押さなければよい） */
@Composable
internal fun HelpReplies(reply: HelpReply, modifier: Modifier = Modifier) {
    Box(Modifier.fillMaxWidth().animateContentSize(), contentAlignment = Alignment.CenterEnd) {
        val help = reply.help ?: return@Box
        MascotReplies(
            yes = when (help) {
                is TomoshibiAgent.Help.Study -> "${help.minutes}分だけやってみる"
                TomoshibiAgent.Help.Charts -> "見せて"
                TomoshibiAgent.Help.Memories -> "思い出を見る"
            },
            onYes = { reply.onYes(help) },
            modifier = modifier,
            no = "またあとで".takeIf { help is TomoshibiAgent.Help.Study },
            onNo = reply.onNo,
        )
    }
}

private val MASCOT = 168.dp

/** 吹き出しの高さ（2行分）。ひとことの長さが変わっても、下のカードが動かないようにする */
private val BUBBLE_ROOM = 78.dp

/**
 * ホームのいちばん上の、ともしびの居場所。育てた森を背景に大きく立ち、時間帯に合わせて過ごしている。
 * 今日の学習が進むほど、炎が輝いて、まわりの景色も明るくなる。
 * なでる・押さえる・持ち上げる・転がす・ハイタッチができ、指のほうを目で追う。
 */
@Composable
internal fun TomoshibiStage(
    growth: GrowthState,
    forest: ForestScene,
    cheer: CheerUi,
    life: HomeMascot,
    reply: HelpReply,
    celebrateKey: Int,
    animate: Boolean,
    onTap: () -> Unit,
    onCollapse: () -> Unit,
    onOpenForest: () -> Unit,
) {
    val controller = rememberTomoshibiController(cheer.mood, growth.level.level)
    val chat = rememberMascotChat(controller, cheer.mood, animate, onTap)
    val shown = chat.reaction ?: cheer.message
    val telling = rememberTelling(controller, shown, chat.still, asks = reply.help != null && chat.reaction == null, quick = chat.reaction != null)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.extraLargeIncreased,
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .clipToBounds()
                .mascotSemantics(shown, tapLabel = "別のひとことを聞く", chat)
                .tomoshibiTouch(controller, lively = !chat.still, onTap = chat::tap, onTouch = chat::touch),
        ) {
            // 端から端まで歩いたり、転がったりできる
            val unit = MASCOT.value / TOMOSHIBI_SPAN * tomoshibiScale(growth.level.level)
            val room = ((maxWidth.value / 2) / unit - BODY_HALF).coerceAtLeast(0f)
            SideEffect {
                controller.motion.roomLeft = room
                controller.motion.roomRight = room
                controller.motion.roomTop = LIFT_ROOM.value / unit
            }
            LaunchedEffect(life.arrivals) {
                if (life.arrivals > 0 && !chat.still) controller.enter(life.entrance)
            }
            ForestBackdrop(forest, chat.still, Modifier.matchParentSize())
            Canvas(Modifier.matchParentSize()) {
                drawWarmth(life.radiance)
                if (life.lantern) drawNightLight()
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                SpeechBubble(
                    telling.text,
                    cheer.aiGenerated && chat.reaction == null,
                    Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp).widthIn(max = 420.dp).heightIn(min = BUBBLE_ROOM).wrapContentHeight(Alignment.Bottom),
                    below = true,
                    room = shown,
                    voice = telling.voice,
                )
                Tomoshibi(
                    mood = cheer.mood,
                    celebrateKey = celebrateKey,
                    // 炎の先のすき間だけ吹き出しに近づけ、足もとは森の地面に合わせる
                    modifier = Modifier.offset(y = (-4).dp),
                    size = MASCOT,
                    level = growth.level.level,
                    animate = animate,
                    habit = life.habit,
                    radiance = life.radiance,
                    roam = if (life.scene == HomeLife.Scene.STROLL || life.scene == HomeLife.Scene.MORNING) room else 0f,
                    onLand = { chat.touch(MascotTouch.LAND) },
                    seat = true,
                    pace = HomeLife.pace(life.scene),
                    controller = controller,
                )
            }
        }
        HelpReplies(reply, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GrowthProgress(growth, animate, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            FilledTonalButton(onClick = onOpenForest, contentPadding = ButtonDefaults.SmallContentPadding) { Text("森を見に行く", maxLines = 1) }
            IconButton(onClick = onCollapse) {
                Icon(Icons.Rounded.ExpandLess, contentDescription = "学習の森のプレビューを折りたたむ")
            }
        }
    }
}

/** 折りたたんだときの育成カード。ともしびと吹き出しに、レベルの進み具合だけを添える */
@Composable
internal fun TomoshibiCompactCard(
    growth: GrowthState,
    cheer: CheerUi,
    life: HomeMascot,
    reply: HelpReply,
    celebrateKey: Int,
    animate: Boolean,
    onTap: () -> Unit,
    onExpand: () -> Unit,
) {
    SectionCard {
        MascotCard(
            message = cheer.message,
            mood = cheer.mood,
            aiGenerated = cheer.aiGenerated,
            celebrateKey = celebrateKey,
            onTap = onTap,
            level = growth.level.level,
            animate = animate,
            size = 112.dp,
            habit = life.habit,
            pace = HomeLife.pace(life.scene),
            asks = reply.help != null,
        )
        HelpReplies(reply)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GrowthProgress(growth, animate, Modifier.weight(1f))
            IconButton(onClick = onExpand) {
                Icon(Icons.Rounded.ExpandMore, contentDescription = "学習の森のプレビューを開く")
            }
        }
    }
}

/** 体の半分の幅（ともしびの座標）。端に寄ったとき、腕が切れないようにする */
private const val BODY_HALF = 88f

/** 持ち上げられる高さ */
private val LIFT_ROOM = 64.dp

/** 今日のがんばりで、足もとから森が明るく照らされる */
private fun DrawScope.drawWarmth(radiance: Float) {
    if (radiance <= 0.01f) return
    val c = Offset(size.width / 2, size.height * 0.72f)
    val r = size.width * (0.42f + 0.3f * radiance)
    drawCircle(
        Brush.radialGradient(0f to Color(0xFFFFE9A8).copy(alpha = 0.6f * radiance), 0.6f to Color(0xFFFFC46B).copy(alpha = 0.22f * radiance), 1f to Color.Transparent, center = c, radius = r),
        radius = r, center = c,
    )
}

/** 夜、そばに灯すランタン */
private fun DrawScope.drawNightLight() {
    val s = 74.dp.toPx()
    val at = Offset(size.width / 2 + 118.dp.toPx().coerceAtMost(size.width * 0.36f), size.height * 0.965f)
    drawLanternGlow(at - Offset(0f, s * 0.66f), s * 1.25f, 1f)
    drawLantern(at, s, golden = false)
}
