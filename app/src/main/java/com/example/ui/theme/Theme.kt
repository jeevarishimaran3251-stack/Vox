package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VoxShiftDarkColorScheme = darkColorScheme(
    primary = RoseCoral,
    onPrimary = StudioObsidian,
    primaryContainer = RoseCoralContainer,
    onPrimaryContainer = RoseCoral,
    secondary = ElectricCyan,
    onSecondary = StudioObsidian,
    secondaryContainer = ElectricCyanContainer,
    onSecondaryContainer = ElectricCyan,
    tertiary = ChampagneGold,
    onTertiary = StudioObsidian,
    tertiaryContainer = ChampagneGoldContainer,
    onTertiaryContainer = ChampagneGold,
    background = StudioObsidian,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceElevated,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioOutline,
    outline = StudioOutline,
    outlineVariant = StudioSurfaceHigh,
    error = ErrorCoral,
    onError = StudioObsidian,
    errorContainer = ErrorContainerDark,
    onErrorContainer = ErrorCoral,
)

private val VoxShiftShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun VoxShiftTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = VoxShiftDarkColorScheme,
        typography = Typography,
        shapes = VoxShiftShapes,
        content = content,
    )
}
