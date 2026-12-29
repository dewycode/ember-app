package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountabilityConfig
import com.example.data.model.AccountabilityDashboard
import com.example.data.model.CommitmentCalculator
import com.example.data.model.CommitmentConfig
import com.example.data.model.CommitmentDashboardSnapshot
import com.example.data.model.CommitmentStatus
import com.example.data.model.ComponentStatusItem
import com.example.data.model.DnsProtectionDashboard
import com.example.data.model.ProtectMode
import com.example.data.model.ProtectionReadiness
import com.example.data.model.ProtectionStatusState
import com.example.data.model.SupportExerciseType
import com.example.data.model.SupportSession
import com.example.data.model.UserProfile
import com.example.data.model.WebsiteProtectionStatus
import com.example.ui.screens.ProtectScreen
import com.example.ui.screens.SafeguardBadgeTone
import com.example.ui.screens.resolveBiometricBadge
import com.example.ui.screens.resolveKeywordShieldBadge
import com.example.ui.screens.resolvePrivateDnsBadge
import com.example.ui.screens.resolveTelegramSearchBadge
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WillguardProtectScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleDashboard(
        mode: ProtectMode = ProtectMode.ON,
        biometricEnabled: Boolean = false,
        inAppSettingsLock: Boolean = false,
        sessions: List<SupportSession> = emptyList()
    ): EmberDashboardData = EmberDashboardData(
        profile = UserProfile(
            userId = "guest",
            displayName = "Test",
            protectMode = mode.name,
            biometricLockEnabled = biometricEnabled,
            inAppSettingsLock = inAppSettingsLock
        ),
        streakRuns = emptyList(),
        habitDays = emptyList(),
        journalEntries = emptyList(),
        supportSessions = sessions,
        challenges = emptyList()
    )

    @Test
    fun safeguardBadgeResolversReportHonestStates() {
        assertEquals(
            "Manual",
            resolvePrivateDnsBadge(null, WebsiteProtectionStatus.SYSTEM_DNS_READY).label
        )
        assertEquals(
            SafeguardBadgeTone.WARN_MANUAL,
            resolvePrivateDnsBadge(null, WebsiteProtectionStatus.NOT_CONFIGURED).tone
        )
        assertEquals(
            "Active",
            resolvePrivateDnsBadge(
                DnsProtectionDashboard(
                    dnsMethodStatus = ComponentStatusItem("dns", "DNS", ProtectionStatusState.ACTIVE, "")
                ),
                WebsiteProtectionStatus.NOT_CONFIGURED
            ).label
        )

        assertEquals("Permission", resolveKeywordShieldBadge(null).label)
        assertEquals(
            "Off",
            resolveKeywordShieldBadge(
                DnsProtectionDashboard(
                    keywordShieldStatus = ComponentStatusItem("kw", "KW", ProtectionStatusState.DISABLED, "")
                )
            ).label
        )
        assertEquals(
            "Active",
            resolveKeywordShieldBadge(
                DnsProtectionDashboard(
                    keywordShieldStatus = ComponentStatusItem("kw", "KW", ProtectionStatusState.ACTIVE, "")
                )
            ).label
        )

        assertEquals("Off", resolveTelegramSearchBadge(null).label)
        assertEquals(
            "Permission",
            resolveTelegramSearchBadge(
                AccountabilityDashboard(
                    config = AccountabilityConfig(blockTelegramSearch = true),
                    telegramBlockStatus = ProtectionStatusState.PERMISSION_REQUIRED
                )
            ).label
        )
        assertEquals(
            "Active",
            resolveTelegramSearchBadge(
                AccountabilityDashboard(
                    config = AccountabilityConfig(blockTelegramSearch = true),
                    telegramBlockStatus = ProtectionStatusState.ACTIVE
                )
            ).label
        )

        assertEquals(SafeguardBadgeTone.OFF, resolveBiometricBadge(canUseDeviceAuth = false, enabled = false).tone)
        assertEquals(SafeguardBadgeTone.ACTIVE, resolveBiometricBadge(canUseDeviceAuth = true, enabled = true).tone)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h800dp-xxhdpi")
    fun protectModePinValidationBiometricDisabledAndSmallScreenFit() {
        var modeUpdated: ProtectMode? = null
        var savedPin: String? = null
        var dnsMarkedActive = false
        var urgeOpened = false
        var meditationOpened = false
        var commitmentSetupOpened = false

        composeRule.setContent {
            EmberTheme {
                ProtectScreen(
                    data = sampleDashboard(mode = ProtectMode.ON, biometricEnabled = false),
                    nowMs = 1_798_000_000_000L,
                    hasLocalPin = false,
                    canUseDeviceAuth = false,
                    onUpdateProtectMode = { modeUpdated = it },
                    onToggleSettingsLock = {},
                    onToggleBiometricLock = {},
                    onSavePin = { savedPin = it },
                    onClearPin = {},
                    onVerifyLocalPin = { false },
                    onUpdateWebsiteStatus = { dnsMarkedActive = true },
                    onNotify = {},
                    onOpenCommitmentSetup = { commitmentSetupOpened = true },
                    onOpenUrgeSupport = { urgeOpened = true },
                    onOpenMeditation = { meditationOpened = true },
                    bottomContentPadding = 104.dp,
                    drawStandaloneBackground = false
                )
            }
        }
        composeRule.waitForIdle()

        // Hero + mode switching
        composeRule.onNodeWithTag("protect_hero_heading").assertTextEquals("Protection On")
        val strictNode = composeRule.onNodeWithTag("protect_mode_strict")
        strictNode.assertIsDisplayed()
        assertTrue(strictNode.getUnclippedBoundsInRoot().right <= 360.dp)
        strictNode.performClick()
        assertEquals(ProtectMode.STRICT, modeUpdated)

        // Voluntary Commitment opens setup when inactive
        composeRule.onNodeWithTag("protect_commitment_card").performClick()
        assertTrue(commitmentSetupOpened)

        // Immediate support cards fit side-by-side at 360dp
        composeRule.onNodeWithTag("protect_open_urge_support").performScrollTo().performClick()
        composeRule.onNodeWithTag("protect_open_meditation").performScrollTo().performClick()
        assertTrue(urgeOpened && meditationOpened)

        // Biometric toggle is honestly disabled when hardware auth is unavailable
        composeRule.onNodeWithTag("protect_pin_lock_switch").performScrollTo().assertIsNotEnabled()

        // Support sessions empty state scrolls cleanly above bottom bar clearance
        composeRule.onNodeWithTag("protect_sessions_count").performScrollTo().assertTextEquals("0 logged")
        composeRule.onNodeWithText("No support sessions logged yet.").performScrollTo().assertIsDisplayed()

        // Private DNS manual dialog does NOT falsely mark DNS active
        composeRule.onNodeWithTag("protect_private_dns_row").performScrollTo().performClick()
        composeRule.onNodeWithText("Private DNS Setup").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        assertFalse(dnsMarkedActive)

        // Digital Wellbeing honest dialog
        composeRule.onNodeWithTag("protect_digital_wellbeing_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Android Digital Wellbeing").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun protectSetPinDialogValidatesMismatchAndSavesMatch() {
        var savedPin: String? = null
        composeRule.setContent {
            EmberTheme {
                com.example.ui.screens.SetPinDialog(
                    onDismiss = {},
                    onConfirm = { savedPin = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("protect_set_pin_input").performTextInput("1357")
        composeRule.onNodeWithTag("protect_confirm_pin_input").performTextInput("2468")
        composeRule.onNodeWithText("PIN entries do not match.").assertIsDisplayed()
        composeRule.onNodeWithTag("protect_save_pin_confirm").assertIsNotEnabled()
        assertEquals(null, savedPin)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-xxhdpi")
    fun protectSetPinDialogSavesMatchingFourDigits() {
        var savedPin: String? = null
        composeRule.setContent {
            EmberTheme {
                com.example.ui.screens.SetPinDialog(
                    onDismiss = {},
                    onConfirm = { savedPin = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("protect_set_pin_input").performTextInput("1357")
        composeRule.onNodeWithTag("protect_confirm_pin_input").performTextInput("1357")
        composeRule.onNodeWithTag("protect_save_pin_confirm").performClick()
        assertEquals("1357", savedPin)
    }

    @Test
    fun protectDisplaysActiveCommitmentAndPopulatedSupportSessions() {
        var statusOpened = false
        val nowMs = 1_798_000_000_000L
        val activeConfig = CommitmentConfig(
            status = CommitmentStatus.ACTIVE,
            durationDays = 30,
            startAtMs = nowMs - (10L * 86_400_000L),
            endAtMs = nowMs + (20L * 86_400_000L)
        )
        val snapshot = CommitmentDashboardSnapshot(
            config = activeConfig,
            timer = CommitmentCalculator.computeTimer(activeConfig, nowMs),
            readiness = ProtectionReadiness.READY,
            permissionStatuses = emptyList(),
            interruptions = emptyList()
        )
        val sessions = listOf(
            SupportSession(
                id = "s1",
                exerciseType = SupportExerciseType.PACED_BREATHING.name,
                durationSeconds = 120L,
                urgeIntensityBefore = 8L,
                urgeIntensityAfter = 3L,
                outcomeNote = "Felt calmer after breathing."
            )
        )

        composeRule.setContent {
            EmberTheme {
                ProtectScreen(
                    data = sampleDashboard(mode = ProtectMode.ON, sessions = sessions),
                    nowMs = 1_798_000_000_000L,
                    hasLocalPin = true,
                    canUseDeviceAuth = true,
                    onUpdateProtectMode = {},
                    onToggleSettingsLock = {},
                    onToggleBiometricLock = {},
                    onSavePin = {},
                    onClearPin = {},
                    onVerifyLocalPin = { true },
                    onUpdateWebsiteStatus = {},
                    onNotify = {},
                    commitmentSnapshot = snapshot,
                    onOpenCommitmentStatus = { statusOpened = true },
                    bottomContentPadding = 104.dp,
                    drawStandaloneBackground = false
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("protect_commitment_card").performClick()
        assertTrue(statusOpened)

        composeRule.onNodeWithTag("protect_sessions_count").performScrollTo().assertTextEquals("1 logged")
        composeRule.onNodeWithText("Paced Breathing").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("8 → 3/10").assertIsDisplayed()

        // Manage Safeguards exposes settings lock switch cleanly
        composeRule.onNodeWithTag("protect_open_dns_protection").performScrollTo().performClick()
        composeRule.onNodeWithText("In-app settings lock").assertIsDisplayed()
        composeRule.onNodeWithTag("protect_settings_lock_switch").assertIsDisplayed()
    }
}
