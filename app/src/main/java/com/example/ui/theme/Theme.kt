package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val IronPulseDarkColorScheme = darkColorScheme(
    primary = PulseOrange,
    onPrimary = ObsidianBlack,
    primaryContainer = PulseOrangeMuted,
    onPrimaryContainer = PulseOrangeBright,
    secondary = PulseOrangeBright,
    onSecondary = ObsidianBlack,
    secondaryContainer = SlateElevated,
    onSecondaryContainer = PureWhite,
    tertiary = StatusCyan,
    onTertiary = ObsidianBlack,
    tertiaryContainer = StatusCyanBg,
    onTertiaryContainer = StatusCyan,
    background = ObsidianBlack,
    onBackground = PureWhite,
    surface = CarbonSurface,
    onSurface = PureWhite,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = AshText,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CarbonSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = SlateElevated,
    surfaceContainerHighest = SteelBorder,
    outline = SteelBorder,
    outlineVariant = SteelBorderSubtle,
    error = StatusCrimson,
    onError = PureWhite,
    errorContainer = StatusCrimsonBg,
    onErrorContainer = StatusCrimson
)

val IronPulseShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun IronPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IronPulseDarkColorScheme,
        typography = IronPulseTypography,
        shapes = IronPulseShapes,
        content = content
    )
}
