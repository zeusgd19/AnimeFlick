package com.zeusgd.AnimeFlick.ui.visuals

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val WebColorScheme = darkColorScheme(
    primary = AfColors.Foreground,
    onPrimary = AfColors.Background,
    primaryContainer = AfColors.Accent,
    onPrimaryContainer = AfColors.Foreground,
    secondary = AfColors.Muted,
    onSecondary = AfColors.Background,
    secondaryContainer = AfColors.Accent,
    onSecondaryContainer = AfColors.Foreground,
    tertiary = AfColors.Muted,
    background = AfColors.Background,
    onBackground = AfColors.Foreground,
    surface = AfColors.Background,
    onSurface = AfColors.Foreground,
    surfaceVariant = AfColors.Card,
    onSurfaceVariant = AfColors.Muted,
    surfaceContainerLowest = AfColors.Background,
    surfaceContainerLow = AfColors.Card,
    surfaceContainer = AfColors.Card,
    surfaceContainerHigh = AfColors.CardRaised,
    surfaceContainerHighest = AfColors.Accent,
    outline = AfColors.Border,
    outlineVariant = AfColors.Border,
    error = AfColors.Destructive,
    onError = AfColors.Foreground,
    scrim = AfColors.Scrim
)

/** Tema oscuro fijo, igual que la web. */
@Composable
fun AnimeFlickTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WebColorScheme,
        typography = Typography
    ) {
        // Fuera de un Surface el color por defecto sería negro: texto e iconos en claro, como la web
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides AfColors.Foreground,
            content = content
        )
    }
}
