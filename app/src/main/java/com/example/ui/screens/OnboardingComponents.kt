package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.WillguardHomeTokens

internal val OnboardingInterFont = FontFamily.SansSerif

/**
 * Exact onboarding-specific visual tokens matched to the approved
 * "WILLGUARD — FINAL ONBOARDING FLOW" reference image.
 */
internal object OnboardingRefTokens {
    val BgObsidian = Color(0xFF06090F)
    val BgTopNavy = Color(0xFF0D213B)
    val BgGlowPeak = Color(0xFF1A4373)

    val ProgressActive = Color(0xFFF2F6FC)
    val ProgressInactive = Color(0xFF28364A)

    val SectionLabel = Color(0xFF93A6BE)
    val Heading = Color(0xFFF4F7FB)
    val Body = Color(0xFF98A9BE)
    val BodyMuted = Color(0xFF7D8EA3)
    val SkipText = Color(0xFFC8D4E3)
    val SecondaryActionText = Color(0xFFD5E1EE)

    val PrimaryBtnTop = Color(0xFF3E78BA)
    val PrimaryBtnBottom = Color(0xFF3066A3)
    val PrimaryBtnHighlight = Color(0x558BB8EB)

    val CardFill = Color(0xFF0E131B)
    val CardBorder = Color(0xFF2B3A4F)
    val Hairline = Color(0xFF1F2B3B)

    val InputFill = Color(0xFF0E1520)
    val InputBorder = Color(0xFF2B3B50)
    val InputBorderFocused = Color(0xFF4E7DB8)

    val IconTint = Color(0xFFD6E2F0)

    // Status pills on Screen 04
    val NeutralPillFill = Color(0xFF182230)
    val NeutralPillBorder = Color(0xFF34455C)
    val NeutralPillText = Color(0xFFC8D5E4)

    val ManualPillFill = Color(0xFF2B2010)
    val ManualPillBorder = Color(0xFF735222)
    val ManualPillText = Color(0xFFE5AC58)

    val ActivePillFill = Color(0xFF102A42)
    val ActivePillBorder = Color(0xFF2C638F)
    val ActivePillText = Color(0xFF9FD2FA)

    // Outlined compact "Set up" button
    val SetupBtnFill = Color(0xFF131A25)
    val SetupBtnBorder = Color(0xFF43566E)
    val SetupBtnText = Color(0xFFEAF1FA)

    val BaseGradient: Brush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to BgTopNavy,
            0.24f to Color(0xFF091627),
            0.54f to BgObsidian,
            1.00f to BgObsidian
        )
    )
}

/**
 * Deeper, calmer Harbor Blue / Midnight Navy -> Obsidian backdrop matching the approved
 * five-screen onboarding reference without altering the five main app tabs.
 */
@Composable
internal fun OnboardingAtmosphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .background(OnboardingRefTokens.BaseGradient)
            .drawBehind {
                val glowHeight = size.height * 0.64f
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to OnboardingRefTokens.BgGlowPeak.copy(alpha = 0.72f),
                            0.38f to Color(0xFF133154).copy(alpha = 0.42f),
                            0.74f to Color(0xFF091423).copy(alpha = 0.14f),
                            1.00f to Color.Transparent
                        ),
                        center = Offset(size.width * 0.56f, glowHeight * 0.18f),
                        radius = size.width * 0.94f
                    ),
                    size = Size(size.width, glowHeight)
                )
            }
    ) {
        content()
    }
}

/**
 * Reference top header: 5-segment crisp white/slate progress bar + optional right-aligned Skip.
 * Screens 02–05 omit top-left back arrow and center lockup to match the approved reference.
 */
@Composable
internal fun OnboardingTopBar(
    currentStep: Int,
    totalSteps: Int = 5,
    showSkip: Boolean,
    enabled: Boolean,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(totalSteps) { index ->
                val isReached = index <= currentStep
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(
                            if (isReached) {
                                OnboardingRefTokens.ProgressActive
                            } else {
                                OnboardingRefTokens.ProgressInactive
                            }
                        )
                )
            }
        }

        if (showSkip) {
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onSkip,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_skip_button")
            ) {
                Text(
                    text = "Skip",
                    fontFamily = OnboardingInterFont,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = OnboardingRefTokens.SkipText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun OnboardingSectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        fontFamily = OnboardingInterFont,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.12.em,
        color = OnboardingRefTokens.SectionLabel,
        modifier = modifier
    )
}

@Composable
internal fun OnboardingPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(10.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            OnboardingRefTokens.PrimaryBtnTop,
            OnboardingRefTokens.PrimaryBtnBottom
        )
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(brush = fillBrush, alpha = if (enabled) 1f else 0.45f)
            .border(
                width = 0.75.dp,
                color = OnboardingRefTokens.PrimaryBtnHighlight,
                shape = shape
            )
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.25f)),
                onClick = onClick
            )
            .padding(horizontal = 20.dp, vertical = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = OnboardingInterFont,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Borderless centered text link sitting beneath the primary button on Screens 02–04
 * ("Back", "Skip this step", "Skip for now") matching the reference image exactly.
 */
@Composable
internal fun OnboardingSecondaryLink(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Text(
            text = text,
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) OnboardingRefTokens.SecondaryActionText else OnboardingRefTokens.BodyMuted,
            maxLines = 1
        )
    }
}

/**
 * Unboxed pillar row directly on the dark atmospheric canvas with subtle bottom hairline divider
 * matching Screen 02 of the approved reference.
 */
@Composable
internal fun OnboardingPillarRow(
    icon: ImageVector,
    title: String,
    description: String,
    showDivider: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OnboardingRefTokens.IconTint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = OnboardingInterFont,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnboardingRefTokens.Heading
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                fontFamily = OnboardingInterFont,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Normal,
                color = OnboardingRefTokens.Body
            )
        }
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = OnboardingRefTokens.Hairline
            )
        }
    }
}

internal enum class ProtectionPillTone {
    NEUTRAL,
    MANUAL_AMBER,
    CONFIGURED_BLUE
}

/**
 * Dark matte bordered card for Screen 04 matching the exact layout of the reference:
 * [icon] [Title]                        [Status Pill]
 * [Description]
 * [Small explanatory note]              [Set up]
 */
@Composable
internal fun OnboardingProtectionCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusLabel: String,
    pillTone: ProtectionPillTone,
    detailNote: String,
    actionLabel: String,
    actionEnabled: Boolean,
    statusTestTag: String,
    actionTestTag: String,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(12.dp)
    val (pillFill, pillBorder, pillText) = when (pillTone) {
        ProtectionPillTone.NEUTRAL -> Triple(
            OnboardingRefTokens.NeutralPillFill,
            OnboardingRefTokens.NeutralPillBorder,
            OnboardingRefTokens.NeutralPillText
        )
        ProtectionPillTone.MANUAL_AMBER -> Triple(
            OnboardingRefTokens.ManualPillFill,
            OnboardingRefTokens.ManualPillBorder,
            OnboardingRefTokens.ManualPillText
        )
        ProtectionPillTone.CONFIGURED_BLUE -> Triple(
            OnboardingRefTokens.ActivePillFill,
            OnboardingRefTokens.ActivePillBorder,
            OnboardingRefTokens.ActivePillText
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(OnboardingRefTokens.CardFill)
            .border(width = 1.dp, color = OnboardingRefTokens.CardBorder, shape = cardShape)
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OnboardingRefTokens.IconTint,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                fontFamily = OnboardingInterFont,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = OnboardingRefTokens.Heading,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(pillFill)
                    .border(width = 1.dp, color = pillBorder, shape = RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .semantics(mergeDescendants = true) {}
                    .testTag(statusTestTag)
            ) {
                Text(
                    text = statusLabel,
                    fontFamily = OnboardingInterFont,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = pillText,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = description,
            fontFamily = OnboardingInterFont,
            fontSize = 12.5.sp,
            lineHeight = 17.5.sp,
            color = OnboardingRefTokens.Body
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = detailNote,
                fontFamily = OnboardingInterFont,
                fontSize = 10.5.sp,
                lineHeight = 14.5.sp,
                color = OnboardingRefTokens.BodyMuted,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))

            val btnShape = RoundedCornerShape(8.dp)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(btnShape)
                    .background(OnboardingRefTokens.SetupBtnFill)
                    .border(
                        width = 1.dp,
                        color = if (actionEnabled) OnboardingRefTokens.SetupBtnBorder else OnboardingRefTokens.CardBorder,
                        shape = btnShape
                    )
                    .clickable(
                        enabled = actionEnabled,
                        role = Role.Button,
                        onClick = onActionClick
                    )
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag(actionTestTag),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = actionLabel,
                    fontFamily = OnboardingInterFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (actionEnabled) OnboardingRefTokens.SetupBtnText else OnboardingRefTokens.BodyMuted,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Icon + label + right value row inside Screen 05's single dark matte summary card.
 */
@Composable
internal fun OnboardingSummaryRow(
    icon: ImageVector,
    label: String,
    value: String,
    showDivider: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = OnboardingRefTokens.IconTint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                fontFamily = OnboardingInterFont,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = OnboardingRefTokens.Heading,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                fontFamily = OnboardingInterFont,
                fontSize = 12.5.sp,
                color = OnboardingRefTokens.Body
            )
        }
        if (showDivider) {
            HorizontalDivider(
                thickness = 1.dp,
                color = OnboardingRefTokens.Hairline
            )
        }
    }
}

@Composable
internal fun BlockingSetupExplanationDialog(
    usageAccessGranted: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.HomeSurface2,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        title = {
            Text(
                text = "App & Website Blocking",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (usageAccessGranted) {
                        "Usage Access is already granted on this device. You can review or revoke it anytime in Android Settings."
                    } else {
                        "Android Usage Access lets WILLGUARD check foreground app usage locally for voluntary accountability check-ins. No usage data leaves your device."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Important: Display Over Apps overlay pausing and automatic website blocking are not included in this build. For network-level domain filtering, use Private DNS below or optional local DNS Shield inside Protect.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("onboarding_blocking_dialog_confirm")
            ) {
                Text(
                    text = "Open Usage Access",
                    color = WillguardHomeTokens.IceBlue
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("onboarding_blocking_dialog_dismiss")
            ) {
                Text(
                    text = "Not now",
                    color = WillguardHomeTokens.TextSecondary
                )
            }
        }
    )
}

@Composable
internal fun PrivateDnsSetupExplanationDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WillguardHomeTokens.HomeSurface2,
        titleContentColor = WillguardHomeTokens.TextPrimary,
        textContentColor = WillguardHomeTokens.TextSecondary,
        title = {
            Text(
                text = "Configure Android Private DNS",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "In Android Settings, navigate to Network & Internet → Private DNS, choose Private DNS provider hostname, and enter a trusted family-safe DNS-over-TLS provider hostname.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "No background VPN is required. WILLGUARD cannot change network settings silently, and some Android versions hide the active hostname from apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WillguardHomeTokens.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("onboarding_dns_dialog_confirm")
            ) {
                Text(
                    text = "Open DNS Settings",
                    color = WillguardHomeTokens.IceBlue
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("onboarding_dns_dialog_dismiss")
            ) {
                Text(
                    text = "Not now",
                    color = WillguardHomeTokens.TextSecondary
                )
            }
        }
    )
}
