package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class StudioSemanticColors(
    val inTune: Color,
    val inTuneDim: Color,
    val inTuneGlow: Color,
    val nearTune: Color,
    val nearTuneDim: Color,
    val offTune: Color,
    val offTuneDim: Color,
    val surfaceDeep: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val textMuted: Color,
    val infoAccent: Color,
    val infoAccentDim: Color,
)

private val DefaultStudioSemantics = StudioSemanticColors(
    inTune = StudioEmerald,
    inTuneDim = StudioEmeraldDim,
    inTuneGlow = StudioEmeraldGlow,
    nearTune = StudioAmber,
    nearTuneDim = StudioAmberDim,
    offTune = StudioCoral,
    offTuneDim = StudioCoralDim,
    surfaceDeep = StudioObsidian,
    surfaceCard = StudioAnthracite,
    surfaceElevated = StudioElevated,
    borderSubtle = StudioOutlineSubtle,
    borderStrong = StudioOutline,
    textMuted = StudioTextMuted,
    infoAccent = StudioIceBlue,
    infoAccentDim = StudioIceBlueDim,
)

val LocalStudioColors = staticCompositionLocalOf { DefaultStudioSemantics }

private val StudioDarkColorScheme = darkColorScheme(
    primary = StudioEmerald,
    onPrimary = StudioObsidian,
    primaryContainer = StudioEmeraldDim,
    onPrimaryContainer = StudioEmerald,
    secondary = StudioIceBlue,
    onSecondary = StudioObsidian,
    secondaryContainer = StudioIceBlueDim,
    onSecondaryContainer = StudioIceBlue,
    tertiary = StudioAmber,
    onTertiary = StudioObsidian,
    tertiaryContainer = StudioAmberDim,
    onTertiaryContainer = StudioAmber,
    error = StudioCoral,
    onError = StudioObsidian,
    errorContainer = StudioCoralDim,
    onErrorContainer = StudioCoral,
    background = StudioObsidian,
    onBackground = StudioTextPrimary,
    surface = StudioAnthracite,
    onSurface = StudioTextPrimary,
    surfaceVariant = StudioElevated,
    onSurfaceVariant = StudioTextSecondary,
    surfaceContainerLowest = StudioObsidian,
    surfaceContainerLow = StudioAnthracite,
    surfaceContainer = StudioElevated,
    surfaceContainerHigh = StudioElevatedHigh,
    surfaceContainerHighest = StudioOutline,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
)

val StudioShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

object AkortTheme {
    val studio: StudioSemanticColors
        @Composable get() = LocalStudioColors.current
}

@Composable
fun AkortStudyoTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalStudioColors provides DefaultStudioSemantics) {
        MaterialTheme(
            colorScheme = StudioDarkColorScheme,
            typography = Typography,
            shapes = StudioShapes,
            content = content,
        )
    }
}
