package com.harugon.manalog.ui.common

import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.harugon.manalog.haptics.HapticPlayer
import com.harugon.manalog.haptics.HapticScore
import kotlinx.coroutines.delay

/** システム設定で「アニメーションを削除」にしている場合は動かさない */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/**
 * 進捗バー・リングが伸びるときの動き。
 * Material 3 Expressive のモーション（ゆっくりめの空間スプリング）を使い、少しだけ弾んで止まる。
 */
@Composable
fun progressAnimationSpec(): AnimationSpec<Float> = MaterialTheme.motionScheme.slowSpatialSpec()

/**
 * 進捗（0〜1）をなめらかに動かす。アニメーションを削除している場合はすぐに反映する。
 * スプリングで弾む途中は 0〜1 をわずかに超えることがあるので、表示に使う側で必要なら丸める。
 */
@Composable
fun animateProgress(target: Float, animationSpec: AnimationSpec<Float> = progressAnimationSpec(), label: String = "progress"): State<Float> {
    val reduced = rememberReducedMotion()
    return animateFloatAsState(target.coerceIn(0f, 1f), if (reduced) snap() else animationSpec, label = label)
}

/**
 * 数字をカウントアップして表示する。画面を初めて表示したときは0から数え上げ、
 * 値が変わったときは前の値から動かす（タブを行き来したときは数え直さない）。
 */
@Composable
fun AnimatedCount(
    value: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
) {
    val reduced = rememberReducedMotion()
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val shown by animateIntAsState(
        targetValue = if (started || reduced) value else 0,
        animationSpec = if (reduced) snap() else tween(700, easing = FastOutSlowInEasing),
        label = "count",
    )
    Text("$shown", modifier = modifier, style = style, fontWeight = fontWeight, color = color)
}

/**
 * 操作の手ごたえ（触覚フィードバック）。端末の設定で触覚をオフにしている場合は振動しない。
 * 意味のある操作（開始・記録・達成など）にだけ使い、鳴らしすぎない。
 */
@Stable
class Haptics(private val feedback: HapticFeedback, private val player: HapticPlayer) {
    /** 軽いタップ（キャラクターに触れる・選ぶ） */
    fun tap() = feedback.performHapticFeedback(HapticFeedbackType.ContextClick)

    /** 決定（開始・記録） */
    fun confirm() = feedback.performHapticFeedback(HapticFeedbackType.Confirm)

    /** 取り消し（破棄） */
    fun reject() = feedback.performHapticFeedback(HapticFeedbackType.Reject)

    /** 一時停止・再開 */
    fun toggle(on: Boolean) = feedback.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    /**
     * お祝い（目標達成・連続タップのご褒美）。ともしびが跳んで着地する動きに合わせるので、[celebrateKey の変更][com.harugon.manalog.ui.mascot.Tomoshibi]と同時に呼ぶ。
     * @param still 動きを止めているときは、短く鳴らす
     */
    fun celebrate(still: Boolean = false) = player.play(if (still) HapticScore.SHORT else HapticScore.JUMP)

    /** 演出に合わせた触覚を鳴らす */
    fun play(score: HapticScore) = player.play(score)
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    val context = LocalContext.current
    return remember(feedback, context) { Haptics(feedback, HapticPlayer(context)) }
}

/** 現在時刻を一定間隔で更新する（active の間だけ。止まったときに1回だけ最新にする） */
@Composable
fun rememberNow(intervalMillis: Long, active: Boolean = true): State<Long> =
    produceState(System.currentTimeMillis(), active, intervalMillis) {
        value = System.currentTimeMillis()
        while (active) {
            delay(intervalMillis)
            value = System.currentTimeMillis()
        }
    }
