package com.harugon.manalog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

val BrandGreen = Color(0xFF27865D)
val BrandOrange = Color(0xFFF6A23D)

private val LightColors = lightColorScheme(
    primary = BrandGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB4F0CE),
    onPrimaryContainer = Color(0xFF002113),
    secondary = Color(0xFF4D6356),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFE9D7),
    onSecondaryContainer = Color(0xFF0A1F15),
    tertiary = Color(0xFF8A5100),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCBD),
    onTertiaryContainer = Color(0xFF2C1600),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF6FBF7),
    onBackground = Color(0xFF171D19),
    surface = Color(0xFFF6FBF7),
    onSurface = Color(0xFF171D19),
    surfaceVariant = Color(0xFFDBE5DD),
    onSurfaceVariant = Color(0xFF404943),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F1),
    surfaceContainer = Color(0xFFEAEFEB),
    surfaceContainerHigh = Color(0xFFE4EAE5),
    surfaceContainerHighest = Color(0xFFDFE4E0),
    outline = Color(0xFF707973),
    outlineVariant = Color(0xFFBFC9C1),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF98D5B3),
    onPrimary = Color(0xFF003823),
    primaryContainer = Color(0xFF005235),
    onPrimaryContainer = Color(0xFFB4F0CE),
    secondary = Color(0xFFB3CCBB),
    onSecondary = Color(0xFF1F352A),
    secondaryContainer = Color(0xFF354B3F),
    onSecondaryContainer = Color(0xFFCFE9D7),
    tertiary = Color(0xFFFFB86E),
    onTertiary = Color(0xFF4A2800),
    tertiaryContainer = Color(0xFF693C00),
    onTertiaryContainer = Color(0xFFFFDCBD),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1511),
    onBackground = Color(0xFFDEE4DF),
    surface = Color(0xFF0F1511),
    onSurface = Color(0xFFDEE4DF),
    surfaceVariant = Color(0xFF404943),
    onSurfaceVariant = Color(0xFFBFC9C1),
    surfaceContainerLowest = Color(0xFF0A0F0C),
    surfaceContainerLow = Color(0xFF171D19),
    surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF252B27),
    surfaceContainerHighest = Color(0xFF303632),
    outline = Color(0xFF89938C),
    outlineVariant = Color(0xFF404943),
)

/** カレンダー等で使う学習状況の色（色だけに依存せず、記号・読み上げラベルも併用する） */
@Immutable
data class StatusColors(
    val achieved: Color,
    val onAchieved: Color,
    val partial: Color,
    val onPartial: Color,
    val missed: Color,
    val onMissed: Color,
    val unmeasuredStripe: Color,
    val flame: Color,
    /** 目標を大きく超えた日（学習の足あとの最も濃いマス） */
    val achievedStrong: Color,
) {
    /**
     * 学習の足あとの濃さ（0〜4）に対応する色。
     * 0 は「学習なし」、1〜2 は未達、3〜4 は達成（4 は目標の2倍以上）。
     */
    fun heat(level: Int, empty: Color): Color = when (level) {
        0 -> empty
        1 -> partial.copy(alpha = 0.55f)
        2 -> partial
        3 -> achieved
        else -> achievedStrong
    }
}

private val LightStatus = StatusColors(
    achieved = BrandGreen,
    onAchieved = Color.White,
    partial = Color(0xFFC4E8D2),
    onPartial = Color(0xFF0B3A24),
    missed = Color(0xFFDADFDB),
    onMissed = Color(0xFF3F4742),
    unmeasuredStripe = Color(0xFFB5BDB8),
    flame = BrandOrange,
    achievedStrong = Color(0xFF0F5C3A),
)

private val DarkStatus = StatusColors(
    achieved = Color(0xFF3FA375),
    onAchieved = Color(0xFF001F11),
    partial = Color(0xFF2C5641),
    onPartial = Color(0xFFCFF1DC),
    missed = Color(0xFF353B37),
    onMissed = Color(0xFFC6CEC8),
    unmeasuredStripe = Color(0xFF59625C),
    flame = BrandOrange,
    achievedStrong = Color(0xFF7FDBAA),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/**
 * 文字の強弱。数字（学習時間・連続日数）や見出しは太めにして、ひと目で読み取れるようにする。
 * 本文は標準のまま（日本語の読みやすさを優先）。
 *
 * Material 3 Expressive の「強調（Emphasized）」スタイルは、通常よりさらに一段太くして、
 * 主役の数字（今日の学習時間・タイマーの時計など）に使う。
 */
private val ManaTypography: Typography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.Bold),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Bold),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
        displayLargeEmphasized = displayLargeEmphasized.copy(fontWeight = FontWeight.ExtraBold),
        displayMediumEmphasized = displayMediumEmphasized.copy(fontWeight = FontWeight.ExtraBold),
        displaySmallEmphasized = displaySmallEmphasized.copy(fontWeight = FontWeight.ExtraBold),
        headlineLargeEmphasized = headlineLargeEmphasized.copy(fontWeight = FontWeight.ExtraBold),
        headlineMediumEmphasized = headlineMediumEmphasized.copy(fontWeight = FontWeight.ExtraBold),
        headlineSmallEmphasized = headlineSmallEmphasized.copy(fontWeight = FontWeight.Bold),
        titleLargeEmphasized = titleLargeEmphasized.copy(fontWeight = FontWeight.Bold),
        titleMediumEmphasized = titleMediumEmphasized.copy(fontWeight = FontWeight.Bold),
        labelLargeEmphasized = labelLargeEmphasized.copy(fontWeight = FontWeight.Bold),
    )
}

/**
 * 角丸は Material 3 Expressive の段階（大きめ〜特大）まで使い、やわらかく弾むような印象にする。
 * 主役のカードは [Shapes.extraLargeIncreased]、全面のシートなどは [Shapes.extraExtraLarge]。
 */
private val ManaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
    largeIncreased = RoundedCornerShape(28.dp),
    extraLargeIncreased = RoundedCornerShape(36.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** ブランドのグラデーション（ホームの「今日の学習」など、主役のカードの背景） */
@Composable
fun heroBrush(): Brush {
    val scheme = MaterialTheme.colorScheme
    return Brush.linearGradient(
        listOf(scheme.primaryContainer.copy(alpha = 0.85f), scheme.surfaceContainerLow, scheme.tertiaryContainer.copy(alpha = 0.55f)),
    )
}

@Composable
fun ManaLogTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val status = if (darkTheme) DarkStatus else LightStatus
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides status) {
        // Material 3 Expressive：バネのように弾む動き（MotionScheme.expressive）と、表情のある形を使う
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            motionScheme = MotionScheme.expressive(),
            typography = ManaTypography,
            shapes = ManaShapes,
            content = content,
        )
    }
}
