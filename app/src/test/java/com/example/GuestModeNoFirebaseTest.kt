package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.FirebaseRuntimeConfig
import com.example.data.firebase.UnavailableEmberCloudGateway
import com.example.data.model.UserProfile
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.EmberTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GuestModeNoFirebaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun missingFirebaseConfigDoesNotCrashRuntimeChecks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // In unit tests without Google Services initialization, these must return safely without throwing.
        val webClientId = FirebaseRuntimeConfig.getWebClientIdOrNull(context)
        val available = FirebaseRuntimeConfig.isGoogleSignInAvailable(context)
        if (webClientId == null) {
            assertFalse(available)
        }
        assertNull(UnavailableEmberCloudGateway.currentUserId())
    }

    @Test
    fun unavailableCloudGatewayReturnsEmptyReadsAndFailsExplicitlyOnWrites() = runTest {
        val batch = UnavailableEmberCloudGateway.observeProfile("guest").first()
        assertTrue(batch.items.isEmpty())
        assertTrue(batch.isFromCache)
        assertFalse(batch.hasPendingWrites)

        val snapshot = UnavailableEmberCloudGateway.fetchCloudSnapshot("guest")
        assertFalse(snapshot.hasMeaningfulData)
        assertFalse(UnavailableEmberCloudGateway.ensureProfileCleanAndCheckLegacyPin("guest", ""))

        val writeFailed = try {
            UnavailableEmberCloudGateway.upsertProfile("uid", UserProfile(), 1L)
            false
        } catch (e: IllegalStateException) {
            e.message?.contains("Firebase is not configured") == true
        }
        assertTrue(writeFailed)
    }

    @Test
    fun authScreenAllowsGuestModeWithoutFirebase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val isGoogleAvailable = FirebaseRuntimeConfig.isGoogleSignInAvailable(context)
        var guestClicks = 0

        composeRule.setContent {
            EmberTheme {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueAsGuest = { guestClicks++ },
                    hasExistingGuestData = false,
                    attemptSilentSignIn = true
                )
            }
        }
        composeRule.waitForIdle()

        val guestButton = composeRule.onNodeWithTag("continue_as_guest_button")
        guestButton.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(1, guestClicks)

        val googleButton = composeRule.onNodeWithTag("google_sign_in_button")
        googleButton.performScrollTo().assertIsDisplayed()
        if (!isGoogleAvailable) {
            googleButton.assertIsNotEnabled()
            composeRule.onNodeWithText("Google Sign-In unavailable").assertIsDisplayed()
        }
    }
}
