package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// Classic/Retro-Inspired Light UI strictly uses high-contrast crisp studio chrome
private val StudioLightColorScheme = lightColorScheme(
    primary = StudioCobalt,
    onPrimary = StudioCanvasWhite,
    primaryContainer = StudioCobaltContainer,
    onPrimaryContainer = StudioCobalt,
    secondary = StudioTeal,
    onSecondary = StudioCanvasWhite,
    secondaryContainer = StudioChromeGray,
    onSecondaryContainer = StudioInkBlack,
    tertiary = StudioVermilion,
    onTertiary = StudioCanvasWhite,
    tertiaryContainer = StudioVermilionContainer,
    onTertiaryContainer = StudioVermilion,
    background = StudioPanelLight,
    onBackground = StudioInkBlack,
    surface = StudioCanvasWhite,
    onSurface = StudioInkBlack,
    surfaceVariant = StudioChromeGray,
    onSurfaceVariant = StudioInkMuted,
    surfaceContainerLowest = StudioCanvasWhite,
    surfaceContainerLow = StudioPanelLight,
    surfaceContainer = StudioChromeGray,
    surfaceContainerHigh = StudioBezelGray,
    outline = StudioHairlineBorder,
    outlineVariant = StudioBezelGray,
    error = StudioVermilion,
    onError = StudioCanvasWhite
)

// Crisp, functional vintage software corners (2-4dp precision radii)
val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(10.dp)
)

@Composable
fun AnimaStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioLightColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
