package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.HarborRadii
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.WillguardHomeTokens

/**
 * Official WILLGUARD B / Refined dual-ribbon W emblem (never a shield).
 * Automatically selects the optically tuned micro-emblem (<= 24.dp) and
 * switches between white and black variants to maintain contrast against the active theme.
 */
@Composable
fun EmberBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    darkVariant: Boolean = !HarborSteelTheme.isDark
) {
    val useMicro = size <= 24.dp
    val resId = when {
        useMicro && darkVariant -> R.drawable.ic_willguard_emblem_micro_black
        useMicro -> R.drawable.ic_willguard_emblem_micro_white
        darkVariant -> R.drawable.ic_willguard_symbol_black
        else -> R.drawable.ic_willguard_symbol_white
    }
    val aspect = if (useMicro) {
        com.example.ui.theme.WillguardDesignTokens.MICRO_SYMBOL_ASPECT
    } else {
        com.example.ui.theme.WillguardDesignTokens.LOCKUP_SYMBOL_ASPECT
    }
    Image(
        painter = painterResource(id = resId),
        contentDescription = "WILLGUARD emblem",
        contentScale = ContentScale.Fit,
        modifier = modifier
            .height(size)
            .aspectRatio(aspect)
    )
}

/**
 * Minimal composed WILLGUARD launch/loading screen using the official horizontal lockup
 * over the approved Harbor Blue / Obsidian atmospheric gradient (or clean light neutral surface).
 */
@Composable
fun WillguardSplashScreen(
    statusMessage: String = "Preparing your space...",
    modifier: Modifier = Modifier
) {
    val isDark = HarborSteelTheme.isDark
    val c = HarborSteelTheme.colors

    val content: @Composable () -> Unit = {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 32.dp)
            ) {
                WillguardLockup(
                    symbolHeight = 28.dp,
                    wordmarkSize = 24.sp,
                    darkVariant = !isDark
                )
                Text(
                    text = com.example.ui.theme.WillguardDesignTokens.BRAND_TAGLINE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isDark) WillguardHomeTokens.TextSecondary else c.label2
                )
                Spacer(modifier = Modifier.height(12.dp))
                CircularProgressIndicator(
                    color = if (isDark) WillguardHomeTokens.Cyan else c.accent,
                    trackColor = if (isDark) Color(0x332A3953) else c.surface2,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp)
                )
                if (statusMessage.isNotBlank()) {
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isDark) WillguardHomeTokens.TextMuted else c.label3
                    )
                }
            }
        }
    }

    if (isDark) {
        com.example.ui.theme.TodayAtmosphereBackground(modifier = Modifier.fillMaxSize()) {
            content()
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
        ) {
            content()
        }
    }
}

private val WillguardWordmarkFont = FontFamily(
    Font(R.font.inter, weight = FontWeight.SemiBold)
)

/**
 * Official WILLGUARD horizontal logo lockup derived directly from
 * willguard_b_refined_lockup_white.svg / willguard_b_refined_symbol_black.svg.
 * Uses the exact geometric W-ribbon polygon vector (never a shield) paired with
 * the Inter SemiBold wordmark at the official spacing and aspect ratio.
 * No gradients, glows, shadows, or outlines are applied to the artwork.
 */
@Composable
fun WillguardLockup(
    modifier: Modifier = Modifier,
    symbolHeight: Dp = 18.dp,
    wordmarkSize: TextUnit = 15.5.sp,
    darkVariant: Boolean = false
) {
    val iconRes = if (darkVariant) {
        R.drawable.ic_willguard_symbol_black
    } else {
        R.drawable.ic_willguard_symbol_white
    }
    val textColor = if (darkVariant) Color(0xFF141619) else Color.White
    val gap = symbolHeight * 0.34f // exact 34/100 clear-space ratio from lockup SVG

    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = "WILLGUARD"
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(symbolHeight)
                .aspectRatio(188.64f / 120f)
        )
        Spacer(modifier = Modifier.width(gap))
        Text(
            text = "WILLGUARD",
            fontFamily = WillguardWordmarkFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = wordmarkSize,
            letterSpacing = 0.06.em,
            color = textColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Translucent Harbor Blue top header for the final WILLGUARD homepage.
 * At scroll top: [Menu]   [WILLGUARD]   [Settings]
 * When scrolled: [Menu]   [WILLGUARD / Today]   [Pause pill]
 */
@Composable
fun WillguardHomeTopBar(
    isScrolled: Boolean,
    onOpenDrawer: () -> Unit,
    onUrgeSupportClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isScrolled) {
                    Modifier.background(WillguardHomeTokens.TopBarScrolledBackdrop)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassCircleIconButton(
                icon = Icons.Outlined.Menu,
                contentDescription = "Open menu",
                testTag = "top_bar_drawer",
                onClick = onOpenDrawer
            )

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = isScrolled,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "homeHeaderCenter"
                ) { scrolled ->
                    if (scrolled) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            WillguardLockup(
                                symbolHeight = 12.dp,
                                wordmarkSize = 11.5.sp
                            )
                            Text(
                                text = "Today",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = WillguardHomeTokens.TextPrimary,
                                maxLines = 1
                            )
                        }
                    } else {
                        WillguardLockup(
                            symbolHeight = 17.dp,
                            wordmarkSize = 15.5.sp
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = isScrolled,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "homeHeaderRight"
            ) { scrolled ->
                if (scrolled) {
                    Surface(
                        onClick = onUrgeSupportClick,
                        shape = CircleShape,
                        color = Color.Transparent,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(WillguardHomeTokens.ControlGlassFill)
                            .border(
                                width = 1.dp,
                                color = WillguardHomeTokens.GlassBorderStrong,
                                shape = CircleShape
                            )
                            .testTag("top_bar_urge_support")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Spa,
                                contentDescription = null,
                                tint = WillguardHomeTokens.IceBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Pause",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = WillguardHomeTokens.TextPrimary,
                                maxLines = 1
                            )
                        }
                    }
                } else {
                    GlassCircleIconButton(
                        icon = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        testTag = "top_bar_settings",
                        onClick = onSettingsClick
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(WillguardHomeTokens.ControlGlassFill)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x66C7E4FF),
                            1.0f to Color(0x28538ED3)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = WillguardHomeTokens.TextPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * Floating rounded Harbor Blue glass bottom navigation capsule for the homepage.
 * Preserves the exact 5 routes, order, and labels: Today, Journey, Protect, Journal, Insights.
 */
@Composable
fun WillguardFloatingBottomBar(
    currentRoute: String?,
    onSelectTab: (EmberTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val capsuleShape = RoundedCornerShape(32.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = capsuleShape,
                    ambientColor = Color(0x99020814),
                    spotColor = Color(0x990671B5)
                )
                .clip(capsuleShape)
                .background(WillguardHomeTokens.FloatingNavFill)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0x529EC9F7),
                            0.5f to WillguardHomeTokens.GlassBorderCool,
                            1.0f to Color(0x262A3953)
                        )
                    ),
                    shape = capsuleShape
                )
        ) {
            // Subtle top-edge internal glass highlight
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(0.78f)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.5f to WillguardHomeTokens.SpecularTopStrong,
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmberTab.entries.forEach { tab ->
                    val isSelected = currentRoute == tab.route
                    val pillShape = RoundedCornerShape(26.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 54.dp)
                            .clip(pillShape)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .background(WillguardHomeTokens.FloatingNavActivePill)
                                        .border(
                                            width = 1.dp,
                                            brush = Brush.verticalGradient(
                                                colorStops = arrayOf(
                                                    0.0f to Color(0x9980D8FF),
                                                    0.6f to Color(0x59029FD4),
                                                    1.0f to Color(0x330B356E)
                                                )
                                            ),
                                            shape = pillShape
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .clickable(
                                role = Role.Tab,
                                onClick = { onSelectTab(tab) }
                            )
                            .semantics { selected = isSelected }
                            .testTag("nav_${tab.route}")
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = if (isSelected) {
                                    WillguardHomeTokens.TextPrimary
                                } else {
                                    WillguardHomeTokens.TextSecondary
                                },
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isSelected) {
                                    WillguardHomeTokens.TextPrimary
                                } else {
                                    WillguardHomeTokens.TextSecondary
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

enum class EmberTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    TODAY("today", "Today", Icons.Filled.Home, Icons.Outlined.Home),
    JOURNEY("journey", "Journey", Icons.Filled.Route, Icons.Outlined.Route),
    PROTECT("protect", "Protect", Icons.Filled.Shield, Icons.Outlined.Shield),
    JOURNAL("journal", "Journal", Icons.Filled.Book, Icons.Outlined.Book),
    INSIGHTS("insights", "Insights", Icons.Filled.Analytics, Icons.Outlined.Analytics)
}

@Composable
fun EmberTopAppBar(
    title: String,
    onOpenDrawer: () -> Unit,
    onUrgeSupportClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    transparentBackdrop: Boolean = false
) {
    val c = HarborSteelTheme.colors
    Surface(
        color = if (transparentBackdrop) Color.Transparent else c.surface,
        tonalElevation = 0.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = if (showBackButton) onBackClick else onOpenDrawer,
                    modifier = Modifier.testTag(if (showBackButton) "top_bar_back" else "top_bar_drawer")
                ) {
                    Icon(
                        imageVector = if (showBackButton) Icons.Outlined.Explore else Icons.Outlined.Menu,
                        contentDescription = if (showBackButton) "Back" else "Open menu",
                        tint = if (transparentBackdrop) WillguardHomeTokens.TextPrimary else c.label
                    )
                }

                EmberBrandMark(
                    size = 18.dp,
                    darkVariant = !transparentBackdrop && !HarborSteelTheme.isDark
                )
                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "WILLGUARD",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (transparentBackdrop) WillguardHomeTokens.IceBlue else c.accentText,
                        maxLines = 1
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (transparentBackdrop) WillguardHomeTokens.TextPrimary else c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onUrgeSupportClick,
                    shape = RoundedCornerShape(HarborRadii.Button),
                    color = if (transparentBackdrop) Color(0x470B356E) else c.accentSoft,
                    border = BorderStroke(
                        1.dp,
                        if (transparentBackdrop) WillguardHomeTokens.GlassBorderStrong else c.separator
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("top_bar_urge_support")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Spa,
                            contentDescription = null,
                            tint = if (transparentBackdrop) WillguardHomeTokens.IceBlue else c.accentText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Pause",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (transparentBackdrop) WillguardHomeTokens.TextPrimary else c.accentText
                        )
                    }
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier.testTag("top_bar_settings")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = if (transparentBackdrop) WillguardHomeTokens.TextSecondary else c.label2
                    )
                }
            }
            if (!transparentBackdrop) {
                HorizontalDivider(thickness = 1.dp, color = c.separator)
            }
        }
    }
}

@Composable
fun EmberNavigationDrawerSheet(
    currentRoute: String?,
    userDisplayName: String,
    isGuest: Boolean = false,
    onNavigate: (String) -> Unit,
    onConnectGoogle: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    ModalDrawerSheet(
        drawerContainerColor = c.surface,
        drawerContentColor = c.label,
        modifier = modifier.widthIn(max = 310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WillguardLockup(
                    symbolHeight = 18.dp,
                    wordmarkSize = 16.sp,
                    darkVariant = !HarborSteelTheme.isDark
                )
                Text(
                    text = if (isGuest) {
                        "${userDisplayName.ifBlank { "Guest" }} (On this device)"
                    } else {
                        userDisplayName.ifBlank { com.example.ui.theme.WillguardDesignTokens.BRAND_TAGLINE }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = c.label2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = c.separator)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "PRACTICE & GROWTH",
                style = MaterialTheme.typography.labelSmall,
                color = c.label3,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            DrawerItemRow(
                label = "Meditation",
                icon = Icons.Outlined.SelfImprovement,
                selected = currentRoute == "meditation",
                tag = "drawer_meditation",
                onClick = { onNavigate("meditation") }
            )
            DrawerItemRow(
                label = "Cognitive Exercises",
                icon = Icons.Outlined.Psychology,
                selected = currentRoute == "urge_support",
                tag = "drawer_urge_support",
                onClick = { onNavigate("urge_support") }
            )
            DrawerItemRow(
                label = "Lessons",
                icon = Icons.AutoMirrored.Outlined.MenuBook,
                selected = currentRoute == "lessons",
                tag = "drawer_lessons",
                onClick = { onNavigate("lessons") }
            )
            DrawerItemRow(
                label = "Challenges",
                icon = Icons.Outlined.Flag,
                selected = currentRoute == "challenges",
                tag = "drawer_challenges",
                onClick = { onNavigate("challenges") }
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = c.separator)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "PLANNED MODULES",
                style = MaterialTheme.typography.labelSmall,
                color = c.label3,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )

            DrawerItemRow(
                label = "AI Mentor",
                badgeText = "Unavailable",
                icon = Icons.Outlined.SmartToy,
                selected = currentRoute == "ai_mentor",
                tag = "drawer_ai_mentor",
                onClick = { onNavigate("ai_mentor") }
            )
            DrawerItemRow(
                label = "Community",
                badgeText = "Not live",
                icon = Icons.Outlined.Groups,
                selected = currentRoute == "community",
                tag = "drawer_community",
                onClick = { onNavigate("community") }
            )

            Spacer(modifier = Modifier.weight(1f))
            HorizontalDivider(color = c.separator)
            Spacer(modifier = Modifier.height(16.dp))

            DrawerItemRow(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                selected = currentRoute == "settings",
                tag = "drawer_settings",
                onClick = { onNavigate("settings") }
            )
            if (isGuest) {
                DrawerItemRow(
                    label = "Connect Google Account",
                    badgeText = "Local only",
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    selected = false,
                    tag = "drawer_connect_google",
                    onClick = onConnectGoogle
                )
            } else {
                DrawerItemRow(
                    label = "Sign Out",
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    selected = false,
                    tag = "drawer_sign_out",
                    onClick = onSignOut
                )
            }
        }
    }
}

@Composable
private fun DrawerItemRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    tag: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val c = HarborSteelTheme.colors
    NavigationDrawerItem(
        label = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                if (badgeText != null) {
                    Surface(
                        shape = RoundedCornerShape(HarborRadii.Chip),
                        color = c.surface2,
                        border = BorderStroke(1.dp, c.separator)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = c.label3,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        selected = selected,
        onClick = onClick,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
        },
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = c.accentSoft,
            selectedIconColor = c.accentGraphic,
            selectedTextColor = c.accentText,
            unselectedContainerColor = Color.Transparent,
            unselectedIconColor = c.label2,
            unselectedTextColor = c.label2
        ),
        shape = RoundedCornerShape(HarborRadii.Button),
        modifier = Modifier
            .padding(vertical = 2.dp)
            .testTag(tag)
    )
}

@Composable
fun EmberCard(
    modifier: Modifier = Modifier,
    containerColor: Color = HarborSteelTheme.colors.surface,
    borderColor: Color = HarborSteelTheme.colors.separator,
    cornerRadius: Dp = HarborRadii.Surface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(containerColor)
        .border(1.dp, borderColor, shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(contentPadding)

    Column(modifier = baseModifier, content = content)
}

@Composable
fun EmberPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = HarborSteelTheme.colors.accent,
    contentColor: Color = HarborSteelTheme.colors.accentOn
) {
    val c = HarborSteelTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(HarborRadii.Button),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = c.surface2,
            disabledContentColor = c.label3
        ),
        modifier = modifier.height(48.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun EmberSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = HarborSteelTheme.colors.borderCtrl,
    contentColor: Color = HarborSteelTheme.colors.label
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(HarborRadii.Button),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = HarborSteelTheme.colors.surface,
            contentColor = contentColor
        ),
        modifier = modifier.height(48.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun EmberEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val c = HarborSteelTheme.colors
    EmberCard(
        modifier = modifier,
        containerColor = c.surface,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.accentGraphic,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.label
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.label2
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                EmberPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun EmberLoadingState(
    message: String = "Preparing your space...",
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = c.accentGraphic,
                trackColor = c.surface2,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.label2
            )
        }
    }
}

@Composable
fun EmberErrorState(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        EmberCard(
            containerColor = c.dangerSoft,
            borderColor = c.danger,
            contentPadding = PaddingValues(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = c.dangerText
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Unable to load data",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.dangerText
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = c.label
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(16.dp))
                EmberSecondaryButton(text = "Retry", onClick = onRetry)
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EmberBrandComponentsLightPreview() {
    EmberTheme(darkTheme = false) {
        Column(
            modifier = Modifier
                .background(HarborSteelTheme.colors.bg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EmberTopAppBar(
                title = "Today",
                onOpenDrawer = {},
                onUrgeSupportClick = {},
                onSettingsClick = {}
            )
            EmberEmptyState(
                icon = Icons.Outlined.Book,
                title = "No journal entries yet",
                subtitle = "Capture your thoughts privately whenever clarity or tension arises."
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EmberBrandComponentsDarkPreview() {
    EmberTheme(darkTheme = true) {
        Column(
            modifier = Modifier
                .background(HarborSteelTheme.colors.bg)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            EmberTopAppBar(
                title = "Today",
                onOpenDrawer = {},
                onUrgeSupportClick = {},
                onSettingsClick = {}
            )
            EmberEmptyState(
                icon = Icons.Outlined.Book,
                title = "No journal entries yet",
                subtitle = "Capture your thoughts privately whenever clarity or tension arises."
            )
        }
    }
}
