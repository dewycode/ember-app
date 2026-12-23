package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.HarborRadii
import com.example.ui.theme.HarborSteelTheme

/**
 * Minimal geometric shield mark styled in flat Refined Harbor Steel tokens.
 * No gradients or decorative colors.
 */
@Composable
fun EmberBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    val c = HarborSteelTheme.colors
    val shieldColor = c.accentGraphic
    val cutoutColor = c.bg

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "EMBER emblem" }
    ) {
        val w = this.size.width
        val h = this.size.height

        val shieldPath = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.22f)
            lineTo(w * 0.82f, h * 0.60f)
            cubicTo(
                w * 0.78f, h * 0.78f,
                w * 0.66f, h * 0.88f,
                w * 0.50f, h * 0.94f
            )
            cubicTo(
                w * 0.34f, h * 0.88f,
                w * 0.22f, h * 0.78f,
                w * 0.18f, h * 0.60f
            )
            lineTo(w * 0.14f, h * 0.22f)
            close()
        }
        drawPath(path = shieldPath, color = shieldColor)

        val innerCut = Path().apply {
            moveTo(w * 0.50f, h * 0.26f)
            lineTo(w * 0.70f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.78f)
            lineTo(w * 0.30f, h * 0.36f)
            close()
        }
        drawPath(path = innerCut, color = cutoutColor)

        val centerPillar = Path().apply {
            moveTo(w * 0.50f, h * 0.40f)
            lineTo(w * 0.57f, h * 0.48f)
            lineTo(w * 0.50f, h * 0.70f)
            lineTo(w * 0.43f, h * 0.48f)
            close()
        }
        drawPath(path = centerPillar, color = shieldColor)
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
    onBackClick: () -> Unit = {}
) {
    val c = HarborSteelTheme.colors
    Surface(
        color = c.surface,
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
                        tint = c.label
                    )
                }

                EmberBrandMark(size = 24.dp)
                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EMBER",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.accentText,
                        maxLines = 1
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = c.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onUrgeSupportClick,
                    shape = RoundedCornerShape(HarborRadii.Button),
                    color = c.accentSoft,
                    border = BorderStroke(1.dp, c.separator),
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
                            tint = c.accentText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Pause",
                            style = MaterialTheme.typography.labelMedium,
                            color = c.accentText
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
                        tint = c.label2
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = c.separator)
        }
    }
}

@Composable
fun EmberBottomBar(
    currentRoute: String?,
    onSelectTab: (EmberTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = HarborSteelTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = c.separator)
        NavigationBar(
            containerColor = c.surface,
            contentColor = c.label,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars
        ) {
            EmberTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag("nav_${tab.route}"),
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = c.accentGraphic,
                        selectedTextColor = c.accentText,
                        indicatorColor = c.accentSoft,
                        unselectedIconColor = c.label3,
                        unselectedTextColor = c.label3
                    )
                )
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                EmberBrandMark(size = 32.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "EMBER",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.label
                    )
                    Text(
                        text = if (isGuest) {
                            "${userDisplayName.ifBlank { "Guest" }} (On this device)"
                        } else {
                            userDisplayName.ifBlank { "Private Sanctuary" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.label2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
    message: String = "Syncing your sanctuary...",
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
