package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MonochromeDarkScheme = darkColorScheme(
    primary = MonoWhite,
    onPrimary = MonoBlack,
    primaryContainer = MonoSlate,
    onPrimaryContainer = MonoWhite,
    secondary = MonoSilver,
    onSecondary = MonoInk,
    secondaryContainer = MonoGraphite,
    onSecondaryContainer = MonoOffWhite,
    tertiary = MonoAsh,
    onTertiary = MonoInk,
    tertiaryContainer = MonoSlate,
    onTertiaryContainer = MonoOffWhite,
    background = MonoBlack,
    onBackground = MonoOffWhite,
    surface = MonoCharcoal,
    onSurface = MonoOffWhite,
    surfaceVariant = MonoGraphite,
    onSurfaceVariant = MonoAsh,
    surfaceContainerLowest = MonoBlack,
    surfaceContainerLow = MonoObsidian,
    surfaceContainer = MonoCharcoal,
    surfaceContainerHigh = MonoGraphite,
    surfaceContainerHighest = MonoSlate,
    outline = MonoOutlineDark,
    outlineVariant = MonoOutlineDarkSoft,
    error = StatusAlertDark,
    onError = StatusAlertOnDark,
    errorContainer = StatusAlertContainerDark,
    onErrorContainer = StatusAlertOnContainerDark,
)

private val MonochromeLightScheme = lightColorScheme(
    primary = MonoInk,
    onPrimary = MonoWhite,
    primaryContainer = MonoMist,
    onPrimaryContainer = MonoInk,
    secondary = MonoInkSoft,
    onSecondary = MonoWhite,
    secondaryContainer = MonoCloud,
    onSecondaryContainer = MonoInk,
    tertiary = MonoMutedInk,
    onTertiary = MonoWhite,
    tertiaryContainer = MonoFog,
    onTertiaryContainer = MonoInk,
    background = MonoPaper,
    onBackground = MonoInk,
    surface = MonoCloud,
    onSurface = MonoInk,
    surfaceVariant = MonoMist,
    onSurfaceVariant = MonoMutedInk,
    surfaceContainerLowest = MonoPaper,
    surfaceContainerLow = MonoSnow,
    surfaceContainer = MonoCloud,
    surfaceContainerHigh = MonoMist,
    surfaceContainerHighest = MonoFog,
    outline = MonoOutlineLight,
    outlineVariant = MonoOutlineLightSoft,
    error = StatusAlertLight,
    onError = MonoWhite,
    errorContainer = StatusAlertContainerLight,
    onErrorContainer = StatusAlertOnContainerLight,
)

val FistigimShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Immutable
data class FistigimExtendedColors(
    val online: Color,
    val callEnd: Color,
    val glowSakura: Color,
    val glowAmber: Color,
    val glassBorder: Color,
    val glassFill: Color,
    val cinemaScrim: Color,
    val onCinemaScrim: Color,
    val isDark: Boolean,
)

private val DarkExtended = FistigimExtendedColors(
    online = StatusOnlineDark,
    callEnd = StatusAlertDark,
    glowSakura = MonoWhite,
    glowAmber = MonoAsh,
    glassBorder = MonoOutlineDark,
    glassFill = MonoGraphite,
    cinemaScrim = MonoBlack,
    onCinemaScrim = MonoWhite,
    isDark = true,
)

private val LightExtended = FistigimExtendedColors(
    online = StatusOnlineLight,
    callEnd = StatusAlertLight,
    glowSakura = MonoOutlineLightSoft,
    glowAmber = MonoMist,
    glassBorder = MonoOutlineLightSoft,
    glassFill = MonoCloud,
    cinemaScrim = MonoBlack,
    onCinemaScrim = MonoWhite,
    isDark = false,
)

val LocalFistigimColors = staticCompositionLocalOf { DarkExtended }

fun moodAccentColor(moodKey: String): Color = when (moodKey) {
    "asik" -> MoodLove
    "ozledim" -> MoodMiss
    "mutlu" -> MoodHappy
    "huzurlu" -> MoodCalm
    "heyecanli" -> MoodExcited
    "sarilmak" -> MoodHug
    "film_modu" -> MoodMovie
    "yorgun" -> MoodTired
    "uzgun" -> MoodSad
    "kizgin" -> MoodAngry
    else -> MonoAsh
}

fun reactionAccentColor(reactionKey: String): Color = when (reactionKey) {
    "heart" -> MoodLove
    "hug" -> MoodHug
    "kiss" -> MoodLove
    "miss" -> MoodMiss
    "laugh" -> MoodHappy
    "movie" -> MoodMovie
    else -> MonoAsh
}

@Composable
fun FistigimTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MonochromeDarkScheme else MonochromeLightScheme
    val extended = if (darkTheme) DarkExtended else LightExtended
    CompositionLocalProvider(LocalFistigimColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FistigimShapes,
            content = content,
        )
    }
}
