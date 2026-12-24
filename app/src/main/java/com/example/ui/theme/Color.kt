package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Semantic color tokens for the Refined Harbor Steel design system.
 * Dark mode strictly separates button fill (`accent`), graphical indicators (`accentGraphic`),
 * readable accent text (`accentText`), and subtle highlight surfaces (`accentSoft`).
 */
@Immutable
data class HarborSteelColors(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val surfaceReflect: Color,
    val label: Color,
    val label2: Color,
    val label3: Color,
    val separator: Color,
    val borderCtrl: Color,
    val accent: Color,
    val accentOn: Color,
    val accentGraphic: Color,
    val accentSoft: Color,
    val accentText: Color,
    val warn: Color,
    val warnSoft: Color,
    val warnText: Color,
    val danger: Color,
    val dangerSoft: Color,
    val dangerText: Color,
    val barMuted: Color,
    val focusRing: Color
)

val LightHarborSteelColors = HarborSteelColors(
    bg = Color(0xFFF4F4F2),
    surface = Color(0xFFFCFCFB),
    surface2 = Color(0xFFEAEAE6),
    surfaceReflect = Color(0xFFF8F7F4),
    label = Color(0xFF14181E),
    label2 = Color(0xFF464D56),
    label3 = Color(0xFF5B636D),
    separator = Color(0xFFDAD9D4),
    borderCtrl = Color(0xFF7C838C),
    accent = Color(0xFF244268),
    accentOn = Color(0xFFFFFFFF),
    accentGraphic = Color(0xFF244268),
    accentSoft = Color(0xFFE7EDF3),
    accentText = Color(0xFF1E3859),
    warn = Color(0xFF8D5812),
    warnSoft = Color(0xFFF9F1E4),
    warnText = Color(0xFF73470D),
    danger = Color(0xFF993230),
    dangerSoft = Color(0xFFF8ECEB),
    dangerText = Color(0xFF7F2624),
    barMuted = Color(0xFF8A919B),
    focusRing = Color(0xFF244268)
)

val DarkHarborSteelColors = HarborSteelColors(
    bg = Color(0xFF07090C),
    surface = Color(0xFF0D1015),
    surface2 = Color(0xFF141922),
    surfaceReflect = Color(0xFF10141C),
    label = Color(0xFFF4F7FB),
    label2 = Color(0xFFBBC8DA),
    label3 = Color(0xFF9A9DA5),
    separator = Color(0xFF263244),
    borderCtrl = Color(0xFF6F7782),
    accent = Color(0xFF345D91),
    accentOn = Color(0xFFFFFFFF),
    accentGraphic = Color(0xFF5282BE),
    accentSoft = Color(0xFF172334),
    accentText = Color(0xFF8AB4EC),
    warn = Color(0xFFE2AA54),
    warnSoft = Color(0xFF261E13),
    warnText = Color(0xFFECC380),
    danger = Color(0xFFB64643),
    dangerSoft = Color(0xFF291818),
    dangerText = Color(0xFFED9593),
    barMuted = Color(0xFF647182),
    focusRing = Color(0xFF5B8BC7)
)
