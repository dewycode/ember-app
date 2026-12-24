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
    val HomeBg = Color(0xFF03060E)
    val HomeSurface = Color(0xFF0C1320)
    val HomeSurface2 = Color(0xFF161D2B)
    val HomeSurface3 = Color(0xFF232B3B)
    val HomeBorder = Color(0xFF2A3953)

    // Blue gradient atmosphere system
    val BlueDeep = Color(0xFF071E48)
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
    val GoldTrophyOnly = Color(0xFFE2AA54)

    // Translucent glass borders & reflections
    val GlassBorderCool = Color(0x3884A8D8)      // ~22% cool blue hairline
    val GlassBorderStrong = Color(0x5288B4E8)    // ~32% cool blue edge
    val GlassBorderCyan = Color(0x8A029FD4)      // ~54% luminous cyan highlight
    val GlassBorderAction = Color(0x66A8D5FF)    // ~40% icy rim on primary action
    val SpecularTopSoft = Color(0x1AFFFFFF)      // ~10% internal top reflection
    val SpecularTopStrong = Color(0x2EFFFFFF)    // ~18% crisp specular highlight
    val HairlineDivider = Color(0x2484A8D8)      // ~14% row separator

    // Date pill fills
    val DateSelectedTop = Color(0xFFF8FBFF)
    val DateSelectedBottom = Color(0xFFD6E9FF)
    val DateSelectedText = Color(0xFF071E48)

    // Reusable vertical + atmospheric gradients
    val PageBaseGradient: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to BlueDeep,
            0.40f to HomeSurface,
            0.78f to HomeBg,
            1.00f to HomeBg
        )
    )

    val TopBarScrolledBackdrop: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0xE0071E48),
            0.8f to Color(0xCC0C1320),
            1.0f to Color(0x000C1320)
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
            0.00f to Color(0xB8213554),
            0.38f to Color(0xC8101C32),
            1.00f to Color(0xE0060B16)
        )
    )

    val GlassMediumFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0x9E232B3B),
            0.55f to Color(0xC70C1320),
            1.00f to Color(0xDC050912)
        )
    )

    val GlassSubtleFill: Brush = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to Color(0x8A1F293B),
            0.55f to Color(0xBD0C1320),
            1.00f to Color(0xD6060A13)
        )
    )

    val FloatingNavFill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xD9162033),
            0.45f to Color(0xE80C1320),
            1.00f to Color(0xF203060E)
        )
    )

    val FloatingNavActivePill: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color(0xA6029FD4),
            0.45f to Color(0x990671B5),
            1.00f to Color(0x990B356E)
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
 * Gradient-only full-bleed Dark Harbor Blue + Midnight Navy atmospheric backdrop.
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
                // Upper central luminous Harbor Blue radial glow behind toolbar and greeting
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xB3029FD4),
                            0.24f to Color(0x7A0671B5),
                            0.55f to Color(0x40114F91),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, size.height * -0.02f),
                        radius = size.width * 0.92f
                    ),
                    size = Size(size.width, size.height * 0.62f)
                )
                // Soft secondary ambient depth aura behind the mid-screen hero dial
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x380671B5),
                            0.55f to Color(0x140B356E),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.50f, size.height * 0.42f),
                        radius = size.width * 0.78f
                    ),
                    size = size
                )
            }
    ) {
        content()
    }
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
