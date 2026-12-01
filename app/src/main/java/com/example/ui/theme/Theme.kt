package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorMixElevated = androidx.compose.ui.graphics.Color(0xFF262B33)

private val PrecisionHardwareColorScheme = darkColorScheme(
    primary = PrecisionAmber,
    onPrimary = OnPrecisionAmber,
    primaryContainer = PrecisionAmberContainer,
    onPrimaryContainer = OnPrecisionAmberContainer,
    secondary = SignalEmerald,
    onSecondary = OnSignalEmerald,
    secondaryContainer = SignalEmeraldContainer,
    onSecondaryContainer = SignalEmerald,
    tertiary = ScopeCyan,
    onTertiary = OnScopeCyan,
    tertiaryContainer = ScopeCyanContainer,
    onTertiaryContainer = ScopeCyan,
    background = GraphiteVoid,
    onBackground = TextPrimary,
    surface = GraphiteSurface,
    onSurface = TextPrimary,
    surfaceVariant = GraphiteElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = GraphiteVoid,
    surfaceContainerLow = GraphiteWell,
    surfaceContainer = GraphiteSurface,
    surfaceContainerHigh = GraphiteElevated,
    surfaceContainerHighest = ColorMixElevated,
    outline = GraphiteBorderBright,
    outlineVariant = GraphiteBorder,
    error = HardwareCrimson,
    onError = OnHardwareCrimson,
    errorContainer = HardwareCrimsonContainer,
    onErrorContainer = HardwareCrimson
)

val HardwareShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun PcKeymapperTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PrecisionHardwareColorScheme,
        typography = KeymapperTypography,
        shapes = HardwareShapes,
        content = content
    )
}
