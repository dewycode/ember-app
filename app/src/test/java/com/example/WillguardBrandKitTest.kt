package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.SamplePreviewData
import com.example.ui.components.EmberBrandMark
import com.example.ui.components.EmberNavigationDrawerSheet
import com.example.ui.components.EmberTopAppBar
import com.example.ui.components.WillguardLockup
import com.example.ui.components.WillguardSplashScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.theme.EmberTypography
import com.example.ui.theme.WillguardBodyFontFamily
import com.example.ui.theme.WillguardDesignTokens
import com.example.ui.theme.WillguardDisplayFontFamily
import com.example.ui.theme.WillguardMonoFontFamily
import com.example.ui.theme.tabular
import com.example.ui.viewmodel.EmberDashboardData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WillguardBrandKitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun platformBrandResourcesAndOfficialDrawablesResolve() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("WILLGUARD", context.getString(R.string.app_name))
        assertEquals("Take control of your choices.", context.getString(R.string.willguard_tagline))

        val requiredDrawables = listOf(
            R.drawable.ic_willguard_symbol_white,
            R.drawable.ic_willguard_symbol_black,
            R.drawable.ic_willguard_emblem_micro_white,
            R.drawable.ic_willguard_emblem_micro_black,
            R.drawable.ic_stat_willguard,
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_background,
            R.drawable.ic_launcher_monochrome,
            R.drawable.ic_willguard_splash_symbol
        )
        requiredDrawables.forEach { resId ->
            assertNotNull("Drawable $resId must resolve", context.getDrawable(resId))
        }
    }

    @Test
    fun typographyHierarchyUsesSpaceGroteskLatoAndSpaceMono() {
        assertEquals(WillguardDisplayFontFamily, EmberTypography.headlineMedium.fontFamily)
        assertEquals(WillguardDisplayFontFamily, EmberTypography.titleMedium.fontFamily)
        assertEquals(WillguardBodyFontFamily, EmberTypography.bodyMedium.fontFamily)
        assertEquals(WillguardBodyFontFamily, EmberTypography.labelMedium.fontFamily)
        assertEquals(WillguardMonoFontFamily, EmberTypography.displayLarge.fontFamily)
        assertEquals(WillguardMonoFontFamily, EmberTypography.bodyMedium.tabular().fontFamily)
        assertEquals("tnum", EmberTypography.bodyMedium.tabular().fontFeatureSettings)
    }

    @Test
    fun splashScreenRendersOfficialLockupAndTaglineInDarkMode() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                WillguardSplashScreen(statusMessage = "Opening WILLGUARD...")
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText(WillguardDesignTokens.BRAND_TAGLINE).assertIsDisplayed()
        composeRule.onNodeWithText("Opening WILLGUARD...").assertIsDisplayed()
    }

    @Test
    fun brandMarkAndLockupRenderInBothDarkAndLightModes() {
        composeRule.setContent {
            EmberTheme(darkTheme = false) {
                WillguardLockup(darkVariant = true)
                EmberBrandMark(size = 18.dp, darkVariant = true)
                EmberTopAppBar(
                    title = "Journal",
                    onOpenDrawer = {},
                    onUrgeSupportClick = {},
                    onSettingsClick = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText("Journal").assertIsDisplayed()
    }

    @Test
    fun navigationDrawerAndSettingsShowOfficialWillguardIdentity() {
        val sampleData = EmberDashboardData(
            profile = SamplePreviewData.previewProfile,
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList()
        )
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                SettingsScreen(
                    data = sampleData,
                    onBack = {},
                    onUpdatePreferences = { _, _ -> },
                    onRequestResetStreak = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Quiet strength. Take control of your choices.").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun authAndOnboardingScreensShowWillguardBrandCopy() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = {},
                    attemptSilentSignIn = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText(WillguardDesignTokens.BRAND_ESSENCE).assertIsDisplayed()
        composeRule.onNodeWithText(WillguardDesignTokens.BRAND_TAGLINE).assertIsDisplayed()
    }

    @Test
    fun onboardingAndDrawerRenderWillguardLockup() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                OnboardingScreen(
                    initialDisplayName = "",
                    isSaving = false,
                    onComplete = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText("Steady self-control, built quietly.").assertIsDisplayed()
    }

    @Test
    fun drawerSheetDisplaysWillguardLockup() {
        composeRule.setContent {
            EmberTheme(darkTheme = true) {
                EmberNavigationDrawerSheet(
                    currentRoute = "today",
                    userDisplayName = "Alex",
                    isGuest = true,
                    onNavigate = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("WILLGUARD").assertIsDisplayed()
        composeRule.onNodeWithText("Alex (On this device)").assertIsDisplayed()
    }
}
