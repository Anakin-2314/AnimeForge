package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val AnimeForgeDarkColorScheme = darkColorScheme(
    primary = SakuraPink,
    onPrimary = InkLight,
    primaryContainer = IndigoHighest,
    onPrimaryContainer = SakuraSoft,
    secondary = TempleGold,
    onSecondary = TempleGoldDark,
    secondaryContainer = IndigoElevated,
    onSecondaryContainer = TempleGold,
    tertiary = SkyCyan,
    onTertiary = IndigoAbyss,
    background = IndigoAbyss,
    onBackground = InkLight,
    surface = IndigoPanel,
    onSurface = InkLight,
    surfaceVariant = IndigoElevated,
    onSurfaceVariant = InkDim,
    outline = IndigoOutline,
    outlineVariant = IndigoHighest,
    error = StudioRec,
    onError = InkLight
)

val AnimeForgeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AnimeForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AnimeForgeDarkColorScheme,
        typography = AnimeForgeTypography,
        shapes = AnimeForgeShapes,
        content = content
    )
}
