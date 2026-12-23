package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalHarborSteelColors = staticCompositionLocalOf { DarkHarborSteelColors }
val LocalHarborSteelIsDark = staticCompositionLocalOf { true }

object HarborSteelTheme {
    val colors: HarborSteelColors
        @Composable
        @ReadOnlyComposable
        get() = LocalHarborSteelColors.current

    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalHarborSteelIsDark.current
}

/**
 * Convenience semantic bridge for legacy call sites inside @Composable scopes.
 * Always resolves dynamically to the active Light or Dark Refined Harbor Steel palette.
 */
object EmberColors {
    val Background @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.bg
    val SecondaryBackground @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.surface2
    val Card @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.surface
    val ElevatedCard @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.surface2
    val RaisedSurface @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.surfaceReflect
    val Border @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.separator
    val ControlBorder @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.borderCtrl

    val Primary @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accent
    val PrimaryBright @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentText
    val SecondaryBlue @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentGraphic

    val SuccessTeal @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentGraphic
    val MilestoneAmber @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.warn
    val DangerCoral @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.danger

    val PrimaryText @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.label
    val SecondaryText @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.label2
    val MutedText @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.label3

    val PrimaryContainer @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentSoft
    val TealContainer @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentSoft
    val AmberContainer @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.warnSoft
    val CoralContainer @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.dangerSoft
    val OnPrimaryDark @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.accentOn

    val WarnText @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.warnText
    val DangerText @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.dangerText
    val BarMuted @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.barMuted
    val FocusRing @Composable @ReadOnlyComposable get() = HarborSteelTheme.colors.focusRing
}

private fun HarborSteelColors.toLightColorScheme(): ColorScheme = lightColorScheme(
    primary = accent,
    onPrimary = accentOn,
    primaryContainer = accentSoft,
    onPrimaryContainer = accentText,
    secondary = accentGraphic,
    onSecondary = accentOn,
    secondaryContainer = surface2,
    onSecondaryContainer = label,
    tertiary = warn,
    onTertiary = accentOn,
    tertiaryContainer = warnSoft,
    onTertiaryContainer = warnText,
    background = bg,
    onBackground = label,
    surface = surface,
    onSurface = label,
    surfaceVariant = surface2,
    onSurfaceVariant = label2,
    surfaceContainerLowest = bg,
    surfaceContainerLow = surfaceReflect,
    surfaceContainer = surface,
    surfaceContainerHigh = surface2,
    surfaceContainerHighest = surface2,
    outline = borderCtrl,
    outlineVariant = separator,
    error = danger,
    onError = accentOn,
    errorContainer = dangerSoft,
    onErrorContainer = dangerText
)

private fun HarborSteelColors.toDarkColorScheme(): ColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = accentOn,
    primaryContainer = accentSoft,
    onPrimaryContainer = accentText,
    secondary = accentGraphic,
    onSecondary = accentOn,
    secondaryContainer = surface2,
    onSecondaryContainer = label,
    tertiary = warn,
    onTertiary = bg,
    tertiaryContainer = warnSoft,
    onTertiaryContainer = warnText,
    background = bg,
    onBackground = label,
    surface = surface,
    onSurface = label,
    surfaceVariant = surface2,
    onSurfaceVariant = label2,
    surfaceContainerLowest = bg,
    surfaceContainerLow = surfaceReflect,
    surfaceContainer = surface,
    surfaceContainerHigh = surface2,
    surfaceContainerHighest = surface2,
    outline = borderCtrl,
    outlineVariant = separator,
    error = danger,
    onError = accentOn,
    errorContainer = dangerSoft,
    onErrorContainer = dangerText
)

private val HarborLightColorScheme = LightHarborSteelColors.toLightColorScheme()
private val HarborDarkColorScheme = DarkHarborSteelColors.toDarkColorScheme()

@Composable
fun EmberTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkHarborSteelColors else LightHarborSteelColors
    val colorScheme = if (darkTheme) HarborDarkColorScheme else HarborLightColorScheme

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalHarborSteelColors provides palette,
        LocalHarborSteelIsDark provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = EmberTypography,
            shapes = EmberShapes,
            content = content
        )
    }
}
