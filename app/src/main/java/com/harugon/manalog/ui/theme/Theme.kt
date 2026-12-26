package com.harugon.manalog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harugon.manalog.R

/** 主役の緑（わかば）。白い文字を載せるボタンや、強調の文字に使う */
val BrandGreen = Color(0xFF317851)

/** ともしびの炎の色。絵・リング・バーに使う（文字には [AccentColors.flameText]） */
val BrandOrange = Color(0xFFF6A23D)

/**
 * 配色の考え方：ともしびの灯りに照らされた、あたたかい部屋。
 * - わかば（primary）…… 学習・達成・主役の操作
 * - あんず（secondary）…… ともしび・えらんだもの・補助の操作
 * - そら（tertiary）…… ひと休み（タイマーの休憩・休息日）
 * - 面は灰色を使わず、ミルク色の背景に白いカードを重ねる。文字は黒ではなく、こげ茶。
 *
 * 文字と背景の組み合わせは、コントラスト比 4.5:1 以上を保つ（ThemeContrastTest で確認している）。
 */
internal val LightColors = lightColorScheme(
    primary = BrandGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4F0D3),
    onPrimaryContainer = Color(0xFF1C3F2A),
    inversePrimary = Color(0xFF9FD9AE),
    secondary = Color(0xFF8F5A26),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5C8),
    onSecondaryContainer = Color(0xFF53340F),
    tertiary = Color(0xFF35718F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD6ECF7),
    onTertiaryContainer = Color(0xFF143C50),
    error = Color(0xFFB23F38),
    onError = Color.White,
    errorContainer = Color(0xFFFFDCD6),
    onErrorContainer = Color(0xFF5E1A15),
    background = Color(0xFFFDF5EB),
    onBackground = Color(0xFF3B322A),
    surface = Color(0xFFFDF5EB),
    onSurface = Color(0xFF3B322A),
    surfaceVariant = Color(0xFFF2E6D7),
    onSurfaceVariant = Color(0xFF6A5D51),
    surfaceTint = BrandGreen,
    surfaceBright = Color(0xFFFFFDFA),
    surfaceDim = Color(0xFFEADDCD),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    // カードの面。背景より明るくして、ふわっと浮いて見えるようにする
    surfaceContainerLow = Color(0xFFFFFDFA),
    surfaceContainer = Color(0xFFFFFAF4),
    surfaceContainerHigh = Color(0xFFF9EFE2),
    surfaceContainerHighest = Color(0xFFF2E6D7),
    inverseSurface = Color(0xFF453B32),
    inverseOnSurface = Color(0xFFFBF0E4),
    outline = Color(0xFF8D7E70),
    outlineVariant = Color(0xFFE5D8C8),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF9FD9AE),
    onPrimary = Color(0xFF143A23),
    primaryContainer = Color(0xFF2F5A40),
    onPrimaryContainer = Color(0xFFD2F2D6),
    inversePrimary = BrandGreen,
    secondary = Color(0xFFF3C18F),
    onSecondary = Color(0xFF4A2B0B),
    secondaryContainer = Color(0xFF5B4128),
    onSecondaryContainer = Color(0xFFFFE4C7),
    tertiary = Color(0xFFA6D3EA),
    onTertiary = Color(0xFF0E3547),
    tertiaryContainer = Color(0xFF2D4E5F),
    onTertiaryContainer = Color(0xFFD6EDF9),
    error = Color(0xFFFFB4A8),
    onError = Color(0xFF5F1A13),
    errorContainer = Color(0xFF7C2D25),
    onErrorContainer = Color(0xFFFFDCD5),
    background = Color(0xFF1F1A16),
    onBackground = Color(0xFFF4EADF),
    surface = Color(0xFF1F1A16),
    onSurface = Color(0xFFF4EADF),
    surfaceVariant = Color(0xFF443A32),
    onSurfaceVariant = Color(0xFFD5C6B7),
    surfaceTint = Color(0xFF9FD9AE),
    surfaceBright = Color(0xFF453B33),
    surfaceDim = Color(0xFF1F1A16),
    surfaceContainerLowest = Color(0xFF181410),
    surfaceContainerLow = Color(0xFF2A241F),
    surfaceContainer = Color(0xFF2A241F),
    surfaceContainerHigh = Color(0xFF372F28),
    surfaceContainerHighest = Color(0xFF443A32),
    inverseSurface = Color(0xFFF4EADF),
    inverseOnSurface = Color(0xFF3B322A),
    outline = Color(0xFFA08F80),
    outlineVariant = Color(0xFF51463C),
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

// 達成は、濃い緑のベタ塗りではなく明るい若葉色。文字は白だと読みにくいので、濃い緑を載せる
internal val LightStatus = StatusColors(
    achieved = Color(0xFF7CC795),
    onAchieved = Color(0xFF123B24),
    partial = Color(0xFFD2EDD2),
    onPartial = Color(0xFF2C5A3D),
    missed = Color(0xFFEFE5D9),
    onMissed = Color(0xFF63574B),
    unmeasuredStripe = Color(0xFFD9CCBC),
    flame = BrandOrange,
    achievedStrong = Color(0xFF3F9265),
)

internal val DarkStatus = StatusColors(
    achieved = Color(0xFF6DB88A),
    onAchieved = Color(0xFF0B2716),
    partial = Color(0xFF33503E),
    onPartial = Color(0xFFD3EFDA),
    missed = Color(0xFF3E352D),
    onMissed = Color(0xFFD0C2B4),
    unmeasuredStripe = Color(0xFF665A4E),
    flame = BrandOrange,
    achievedStrong = Color(0xFFA3E3B9),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

/** Material の配色にない、ともしびまわりの色 */
@Immutable
data class AccentColors(
    /** 「Lv.4」など、炎の色で見せたい文字（[BrandOrange] のままでは明るすぎて読みにくい） */
    val flameText: Color,
    /** ともしびの吹き出し */
    val bubble: Color,
    val onBubble: Color,
    /** 主役のカードのグラデーション（左上 → 右下） */
    val hero: List<Color>,
    /** 「できた！」画面の、灯りに照らされた空 */
    val glowSky: Color,
)

internal val LightAccents = AccentColors(
    flameText = Color(0xFFA65810),
    bubble = Color(0xFFFFEFD8),
    onBubble = Color(0xFF4A3520),
    hero = listOf(Color(0xFFD9F2D6), Color(0xFFFFF4D6), Color(0xFFFFE3C6)),
    glowSky = Color(0xFFFFDF94),
)

internal val DarkAccents = AccentColors(
    flameText = Color(0xFFFFBE73),
    bubble = Color(0xFF43352A),
    onBubble = Color(0xFFFBEBD9),
    hero = listOf(Color(0xFF2E4F3A), Color(0xFF3A3526), Color(0xFF503A26)),
    glowSky = Color(0xFF46331F),
)

val LocalAccentColors = staticCompositionLocalOf { LightAccents }

/**
 * 丸ゴシック（M PLUS Rounded 1c）。線の端まで丸く、数字はすべて同じ幅なのでタイマーの時計もゆれない。
 * アプリの大きさを抑えるため、文字は JIS 第1・第2水準に絞り、太さは2種類だけ入れている
 * （入っていない文字は端末の書体で表示される）。
 * ライセンスは SIL OFL 1.1（assets/licenses/MPLUSRounded1c-OFL.txt）。
 */
private val RoundedFont = FontFamily(
    Font(R.font.mplus_rounded_medium, FontWeight.Medium),
    Font(R.font.mplus_rounded_bold, FontWeight.Bold),
)

/**
 * 文字の強弱。数字（学習時間・連続日数）や見出しは太く、本文はふつうの太さにして、ひと目で読み取れるようにする。
 * 書体の太さは2種類なので、さらに強めたいとき（今日の学習時間・タイマーの時計など）は大きさで差をつける。
 */
private val ManaTypography: Typography = Typography(fontFamily = RoundedFont).run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.Bold),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Bold),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Bold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Bold),
        displayLargeEmphasized = displayLargeEmphasized.copy(fontWeight = FontWeight.Bold),
        displayMediumEmphasized = displayMediumEmphasized.copy(fontWeight = FontWeight.Bold),
        displaySmallEmphasized = displaySmallEmphasized.copy(fontWeight = FontWeight.Bold),
        headlineLargeEmphasized = headlineLargeEmphasized.copy(fontWeight = FontWeight.Bold),
        headlineMediumEmphasized = headlineMediumEmphasized.copy(fontWeight = FontWeight.Bold),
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
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
    largeIncreased = RoundedCornerShape(32.dp),
    extraLargeIncreased = RoundedCornerShape(40.dp),
    extraExtraLarge = RoundedCornerShape(48.dp),
)

/** 主役のカード（ホームの「今日の学習」）の背景。わかばから、ともしびの灯りの色へ */
@Composable
fun heroBrush(): Brush = Brush.linearGradient(LocalAccentColors.current.hero)

@Composable
fun ManaLogTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalStatusColors provides if (darkTheme) DarkStatus else LightStatus,
        LocalAccentColors provides if (darkTheme) DarkAccents else LightAccents,
    ) {
        // Material 3 Expressive：バネのように弾む動き（MotionScheme.expressive）と、表情のある形を使う
        MaterialExpressiveTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            motionScheme = MotionScheme.expressive(),
            typography = ManaTypography,
            shapes = ManaShapes,
        ) {
            // Surface や Scaffold の外（初期設定など）に置いた文字も、真っ黒ではなくテーマの文字色にする
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
        }
    }
}
