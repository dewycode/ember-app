package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

val LocalReducedMotion = staticCompositionLocalOf { false }

private val EmberColorScheme = darkColorScheme(
    primary = EmberColors.Primary,
    onPrimary = EmberColors.OnPrimaryDark,
    primaryContainer = EmberColors.PrimaryContainer,
    onPrimaryContainer = EmberColors.PrimaryBright,
    secondary = EmberColors.SecondaryBlue,
    onSecondary = EmberColors.PrimaryText,
    secondaryContainer = EmberColors.ElevatedCard,
    onSecondaryContainer = EmberColors.PrimaryText,
    tertiary = EmberColors.SuccessTeal,
    onTertiary = EmberColors.OnPrimaryDark,
    tertiaryContainer = EmberColors.TealContainer,
    onTertiaryContainer = EmberColors.SuccessTeal,
    background = EmberColors.Background,
    onBackground = EmberColors.PrimaryText,
    surface = EmberColors.Card,
    onSurface = EmberColors.PrimaryText,
    surfaceVariant = EmberColors.ElevatedCard,
    onSurfaceVariant = EmberColors.SecondaryText,
    surfaceContainerLowest = EmberColors.Background,
    surfaceContainerLow = EmberColors.SecondaryBackground,
    surfaceContainer = EmberColors.Card,
    surfaceContainerHigh = EmberColors.ElevatedCard,
    surfaceContainerHighest = EmberColors.RaisedSurface,
    outline = EmberColors.Border,
    outlineVariant = EmberColors.Border,
    error = EmberColors.DangerCoral,
    onError = EmberColors.OnPrimaryDark,
    errorContainer = EmberColors.CoralContainer,
    onErrorContainer = EmberColors.DangerCoral
)

@Composable
fun EmberTheme(
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
        MaterialTheme(
            colorScheme = EmberColorScheme,
            typography = EmberTypography,
            shapes = EmberShapes,
            content = content
        )
    }
}
