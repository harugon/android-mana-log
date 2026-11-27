package com.harugon.manalog.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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
)

private val LightStatus = StatusColors(
    achieved = BrandGreen,
    onAchieved = Color.White,
    partial = Color(0xFFC4E8D2),
    onPartial = Color(0xFF0B3A24),
    missed = Color(0xFFDADFDB),
    onMissed = Color(0xFF3F4742),
    unmeasuredStripe = Color(0xFFB5BDB8),
    flame = BrandOrange,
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
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun ManaLogTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val status = if (darkTheme) DarkStatus else LightStatus
    androidx.compose.runtime.CompositionLocalProvider(LocalStatusColors provides status) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}
