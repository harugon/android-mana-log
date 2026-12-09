package com.harugon.manalog.ui.common

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 太いリングで波が目立ちすぎないよう、標準の振幅に掛ける割合 */
private const val RING_AMPLITUDE = 0.65f

/**
 * 円形の進捗（今日の学習・勉強タイマー）。Material 3 Expressive の波形プログレスで、
 * 進んでいる途中は線がゆらゆらと波打ち、ほぼ空・ほぼ満タンのときは静かな円に戻る。
 * 進捗が変わると、リングがバネのように伸び縮みする。中央には [content] を重ねる。
 *
 * 読み上げは呼び出し側でまとめて設定するため、リング自体の進捗の読み上げは消している。
 */
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 12.dp,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    animationSpec: AnimationSpec<Float> = progressAnimationSpec(),
    /** false にすると波打たない、ふつうの円の進捗にする */
    wavy: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val animated by animateProgress(progress, animationSpec, label = "ring")
    val reduced = rememberReducedMotion()
    val density = LocalDensity.current
    val stroke = remember(strokeWidth, density) { with(density) { Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round) } }
    // 線が太いぶん、波長を長く・振幅を小さくして、うねりすぎない穏やかな揺らぎにする
    val wavelength = (strokeWidth * 3.2f).coerceAtLeast(WavyProgressIndicatorDefaults.CircularWavelength)
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularWavyProgressIndicator(
            progress = { animated.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
            color = color,
            trackColor = trackColor,
            stroke = stroke,
            trackStroke = stroke,
            gapSize = strokeWidth / 2,
            amplitude = if (wavy) { p -> WavyProgressIndicatorDefaults.indicatorAmplitude(p) * RING_AMPLITUDE } else { _ -> 0f },
            wavelength = wavelength,
            // 「アニメーションを削除」設定のときは波を止める
            waveSpeed = if (reduced) 0.dp else wavelength,
        )
        content()
    }
}

/**
 * 横向きの進捗バー（ともしびの経験値・はじめの一歩）。Material 3 Expressive の波形プログレスで、
 * 進んでいる途中はゆらゆらと波打つ。[animate] が false、または「アニメーションを削除」設定のときは波を止める。
 * 分析のグラフのように値を読み比べるバーには使わない（波で長さが読みにくくなるため）。
 */
@Composable
fun WavyProgressBar(
    progress: () -> Float,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    thickness: Dp = 6.dp,
    animate: Boolean = true,
) {
    val reduced = rememberReducedMotion()
    val density = LocalDensity.current
    val stroke = remember(thickness, density) { with(density) { Stroke(width = thickness.toPx(), cap = StrokeCap.Round) } }
    val wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength
    LinearWavyProgressIndicator(
        progress = { progress().coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth(),
        color = color,
        trackColor = trackColor,
        stroke = stroke,
        trackStroke = stroke,
        stopSize = 0.dp,
        wavelength = wavelength,
        waveSpeed = if (reduced || !animate) 0.dp else wavelength,
    )
}
