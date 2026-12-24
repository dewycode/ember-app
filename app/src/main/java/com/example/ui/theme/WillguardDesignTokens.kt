package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Consolidated WILLGUARD design-system tokens for the approved Harbor Blue / Midnight Navy
 * dark direction (and paired light neutral theme).
 */
object WillguardDesignTokens {
    const val BRAND_NAME = "WILLGUARD"
    const val BRAND_ESSENCE = "Quiet strength."
    const val BRAND_TAGLINE = "Take control of your choices."

    // Approved Harbor Blue / Obsidian dark palette reference tokens
    val MainBg = Color(0xFF03060E)
    val DeepBg = Color(0xFF07090C)
    val Surface = Color(0xFF0C1320)
    val SurfaceSecondary = Color(0xFF161D2B)
    val SurfaceElevated = Color(0xFF232B3B)
    val Border = Color(0xFF2A3953)
    val DeepHarborBlue = Color(0xFF071E48)
    val HarborBlue = Color(0xFF0B356E)
    val PrimaryBlue = Color(0xFF114F91)
    val BrightBlue = Color(0xFF0671B5)
    val CyanHighlight = Color(0xFF029FD4)
    val BlueGlow = Color(0xFF538ED3)
    val PrimaryText = Color(0xFFF4F7FB)
    val SecondaryText = Color(0xFFBBC8DA)
    val MutedText = Color(0xFF9A9DA5)
    val ProgressHighlight = Color(0xFFE2AA54)

    // Standard 8dp-aligned spacing scale
    object Spacing {
        val xs: Dp = 4.dp
        val sm: Dp = 8.dp
        val md: Dp = 12.dp
        val lg: Dp = 16.dp
        val xl: Dp = 20.dp
        val xxl: Dp = 24.dp
        val section: Dp = 32.dp
        val bottomNavClearance: Dp = 104.dp
    }

    // Standard icon grid and optical dimensions
    object IconSize {
        val micro: Dp = 16.dp
        val sm: Dp = 18.dp
        val nav: Dp = 21.dp
        val md: Dp = 22.dp
        val lg: Dp = 24.dp
        val hero: Dp = 28.dp
        val minTouchTarget: Dp = 48.dp
    }

    // Elevation tiers
    object Elevation {
        val flat: Dp = 0.dp
        val subtle: Dp = 6.dp
        val card: Dp = 10.dp
        val emphasized: Dp = 14.dp
        val floating: Dp = 20.dp
    }

    // Brand clear-space ratios (from official lockup SVG: 34/100 of symbol height)
    const val LOCKUP_SYMBOL_ASPECT = 188.64f / 120f
    const val MICRO_SYMBOL_ASPECT = 184.07f / 116f
    const val LOCKUP_GAP_RATIO = 0.34f
}
