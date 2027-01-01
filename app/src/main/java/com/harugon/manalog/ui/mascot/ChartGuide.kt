package com.harugon.manalog.ui.mascot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.dp
import com.harugon.manalog.domain.logic.Idleness
import com.harugon.manalog.domain.logic.MascotMood
import com.harugon.manalog.ui.common.rememberReducedMotion

private val GUIDE = 88.dp

/** 指さすところから、体の中心までの間（いちばん大きい姿のとき）。指し棒の先が、ちょうどその上に来る */
private val ASIDE = 57.dp

/**
 * グラフのすぐ上に立って、注目するところを指さして話すともしび。グラフの真上に、すき間なく置く。
 * @param target 指さすところの横の位置（0=グラフの左端、1=右端）
 * @param last これが最後の話か（「次へ」の代わりに「ありがとう」で終わる）
 */
@Composable
internal fun ChartGuide(line: String, target: Float, last: Boolean, level: Int, animate: Boolean, onNext: () -> Unit, onClose: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = maxWidth
        val at = width * target
        // グラフの真ん中側に立つ。端の棒を指すときも、体が切れない
        val right = at > width / 2
        val aside = ASIDE * tomoshibiScale(level)
        val center = (if (right) at - aside else at + aside).coerceIn(GUIDE / 2, width - GUIDE / 2)
        // 跳んできて、着地してから話し始める。「次へ」のあとは、考えこまずに続きを話す
        val controller = rememberTomoshibiController(MascotMood.IDLE, level)
        val telling = rememberTelling(controller, line, still = rememberReducedMotion() || !animate, quick = true)
        Column {
            SpeechBubble(
                telling.text,
                aiGenerated = false,
                Modifier.fillMaxWidth().clearAndSetSemantics {
                    contentDescription = "ともしび：$line"
                    liveRegion = LiveRegionMode.Polite
                },
                below = true,
                tail = (center - TAIL / 2) / (width - TAIL) * 2 - 1,
                room = line,
                voice = telling.voice,
            )
            Box(Modifier.fillMaxWidth()) {
                Tomoshibi(
                    mood = MascotMood.IDLE,
                    celebrateKey = 0,
                    modifier = Modifier.offset(x = center - GUIDE / 2),
                    size = GUIDE,
                    level = level,
                    animate = animate,
                    seat = true,
                    guest = true,
                    pace = Idleness.Pace.NEVER,
                    controller = controller,
                    point = Offset(if (right) 1f else -1f, -0.9f),
                )
                MascotReplies(
                    yes = if (last) "ありがとう" else "次へ",
                    onYes = if (last) onClose else onNext,
                    modifier = Modifier.align(if (center > width / 2) Alignment.CenterStart else Alignment.CenterEnd),
                    no = "おわり".takeIf { !last },
                    onNo = onClose,
                )
            }
        }
    }
}

/** 吹き出しのしっぽの幅（[SpeechBubble]） */
private val TAIL = 24.dp
