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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme

/**
 * Original minimal geometric flame mark for EMBER.
 * Crafted as a clean editorial vector mark—interlocking ocean-cyan flame silhouette with an amber core.
 */
@Composable
fun EmberBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "EMBER emblem" }
    ) {
        val w = this.size.width
        val h = this.size.height

        // Outer architectural ocean-cyan flame silhouette
        val outerPath = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            cubicTo(
                w * 0.72f, h * 0.28f,
                w * 0.88f, h * 0.50f,
                w * 0.82f, h * 0.72f
            )
            cubicTo(
                w * 0.76f, h * 0.89f,
                w * 0.63f, h * 0.95f,
                w * 0.50f, h * 0.95f
            )
            cubicTo(
                w * 0.34f, h * 0.95f,
                w * 0.18f, h * 0.84f,
                w * 0.17f, h * 0.66f
            )
            cubicTo(
                w * 0.16f, h * 0.46f,
                w * 0.34f, h * 0.30f,
                w * 0.50f, h * 0.06f
            )
            close()
        }
        drawPath(
            path = outerPath,
            brush = Brush.verticalGradient(
                colors = listOf(EmberColors.PrimaryBright, EmberColors.Primary, EmberColors.SecondaryBlue)
            )
        )

        // Inner negative-space ocean cutout
        val innerCut = Path().apply {
            moveTo(w * 0.52f, h * 0.34f)
            cubicTo(
                w * 0.64f, h * 0.49f,
                w * 0.70f, h * 0.62f,
                w * 0.66f, h * 0.75f
            )
            cubicTo(
                w * 0.62f, h * 0.84f,
                w * 0.55f, h * 0.88f,
                w * 0.48f, h * 0.88f
            )
            cubicTo(
                w * 0.39f, h * 0.88f,
                w * 0.32f, h * 0.80f,
                w * 0.32f, h * 0.69f
            )
            cubicTo(
                w * 0.32f, h * 0.56f,
                w * 0.41f, h * 0.46f,
                w * 0.52f, h * 0.34f
            )
            close()
        }
        drawPath(path = innerCut, color = EmberColors.Background)

        // Subtle warm amber ember core
        val emberCore = Path().apply {
            moveTo(w * 0.50f, h * 0.56f)
            cubicTo(
                w * 0.57f, h * 0.65f,
                w * 0.59f, h * 0.73f,
                w * 0.56f, h * 0.80f
            )
            cubicTo(
                w * 0.54f, h * 0.84f,
                w * 0.46f, h * 0.84f,
                w * 0.44f, h * 0.80f
            )
            cubicTo(
                w * 0.41f, h * 0.73f,
                w * 0.43f, h * 0.65f,
                w * 0.50f, h * 0.56f
            )
            close()
        }
        drawPath(path = emberCore, color = EmberColors.MilestoneAmber)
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
    Surface(
        color = EmberColors.SecondaryBackground,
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
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(if (showBackButton) "top_bar_back" else "top_bar_drawer")
                ) {
                    Icon(
                        imageVector = if (showBackButton) Icons.Outlined.Explore else Icons.Outlined.Menu,
                        contentDescription = if (showBackButton) "Back" else "Open menu",
                        tint = EmberColors.PrimaryText
                    )
                }

                EmberBrandMark(size = 24.dp)
                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "EMBER",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmberColors.Primary,
                        maxLines = 1
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = EmberColors.PrimaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onUrgeSupportClick,
                    shape = RoundedCornerShape(14.dp),
                    color = EmberColors.PrimaryContainer,
                    border = BorderStroke(1.dp, EmberColors.Primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("top_bar_urge_support")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Spa,
                            contentDescription = null,
                            tint = EmberColors.PrimaryBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Pause",
                            style = MaterialTheme.typography.labelMedium,
                            color = EmberColors.PrimaryBright
                        )
                    }
                }

                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("top_bar_settings")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Settings",
                        tint = EmberColors.SecondaryText
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = EmberColors.Border)
        }
    }
}

@Composable
fun EmberBottomBar(
    currentRoute: String?,
    onSelectTab: (EmberTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = EmberColors.Border)
        NavigationBar(
            containerColor = EmberColors.SecondaryBackground,
            contentColor = EmberColors.PrimaryText,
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EmberColors.PrimaryBright,
                        selectedTextColor = EmberColors.PrimaryBright,
                        indicatorColor = EmberColors.ElevatedCard,
                        unselectedIconColor = EmberColors.MutedText,
                        unselectedTextColor = EmberColors.MutedText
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
    ModalDrawerSheet(
        drawerContainerColor = EmberColors.SecondaryBackground,
        drawerContentColor = EmberColors.PrimaryText,
        modifier = modifier.widthIn(max = 310.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                EmberBrandMark(size = 34.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "EMBER",
                        style = MaterialTheme.typography.titleLarge,
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = if (isGuest) {
                            "${userDisplayName.ifBlank { "Guest" }} • On this device"
                        } else {
                            userDisplayName.ifBlank { "Private Sanctuary" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = EmberColors.Border)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "PRACTICE & GROWTH",
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.MutedText,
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

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = EmberColors.Border)
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "PLANNED MODULES",
                style = MaterialTheme.typography.labelSmall,
                color = EmberColors.MutedText,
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
            HorizontalDivider(color = EmberColors.Border)
            Spacer(modifier = Modifier.height(12.dp))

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
                        shape = RoundedCornerShape(8.dp),
                        color = EmberColors.Card,
                        border = BorderStroke(1.dp, EmberColors.Border)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberColors.MutedText,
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
            selectedContainerColor = EmberColors.ElevatedCard,
            selectedIconColor = EmberColors.PrimaryBright,
            selectedTextColor = EmberColors.PrimaryText,
            unselectedContainerColor = Color.Transparent,
            unselectedIconColor = EmberColors.SecondaryText,
            unselectedTextColor = EmberColors.SecondaryText
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .padding(vertical = 2.dp)
            .testTag(tag)
    )
}

@Composable
fun EmberCard(
    modifier: Modifier = Modifier,
    containerColor: Color = EmberColors.Card,
    borderColor: Color = EmberColors.Border,
    cornerRadius: Dp = 20.dp,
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
    containerColor: Color = EmberColors.Primary,
    contentColor: Color = EmberColors.OnPrimaryDark
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = EmberColors.ElevatedCard,
            disabledContentColor = EmberColors.MutedText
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
    borderColor: Color = EmberColors.Border,
    contentColor: Color = EmberColors.PrimaryText
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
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
    EmberCard(
        modifier = modifier,
        containerColor = EmberColors.Card,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(EmberColors.ElevatedCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = EmberColors.Primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = EmberColors.PrimaryText
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = EmberColors.SecondaryText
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
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                color = EmberColors.Primary,
                trackColor = EmberColors.ElevatedCard,
                strokeWidth = 3.dp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = EmberColors.SecondaryText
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
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        EmberCard(
            borderColor = EmberColors.DangerCoral.copy(alpha = 0.5f),
            contentPadding = PaddingValues(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = EmberColors.DangerCoral
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Unable to load data",
                    style = MaterialTheme.typography.titleMedium,
                    color = EmberColors.PrimaryText
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = EmberColors.SecondaryText
            )
            if (onRetry != null) {
                Spacer(modifier = Modifier.height(16.dp))
                EmberSecondaryButton(text = "Retry", onClick = onRetry)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF07131F)
@Composable
private fun EmberBrandComponentsPreview() {
    EmberTheme {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
