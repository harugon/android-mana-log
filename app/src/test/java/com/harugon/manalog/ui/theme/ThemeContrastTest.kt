package com.harugon.manalog.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** 配色を変えても文字の読みやすさが保たれることの確認（WCAG 2.1 AA：文字と背景のコントラスト比 4.5:1 以上） */
class ThemeContrastTest {

    @Test
    fun lightColorsAreReadable() = check(LightColors, LightStatus, LightAccents)

    @Test
    fun darkColorsAreReadable() = check(DarkColors, DarkStatus, DarkAccents)

    private fun check(c: ColorScheme, s: StatusColors, a: AccentColors) {
        // 文字を直接載せる面（背景・カード・ダイアログ・統計タイル）
        val surfaces = mapOf(
            "background" to c.background,
            "surfaceContainerLow" to c.surfaceContainerLow,
            "surfaceContainer" to c.surfaceContainer,
            "surfaceContainerHigh" to c.surfaceContainerHigh,
        )
        val texts = mapOf(
            "onSurface" to c.onSurface,
            "onSurfaceVariant" to c.onSurfaceVariant,
            "primary" to c.primary,
            "tertiary" to c.tertiary,
            "error" to c.error,
            "flameText" to a.flameText,
        )
        val pairs = buildList {
            surfaces.forEach { (sn, sc) -> texts.forEach { (tn, tc) -> add(Triple("$tn / $sn", tc, sc)) } }
            add(Triple("onPrimary / primary", c.onPrimary, c.primary))
            add(Triple("onPrimaryContainer / primaryContainer", c.onPrimaryContainer, c.primaryContainer))
            add(Triple("onSecondaryContainer / secondaryContainer", c.onSecondaryContainer, c.secondaryContainer))
            add(Triple("onTertiaryContainer / tertiaryContainer", c.onTertiaryContainer, c.tertiaryContainer))
            add(Triple("onErrorContainer / errorContainer", c.onErrorContainer, c.errorContainer))
            add(Triple("inverseOnSurface / inverseSurface", c.inverseOnSurface, c.inverseSurface))
            add(Triple("onAchieved / achieved", s.onAchieved, s.achieved))
            add(Triple("onPartial / partial", s.onPartial, s.partial))
            add(Triple("onMissed / missed", s.onMissed, s.missed))
            add(Triple("onBubble / bubble", a.onBubble, a.bubble))
            a.hero.forEachIndexed { i, h ->
                add(Triple("onSurface / hero[$i]", c.onSurface, h))
                add(Triple("onSurfaceVariant / hero[$i]", c.onSurfaceVariant, h))
            }
        }
        val failed = pairs.mapNotNull { (name, fg, bg) -> contrast(fg, bg).takeIf { it < MIN_TEXT }?.let { "$name = %.2f".format(it) } }
        assertTrue("コントラスト不足: $failed", failed.isEmpty())
    }

    private fun contrast(a: Color, b: Color): Float {
        val hi = maxOf(a.luminance(), b.luminance())
        val lo = minOf(a.luminance(), b.luminance())
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private companion object {
        const val MIN_TEXT = 4.5f
    }
}
