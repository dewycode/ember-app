package com.example.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Centralized design tokens for the approved Dark Harbor Blue + Midnight Navy
 * glassmorphic WILLGUARD homepage and its chrome.
 */
object WillguardHomeTokens {
    // Base & Surface tokens
    val HomeBg = Color(0xFF07090C)
    val ObsidianBg = Color(0xFF07090C)
    val ObsidianSurface = Color(0xFF0D1015)
    val HomeSurface = Color(0xFF0D1015)
    val HomeSurface2 = Color(0xFF141922)
    val HomeSurface3 = Color(0xFF1D2430)
    val HomeBorder = Color(0xFF263244)

    // Blue gradient atmosphere system
    val BlueTop = Color(0xFF1E63B3)
    val BlueDeep = Color(0xFF0D2B4F)
    val BlueMid = Color(0xFF0B356E)
    val Blue = Color(0xFF114F91)
    val BlueBright = Color(0xFF0671B5)
    val Cyan = Color(0xFF029FD4)
    val BlueGlow = Color(0xFF538ED3)
    val IceBlue = Color(0xFFD9ECFF)

    // Typography & restrained highlight tokens
    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFFBBC8DA)
    val TextMuted = Color(0xFF9A9DA5)

    // Translucent glass borders & reflections
    val GlassBorderCool = Color(0x3084A8D8)      // ~19% cool blue hairline
    val GlassBorderStrong = Color(0x4788B4E8)    // ~28% cool blue edge
    val GlassBorderCyan = Color(0x80029FD4)      // ~50% luminous cyan highlight
    val GlassBorderAction = Color(0x66A8D5FF)    // ~40% icy rim on primary action
    val SpecularTopSoft = Color(0x17FFFFFF)      // ~9% internal top reflection
    val SpecularTopStrong = Color(0x29FFFFFF)    // ~16% crisp specular highlight
    val HairlineDivider = Color(0x2484A8D8)      // ~14% row separator

    // Date pill fills
    val DateSelectedTop = Color(0xFFF8FBFF)
    val DateSelectedBottom = Color(0xFFD6E9FF)
    val DateSelectedText = Color(0xFF071E48)

    // Primary atmospheric gradient: Harbor Blue concentrated in top ~36%, transitioning smoothly to Obsidian Black
    val PageBaseGradient: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to BlueTop,
            0.20f to BlueDeep,
            0.38f to ObsidianBg,
            1.00f to ObsidianBg
        )
    )

    val TopBarScrolledBackdrop: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0xE60D2B4F),
            0.75f to Color(0xCC07090C),
            1.0f to Color(0x0007090C)
        )
    )

    val BottomFadeMaskGradient: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0x0007090C),
            0.36f to Color(0xA607090C),
            0.72f to Color(0xE807090C),
            1.00f to ObsidianBg
        )
    )

    val PrimaryActionGradient: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Blue,
            0.52f to BlueBright,
            1.00f to BlueMid
        )
    )

    val PrimaryActionBorder: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x99C7E4FF),
            0.5f to Color(0x4D538ED3),
            1.0f to Color(0x33071E48)
        )
    )

    val UrgeSupportGlassFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0x8A0A4F94),
            0.48f to Color(0xA60B356E),
            1.00f to Color(0xD6071E48)
        )
    )

    val UrgeSupportBorder: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color(0xA653A8EB),
            0.5f to Color(0x66029FD4),
            1.0f to Color(0x40114F91)
        )
    )

    val GlassStrongFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0xC21A263A),
            0.42f to Color(0xD90E141E),
            1.00f to Color(0xEB0D1015)
        )
    )

    val GlassMediumFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0xBA141B26),
            0.55f to Color(0xD90D1015),
            1.00f to Color(0xEB0B0E13)
        )
    )

    val GlassSubtleFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0xB3121821),
            0.55f to Color(0xD60D1015),
            1.00f to Color(0xE80B0D12)
        )
    )

    val FloatingNavFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xE0131C2B),
            0.48f to Color(0xEB0D1119),
            1.00f to Color(0xF507090C)
        )
    )

    val FloatingNavActivePill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0x9E029FD4),
            0.48f to Color(0x8F0671B5),
            1.00f to Color(0x940D2B4F)
        )
    )

    val ControlGlassFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x524A8BD6),
            1.0f to Color(0x470B2A5A)
        )
    )

    val StatSubTileFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x801C283C),
            1.0f to Color(0xB3090F1B)
        )
    )

    val DateUnselectedFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x801B2942),
            1.0f to Color(0xB809101E)
        )
    )

    val DateSelectedFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to DateSelectedTop,
            1.0f to DateSelectedBottom
        )
    )
}

enum class HarborGlassLevel {
    STRONG,
    MEDIUM,
    SUBTLE,
    URGENT_BLUE
}

/**
 * Gradient-only full-bleed atmospheric backdrop shared across all five primary tabs.
 * Concentrates the Harbor Blue illumination within the top ~36% of the viewport and
 * transitions smoothly into deep matte Obsidian Black (#07090C) below.
 * Zero photographs or bitmap backgrounds.
 */
@Composable
fun TodayAtmosphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .background(WillguardHomeTokens.PageBaseGradient)
            .drawBehind {
                val topBandHeight = size.height * 0.36f
                // Controlled upper-center Harbor Blue atmospheric glow inside top ~36%
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x662780DE),
                            0.42f to Color(0x2E1E63B3),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, topBandHeight * 0.06f),
                        radius = size.width * 0.82f
                    ),
                    size = Size(size.width, topBandHeight)
                )
                // Subtle near-black edge vignette framing the blue atmosphere smoothly into #07090C
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x6607090C),
                            0.22f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1.00f to Color(0x6607090C)
                        )
                    ),
                    size = Size(size.width, topBandHeight)
                )
            }
    ) {
        content()
    }
}

/**
 * Non-interactive fade mask placed behind the persistent floating bottom navigation bar
 * so scrolled content transitions naturally into Obsidian Black (#07090C).
 */
@Composable
fun WillguardBottomFadeMask(
    modifier: Modifier = Modifier,
    height: Dp = 112.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(WillguardHomeTokens.BottomFadeMaskGradient)
    )
}

/**
 * Layered translucent glass surface with cool-blue outer border and top specular highlight.
 */
@Composable
fun HarborGlassCard(
    modifier: Modifier = Modifier,
    level: HarborGlassLevel = HarborGlassLevel.MEDIUM,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    shadowElevation: Dp = when (level) {
        HarborGlassLevel.STRONG -> 18.dp
        HarborGlassLevel.URGENT_BLUE -> 14.dp
        HarborGlassLevel.MEDIUM -> 10.dp
        HarborGlassLevel.SUBTLE -> 6.dp
    },
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = when (level) {
        HarborGlassLevel.STRONG -> WillguardHomeTokens.GlassStrongFill
        HarborGlassLevel.MEDIUM -> WillguardHomeTokens.GlassMediumFill
        HarborGlassLevel.SUBTLE -> WillguardHomeTokens.GlassSubtleFill
        HarborGlassLevel.URGENT_BLUE -> WillguardHomeTokens.UrgeSupportGlassFill
    }
    val borderBrush = when (level) {
        HarborGlassLevel.STRONG -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0x669EC9F7),
                0.4f to WillguardHomeTokens.GlassBorderStrong,
                1.0f to Color(0x2434496B)
            )
        )
        HarborGlassLevel.URGENT_BLUE -> WillguardHomeTokens.UrgeSupportBorder
        HarborGlassLevel.MEDIUM -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0x479EC9F7),
                0.5f to WillguardHomeTokens.GlassBorderCool,
                1.0f to Color(0x1F2A3953)
            )
        )
        HarborGlassLevel.SUBTLE -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0x389EC9F7),
                0.6f to WillguardHomeTokens.GlassBorderCool,
                1.0f to Color(0x1A2A3953)
            )
        )
    }
    val ambientColor = when (level) {
        HarborGlassLevel.URGENT_BLUE -> Color(0x660671B5)
        HarborGlassLevel.STRONG -> Color(0x80020814)
        else -> Color(0x66020814)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = ambientColor,
                spotColor = ambientColor
            )
            .clip(shape)
            .background(fillBrush)
            .then(
                if (level == HarborGlassLevel.STRONG) {
                    Modifier.drawBehind {
                        drawRect(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0.0f to Color(0x4A029FD4),
                                    0.5f to Color(0x1F0671B5),
                                    1.0f to Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, size.height * 0.04f),
                                radius = size.width * 0.62f
                            )
                        )
                    }
                } else {
                    Modifier
                }
            )
            .border(width = 1.dp, brush = borderBrush, shape = shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
    ) {
        // Subtle top-edge internal glass reflection
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.86f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.5f to if (level == HarborGlassLevel.STRONG || level == HarborGlassLevel.URGENT_BLUE) {
                                WillguardHomeTokens.SpecularTopStrong
                            } else {
                                WillguardHomeTokens.SpecularTopSoft
                            },
                            1.0f to Color.Transparent
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}
