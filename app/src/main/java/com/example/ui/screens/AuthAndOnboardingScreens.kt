package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.commitment.ProtectionSettingsIntents
import com.example.data.dns.PrivateDnsIntents
import com.example.data.model.ProtectionPermissionType
import com.example.data.onboarding.AndroidOnboardingProtectionChecker
import com.example.data.onboarding.OnboardingBlockingState
import com.example.data.onboarding.OnboardingPreferencesStore
import com.example.data.onboarding.OnboardingPrivateDnsState
import com.example.data.onboarding.OnboardingProtectionChecker
import com.example.data.onboarding.OnboardingProtectionSnapshot
import com.example.ui.components.WillguardLockup
import com.example.ui.theme.EmberTheme

enum class OnboardingStep(val index: Int) {
    WELCOME(0),
    DISCOVER(1),
    COMMITMENT(2),
    PROTECTION_SETUP(3),
    READY(4);

    companion object {
        fun fromIndex(index: Int): OnboardingStep =
            entries.firstOrNull { it.index == index } ?: WELCOME
    }
}

/**
 * Five-screen local-first WILLGUARD onboarding flow aligned closely to the approved
 * "WILLGUARD — FINAL ONBOARDING FLOW" visual reference image.
 *
 * Layout hierarchy mirrors all 5 reference frames:
 * - Deeper Harbor Blue / Midnight Navy upper atmosphere fading smoothly to Obsidian (#06090F)
 * - Clean single-row top progress bar (white active segments) + optional right-aligned Skip
 * - Left-aligned typography and compact Harbor Blue primary buttons across all 5 screens
 * - Borderless centered secondary links below primary button ("Back", "Skip this step", "Skip for now")
 */
@Composable
fun OnboardingScreen(
    initialIntention: String = "",
    initialStartingFocus: String = "",
    initialStep: Int = 0,
    isRevisit: Boolean = false,
    isSaving: Boolean = false,
    reducedMotion: Boolean = false,
    privateDnsConfirmedAtMs: Long = 0L,
    protectionChecker: OnboardingProtectionChecker? = null,
    onStepChanged: (Int) -> Unit = {},
    onSaveIntention: (intention: String, startingFocus: String) -> Unit = { _, _ -> },
    onOpenUsageAccessSettings: (() -> Unit)? = null,
    onOpenPrivateDnsSettings: (() -> Unit)? = null,
    onPrivateDnsSetupOpened: () -> Unit = {},
    onComplete: (skipped: Boolean, intention: String, startingFocus: String) -> Unit,
    onDismissRevisit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveChecker = remember(context, protectionChecker) {
        protectionChecker ?: AndroidOnboardingProtectionChecker(context)
    }

    var stepIndex by rememberSaveable {
        mutableIntStateOf(if (isRevisit) 0 else initialStep.coerceIn(0, OnboardingStep.READY.index))
    }
    var intentionInput by rememberSaveable { mutableStateOf(initialIntention) }
    var selectedFocus by rememberSaveable { mutableStateOf(initialStartingFocus) }
    var protectionStatus by remember {
        mutableStateOf(effectiveChecker.check(privateDnsConfirmedAtMs))
    }
    var showBlockingDialog by rememberSaveable { mutableStateOf(false) }
    var showDnsDialog by rememberSaveable { mutableStateOf(false) }

    val currentStep = OnboardingStep.fromIndex(stepIndex)

    LaunchedEffect(stepIndex) {
        if (!isRevisit) {
            onStepChanged(stepIndex)
        }
        if (currentStep == OnboardingStep.PROTECTION_SETUP) {
            protectionStatus = effectiveChecker.check(privateDnsConfirmedAtMs)
        }
    }

    LaunchedEffect(privateDnsConfirmedAtMs) {
        protectionStatus = effectiveChecker.check(privateDnsConfirmedAtMs)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, effectiveChecker, privateDnsConfirmedAtMs) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                protectionStatus = effectiveChecker.check(privateDnsConfirmedAtMs)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val goBack: () -> Unit = {
        if (stepIndex > 0) {
            stepIndex -= 1
        } else if (isRevisit) {
            onDismissRevisit()
        }
    }

    val handleSkip: () -> Unit = {
        if (isRevisit) {
            onDismissRevisit()
        } else {
            onComplete(true, intentionInput.trim(), selectedFocus.trim())
        }
    }

    BackHandler(enabled = stepIndex > 0 || isRevisit) {
        goBack()
    }

    OnboardingAtmosphereBackground(
        modifier = modifier
            .fillMaxSize()
            .testTag("onboarding_root")
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            val minViewportHeight = maxHeight
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = minViewportHeight)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OnboardingTopBar(
                        currentStep = stepIndex,
                        totalSteps = OnboardingStep.entries.size,
                        showSkip = currentStep != OnboardingStep.READY,
                        enabled = !isSaving,
                        onSkip = handleSkip
                    )

                    if (currentStep != OnboardingStep.WELCOME) {
                        Spacer(modifier = Modifier.height(44.dp))
                        AnimatedContent(
                            targetState = currentStep,
                            transitionSpec = {
                                if (reducedMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    val forward = targetState.index >= initialState.index
                                    val offsetSign = if (forward) 1 else -1
                                    (fadeIn(tween(200)) + slideInHorizontally(tween(200)) { width -> offsetSign * width / 10 })
                                        .togetherWith(
                                            fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { width -> -offsetSign * width / 10 }
                                        )
                                }
                            },
                            label = "onboarding_step_content",
                            modifier = Modifier.fillMaxWidth()
                        ) { step ->
                            when (step) {
                                OnboardingStep.WELCOME -> Unit
                                OnboardingStep.DISCOVER -> DiscoverStepContent()
                                OnboardingStep.COMMITMENT -> CommitmentStepContent(
                                    intentionInput = intentionInput,
                                    onIntentionChange = {
                                        if (it.length <= OnboardingPreferencesStore.MAX_INTENTION_LENGTH) {
                                            intentionInput = it
                                        }
                                    }
                                )
                                OnboardingStep.PROTECTION_SETUP -> ProtectionSetupStepContent(
                                    snapshot = protectionStatus,
                                    onSetupBlocking = { showBlockingDialog = true },
                                    onSetupPrivateDns = { showDnsDialog = true }
                                )
                                OnboardingStep.READY -> ReadyStepContent()
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (currentStep == OnboardingStep.WELCOME) 48.dp else 24.dp)
                ) {
                    if (currentStep == OnboardingStep.WELCOME) {
                        WelcomeStepContent()
                        Spacer(modifier = Modifier.height(22.dp))
                    }

                    OnboardingBottomActions(
                        currentStep = currentStep,
                        isSaving = isSaving,
                        onPrimaryClick = {
                            when (currentStep) {
                                OnboardingStep.WELCOME -> stepIndex = OnboardingStep.DISCOVER.index
                                OnboardingStep.DISCOVER -> stepIndex = OnboardingStep.COMMITMENT.index
                                OnboardingStep.COMMITMENT -> {
                                    onSaveIntention(intentionInput.trim(), selectedFocus.trim())
                                    stepIndex = OnboardingStep.PROTECTION_SETUP.index
                                }
                                OnboardingStep.PROTECTION_SETUP -> stepIndex = OnboardingStep.READY.index
                                OnboardingStep.READY -> onComplete(
                                    false,
                                    intentionInput.trim(),
                                    selectedFocus.trim()
                                )
                            }
                        },
                        onSecondaryClick = {
                            when (currentStep) {
                                OnboardingStep.DISCOVER -> goBack()
                                OnboardingStep.COMMITMENT -> {
                                    intentionInput = ""
                                    selectedFocus = ""
                                    stepIndex = OnboardingStep.PROTECTION_SETUP.index
                                }
                                OnboardingStep.PROTECTION_SETUP -> stepIndex = OnboardingStep.READY.index
                                else -> Unit
                            }
                        }
                    )
                }
            }
        }
    }

    if (showBlockingDialog) {
        BlockingSetupExplanationDialog(
            usageAccessGranted = protectionStatus.blocking.usageAccessGranted,
            onOpenSettings = {
                showBlockingDialog = false
                if (onOpenUsageAccessSettings != null) {
                    onOpenUsageAccessSettings()
                } else {
                    ProtectionSettingsIntents.openPermissionSettings(
                        context,
                        ProtectionPermissionType.USAGE_ACCESS
                    )
                }
                protectionStatus = effectiveChecker.check(privateDnsConfirmedAtMs)
            },
            onDismiss = { showBlockingDialog = false }
        )
    }

    if (showDnsDialog) {
        PrivateDnsSetupExplanationDialog(
            onOpenSettings = {
                showDnsDialog = false
                onPrivateDnsSetupOpened()
                if (onOpenPrivateDnsSettings != null) {
                    onOpenPrivateDnsSettings()
                } else {
                    PrivateDnsIntents.openPrivateDnsSettings(context)
                }
                protectionStatus = effectiveChecker.check(privateDnsConfirmedAtMs)
            },
            onDismiss = { showDnsDialog = false }
        )
    }
}

@Composable
private fun WelcomeStepContent() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        WillguardLockup(
            symbolHeight = 14.dp,
            wordmarkSize = 13.sp,
            darkVariant = false
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Take control\nof your choices.",
            fontFamily = OnboardingInterFont,
            fontSize = 31.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.025).em,
            color = OnboardingRefTokens.Heading,
            textAlign = TextAlign.Start
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "A local-first space for digital boundaries,\nawareness, and steady progress.",
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            lineHeight = 19.5.sp,
            fontWeight = FontWeight.Normal,
            color = OnboardingRefTokens.Body,
            textAlign = TextAlign.Start
        )
    }
}

@Composable
private fun DiscoverStepContent() {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnboardingSectionLabel(text = "HOW IT WORKS")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Three pillars of\nquiet strength.",
            fontFamily = OnboardingInterFont,
            fontSize = 27.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            color = OnboardingRefTokens.Heading
        )
        Spacer(modifier = Modifier.height(16.dp))
        OnboardingPillarRow(
            icon = Icons.Outlined.Shield,
            title = "Protect",
            description = "Create boundaries around digital distractions.",
            showDivider = true
        )
        OnboardingPillarRow(
            icon = Icons.Outlined.Explore,
            title = "Strengthen",
            description = "Develop awareness and self-regulation.",
            showDivider = true
        )
        OnboardingPillarRow(
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            title = "Progress",
            description = "Build consistency and reflect on your journey.",
            showDivider = true
        )
    }
}

@Composable
private fun CommitmentStepContent(
    intentionInput: String,
    onIntentionChange: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnboardingSectionLabel(text = "YOUR COMMITMENT")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Start with a clear\nintention.",
            fontFamily = OnboardingInterFont,
            fontSize = 27.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            color = OnboardingRefTokens.Heading
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Write a brief reminder to return to when things get difficult.",
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = OnboardingRefTokens.Body
        )

        Spacer(modifier = Modifier.height(30.dp))

        Text(
            text = "What would you like to improve?",
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = OnboardingRefTokens.Heading
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = intentionInput,
            onValueChange = onIntentionChange,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = OnboardingInterFont,
                fontSize = 13.sp,
                lineHeight = 18.sp
            ),
            placeholder = {
                Text(
                    "e.g. Stay off late-night feeds and finish evening reading.",
                    fontFamily = OnboardingInterFont,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = OnboardingRefTokens.BodyMuted
                )
            },
            minLines = 4,
            maxLines = 6,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = OnboardingRefTokens.InputBorderFocused,
                unfocusedBorderColor = OnboardingRefTokens.InputBorder,
                focusedContainerColor = OnboardingRefTokens.InputFill,
                unfocusedContainerColor = OnboardingRefTokens.InputFill,
                focusedTextColor = OnboardingRefTokens.Heading,
                unfocusedTextColor = OnboardingRefTokens.Heading,
                cursorColor = OnboardingRefTokens.ProgressActive
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(122.dp)
                .testTag("onboarding_intention_input")
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = OnboardingRefTokens.BodyMuted,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "Optional. Stored only on this device.",
                fontFamily = OnboardingInterFont,
                fontSize = 11.5.sp,
                color = OnboardingRefTokens.BodyMuted
            )
        }
    }
}

@Composable
private fun ProtectionSetupStepContent(
    snapshot: OnboardingProtectionSnapshot,
    onSetupBlocking: () -> Unit,
    onSetupPrivateDns: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OnboardingSectionLabel(text = "VOLUNTARY SETUP")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Protect your digital space.",
            fontFamily = OnboardingInterFont,
            fontSize = 27.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            color = OnboardingRefTokens.Heading
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Configure either feature, both, or neither. You can change these anytime.",
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = OnboardingRefTokens.Body
        )

        Spacer(modifier = Modifier.height(22.dp))

        val blockingTone = if (snapshot.blocking.state == OnboardingBlockingState.USAGE_ACCESS_ONLY) {
            ProtectionPillTone.CONFIGURED_BLUE
        } else {
            ProtectionPillTone.NEUTRAL
        }

        OnboardingProtectionCard(
            icon = Icons.Outlined.Shield,
            title = "App & Website Blocking",
            description = "Pause distracting apps and sites during focus windows.",
            statusLabel = snapshot.blocking.state.statusLabel,
            pillTone = blockingTone,
            detailNote = if (snapshot.blocking.usageAccessGranted) {
                "Usage Access granted. Overlay blocking not included in this build."
            } else {
                "Explains Usage Access before opening Settings. Overlay blocking not included."
            },
            actionLabel = "Set up",
            actionEnabled = true,
            statusTestTag = "onboarding_status_blocking",
            actionTestTag = "onboarding_setup_blocking_button",
            onActionClick = onSetupBlocking
        )

        Spacer(modifier = Modifier.height(12.dp))

        val dnsUnsupported = snapshot.privateDns.state == OnboardingPrivateDnsState.UNSUPPORTED
        val dnsTone = when (snapshot.privateDns.state) {
            OnboardingPrivateDnsState.CONFIGURED,
            OnboardingPrivateDnsState.USER_CONFIRMED -> ProtectionPillTone.CONFIGURED_BLUE
            OnboardingPrivateDnsState.UNSUPPORTED -> ProtectionPillTone.NEUTRAL
            OnboardingPrivateDnsState.NOT_CONFIGURED,
            OnboardingPrivateDnsState.UNABLE_TO_VERIFY -> ProtectionPillTone.MANUAL_AMBER
        }

        OnboardingProtectionCard(
            icon = Icons.Outlined.Language,
            title = "Private DNS",
            description = "Filter unwanted domains at the network level.",
            statusLabel = snapshot.privateDns.state.statusLabel,
            pillTone = dnsTone,
            detailNote = when (snapshot.privateDns.state) {
                OnboardingPrivateDnsState.CONFIGURED -> snapshot.privateDns.detail
                OnboardingPrivateDnsState.USER_CONFIRMED -> "Confirmed by you. Resolver hostname hidden by OS."
                OnboardingPrivateDnsState.UNSUPPORTED -> "Requires Android 9 or newer."
                else -> "Guides you through manual setup in Android Network Settings."
            },
            actionLabel = if (dnsUnsupported) "N/A" else "Set up",
            actionEnabled = !dnsUnsupported,
            statusTestTag = "onboarding_status_dns",
            actionTestTag = "onboarding_setup_dns_button",
            onActionClick = onSetupPrivateDns
        )
    }
}

@Composable
private fun ReadyStepContent() {
    val cardShape = RoundedCornerShape(12.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        OnboardingSectionLabel(text = "READY")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Your journey\nstarts here.",
            fontFamily = OnboardingInterFont,
            fontSize = 27.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.02).em,
            color = OnboardingRefTokens.Heading
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "You don't need a perfect plan. You need a starting point.",
            fontFamily = OnboardingInterFont,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            color = OnboardingRefTokens.Body
        )

        Spacer(modifier = Modifier.height(34.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(OnboardingRefTokens.CardFill)
                .border(width = 1.dp, color = OnboardingRefTokens.CardBorder, shape = cardShape)
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            OnboardingSummaryRow(
                icon = Icons.Outlined.Explore,
                label = "Workspace",
                value = "Today dashboard",
                showDivider = true
            )
            OnboardingSummaryRow(
                icon = Icons.Outlined.VerifiedUser,
                label = "Data privacy",
                value = "Local on device",
                showDivider = true
            )
            OnboardingSummaryRow(
                icon = Icons.Outlined.Tune,
                label = "This intro",
                value = "Revisit in Settings",
                showDivider = false
            )
        }
    }
}

@Composable
private fun OnboardingBottomActions(
    currentStep: OnboardingStep,
    isSaving: Boolean,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when (currentStep) {
            OnboardingStep.WELCOME -> {
                OnboardingPrimaryButton(
                    text = "Get started",
                    enabled = !isSaving,
                    onClick = onPrimaryClick,
                    modifier = Modifier.testTag("onboarding_get_started_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Private on your device. No account required.",
                    fontFamily = OnboardingInterFont,
                    fontSize = 11.sp,
                    color = OnboardingRefTokens.BodyMuted,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            OnboardingStep.DISCOVER -> {
                OnboardingPrimaryButton(
                    text = "Continue",
                    enabled = !isSaving,
                    onClick = onPrimaryClick,
                    modifier = Modifier.testTag("onboarding_continue_button")
                )
                OnboardingSecondaryLink(
                    text = "Back",
                    enabled = !isSaving,
                    onClick = onSecondaryClick,
                    modifier = Modifier.testTag("onboarding_back_button")
                )
            }
            OnboardingStep.COMMITMENT -> {
                OnboardingPrimaryButton(
                    text = "Continue",
                    enabled = !isSaving,
                    onClick = onPrimaryClick,
                    modifier = Modifier.testTag("onboarding_continue_button")
                )
                OnboardingSecondaryLink(
                    text = "Skip this step",
                    enabled = !isSaving,
                    onClick = onSecondaryClick,
                    modifier = Modifier.testTag("onboarding_secondary_cta")
                )
            }
            OnboardingStep.PROTECTION_SETUP -> {
                OnboardingPrimaryButton(
                    text = "Continue",
                    enabled = !isSaving,
                    onClick = onPrimaryClick,
                    modifier = Modifier.testTag("onboarding_continue_button")
                )
                OnboardingSecondaryLink(
                    text = "Skip for now",
                    enabled = !isSaving,
                    onClick = onSecondaryClick,
                    modifier = Modifier.testTag("onboarding_secondary_cta")
                )
            }
            OnboardingStep.READY -> {
                OnboardingPrimaryButton(
                    text = if (isSaving) "Opening..." else "Enter WILLGUARD",
                    enabled = !isSaving,
                    onClick = onPrimaryClick,
                    modifier = Modifier.testTag("onboarding_enter_button")
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingWelcomePreview() {
    EmberTheme(darkTheme = true) {
        OnboardingScreen(
            isSaving = false,
            onComplete = { _, _, _ -> }
        )
    }
}
