package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.firebase.FirebaseRuntimeConfig
import com.example.data.firebase.GoogleSignInButton
import com.example.data.firebase.attemptAutoSignIn
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.components.WillguardLockup
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.HarborSteelTheme
import com.example.ui.theme.TodayAtmosphereBackground
import com.example.ui.theme.WillguardDesignTokens

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    onContinueAsGuest: () -> Unit,
    hasExistingGuestData: Boolean = false,
    attemptSilentSignIn: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val googleSignInAvailable = remember(context) {
        FirebaseRuntimeConfig.isGoogleSignInAvailable(context)
    }
    val credentialManager = remember(context, googleSignInAvailable) {
        if (googleSignInAvailable) runCatching { CredentialManager.create(context) }.getOrNull() else null
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(attemptSilentSignIn, googleSignInAvailable) {
        if (attemptSilentSignIn && googleSignInAvailable && credentialManager != null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val isDark = HarborSteelTheme.isDark
    val authBody: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WillguardLockup(
                    symbolHeight = 28.dp,
                    wordmarkSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp),
                    darkVariant = !isDark
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = WillguardDesignTokens.BRAND_ESSENCE,
                    style = MaterialTheme.typography.labelLarge,
                    color = EmberColors.PrimaryBright
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = WillguardDesignTokens.BRAND_TAGLINE,
                    style = MaterialTheme.typography.headlineMedium,
                    color = EmberColors.PrimaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "A private digital-wellness sanctuary for rebuilding focus, tracking steady habits, and navigating urges without noise.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.SecondaryText,
                    textAlign = TextAlign.Center
                )

            Spacer(modifier = Modifier.height(28.dp))

            EmberCard(
                containerColor = EmberColors.Card,
                contentPadding = PaddingValues(18.dp)
            ) {
                AuthHighlightRow(
                    icon = Icons.AutoMirrored.Outlined.TrendingUp,
                    title = "Measured Progress",
                    subtitle = "Live streak timer, 24-hour milestones, and honest history."
                )
                Spacer(modifier = Modifier.height(14.dp))
                AuthHighlightRow(
                    icon = Icons.Outlined.Psychology,
                    title = "Cognitive Urge Support",
                    subtitle = "7 grounded exercises to interrupt impulse loops in under 2 minutes."
                )
                Spacer(modifier = Modifier.height(14.dp))
                AuthHighlightRow(
                    icon = Icons.Outlined.Lock,
                    title = "Local-First Privacy",
                    subtitle = "Use offline on this device as a Guest, or connect a Google account anytime to sync across devices."
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (googleSignInAvailable) {
                GoogleSignInButton(
                    label = "Continue with Google",
                    onAuthSuccess = {
                        errorMessage = null
                        onAuthSuccess()
                    },
                    onAuthError = { msg -> errorMessage = msg }
                )

                Spacer(modifier = Modifier.height(12.dp))

                EmberSecondaryButton(
                    text = if (hasExistingGuestData) "Resume Guest Mode" else "Continue as Guest",
                    onClick = onContinueAsGuest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("continue_as_guest_button")
                )
            } else {
                EmberPrimaryButton(
                    text = if (hasExistingGuestData) "Resume Guest Mode" else "Continue as Guest",
                    onClick = onContinueAsGuest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("continue_as_guest_button")
                )

                Spacer(modifier = Modifier.height(12.dp))

                GoogleSignInButton(
                    label = "Continue with Google",
                    onAuthSuccess = {
                        errorMessage = null
                        onAuthSuccess()
                    },
                    onAuthError = { msg -> errorMessage = msg }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = if (googleSignInAvailable) {
                    "Guest Mode stores all records on this device only (with encrypted private notes) and is not backed up to the cloud unless you connect a Google account later."
                } else {
                    "This build runs locally in Guest Mode with all records stored on this device (encrypted private notes). Google Sign-In and cloud sync are not configured in this build."
                },
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.MutedText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            )

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.CoralContainer,
                    border = BorderStroke(1.dp, EmberColors.DangerCoral.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.DangerText,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
    }

    if (isDark) {
        TodayAtmosphereBackground(modifier = modifier.fillMaxSize()) {
            authBody()
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(EmberColors.Background)
        ) {
            authBody()
        }
    }
}

@Composable
private fun AuthHighlightRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(EmberColors.ElevatedCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = EmberColors.Primary,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = EmberColors.PrimaryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = EmberColors.SecondaryText
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    initialDisplayName: String,
    isSaving: Boolean,
    onComplete: (startStreakNow: Boolean, displayName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var step by remember { mutableIntStateOf(0) }
    var nameInput by remember { mutableStateOf(initialDisplayName) }

    BackHandler(enabled = step > 0) {
        step -= 1
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .windowInsetsPadding(WindowInsets.systemBars)
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WillguardLockup(
                    symbolHeight = 18.dp,
                    wordmarkSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp),
                    darkVariant = !HarborSteelTheme.isDark
                )
                TextButton(
                    onClick = { onComplete(false, nameInput.trim()) },
                    enabled = !isSaving,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = "Skip",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmberColors.SecondaryText
                    )
                }
            }

            Column(modifier = Modifier.padding(vertical = 24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { index ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (index <= step) EmberColors.Primary else EmberColors.ElevatedCard
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))

                when (step) {
                    0 -> {
                        Text(
                            text = "Steady self-control, built quietly.",
                            style = MaterialTheme.typography.displayMedium,
                            color = EmberColors.PrimaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "WILLGUARD replaces harsh alarms and shame-driven streaks with calm daily structure, private reflection, and rapid attention-reset tools.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        EmberCard {
                            AuthHighlightRow(
                                icon = Icons.Outlined.Shield,
                                title = "Honest Safeguards",
                                subtitle = "Configure Off, On, or Strict friction and review what is active on your device."
                            )
                        }
                    }
                    1 -> {
                        Text(
                            text = "How should WILLGUARD greet you?",
                            style = MaterialTheme.typography.displayMedium,
                            color = EmberColors.PrimaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Choose the name shown on your Today dashboard. Everything in your journal and progress log remains private.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { if (it.length <= 40) nameInput = it },
                            label = { Text("First name or alias") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = EmberColors.FocusRing,
                                unfocusedBorderColor = EmberColors.ControlBorder,
                                focusedTextColor = EmberColors.PrimaryText,
                                unfocusedTextColor = EmberColors.PrimaryText,
                                focusedLabelColor = EmberColors.PrimaryBright,
                                unfocusedLabelColor = EmberColors.SecondaryText
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("onboarding_name_input")
                        )
                    }
                    else -> {
                        Text(
                            text = "Begin when you are ready.",
                            style = MaterialTheme.typography.displayMedium,
                            color = EmberColors.PrimaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "You can start your live streak clock right now, or enter your dashboard first and begin whenever you choose.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = EmberColors.SecondaryText
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        EmberCard(containerColor = EmberColors.ElevatedCard) {
                            Text(
                                text = "Three daily anchors await:",
                                style = MaterialTheme.typography.titleSmall,
                                color = EmberColors.PrimaryBright
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Exercise • Learning • Mindfulness",
                                style = MaterialTheme.typography.bodyMedium,
                                color = EmberColors.PrimaryText
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step < 2) {
                    EmberPrimaryButton(
                        text = "Continue",
                        onClick = { step += 1 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_continue_button")
                    )
                } else {
                    EmberPrimaryButton(
                        text = if (isSaving) "Preparing..." else "Start Streak & Enter WILLGUARD",
                        enabled = !isSaving,
                        onClick = { onComplete(true, nameInput.trim()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_start_button")
                    )
                    EmberSecondaryButton(
                        text = "Explore Dashboard First",
                        enabled = !isSaving,
                        onClick = { onComplete(false, nameInput.trim()) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_explore_button")
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingPreview() {
    EmberTheme {
        OnboardingScreen(
            initialDisplayName = "Morgan",
            isSaving = false,
            onComplete = { _, _ -> }
        )
    }
}
