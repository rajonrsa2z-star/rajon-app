package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val RajonDarkColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = ObsidianBg,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldPrimary,
    secondary = LongMid,
    onSecondary = ObsidianBg,
    secondaryContainer = SurfaceActive,
    onSecondaryContainer = TextPrimary,
    tertiary = ShortMid,
    onTertiary = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderHairline,
    outlineVariant = BorderSubtle,
    error = ShortMid,
    onError = TextPrimary
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = RajonDarkColorScheme,
        typography = Typography,
        content = content
    )
}
