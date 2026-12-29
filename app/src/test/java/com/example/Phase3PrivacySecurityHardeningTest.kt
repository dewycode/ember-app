package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.LocalBackupManager
import com.example.data.dns.DnsHostnameValidator
import com.example.data.firebase.EmberRepository
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.StaticConnectivityMonitor
import com.example.data.model.EmberCatalog
import com.example.data.model.JournalSection
import com.example.data.model.UserProfile
import com.example.data.security.AppSessionStore
import com.example.data.security.LocalSecurityStore
import com.example.data.security.PinHashUtil
import com.example.data.security.SoftwareAesFieldCipher
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.EmberDashboardData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.File

/**
 * Phase 3 automated privacy & security verification suite.
 *
 * Covers checks verifiable in local JVM/Robolectric without a physical device:
 * - Offline startup and local persistence without network connectivity.
 * - Android Auto Backup & device-to-device transfer exclusion policy.
 * - Cleartext traffic disabled and least-privilege manifest permissions.
 * - Salted PBKDF2 PIN hashing (never stores plaintext PINs; clears on wipe).
 * - Stale backup cache cleanup defense-in-depth.
 * - Upstream DNS IP-literal validation (prevents accidental hostname lookups).
 * - Honest privacy disclosures rendered in Settings -> Data & Privacy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase3PrivacySecurityHardeningTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var database: EmberDatabase
    private lateinit var testScope: CoroutineScope
    private lateinit var tempDir: File
    private lateinit var cipher: SoftwareAesFieldCipher

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "phase3_test_${System.nanoTime()}").apply { mkdirs() }
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        cipher = SoftwareAesFieldCipher()
        database = Room.inMemoryDatabaseBuilder(context, EmberDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
        testScope.cancel()
        tempDir.deleteRecursively()
    }

    @Test
    fun manifestDisablesAutoBackupAndCleartextTraffic() {
        val appInfo = context.packageManager.getApplicationInfo(
            context.packageName,
            PackageManager.GET_META_DATA
        )
        assertEquals(
            "android:allowBackup must be false for local-first WILLGUARD",
            0,
            appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP
        )
        assertEquals(
            "android:usesCleartextTraffic must be false",
            0,
            appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC
        )
    }

    @Test
    fun backupRulesAndDataExtractionRulesExcludeAllDomains() {
        val requiredDomains = setOf("root", "file", "database", "sharedpref", "external")

        // API 24-30 full-backup-content rules
        val fullBackupExcludes = mutableSetOf<String>()
        context.resources.getXml(R.xml.backup_rules).use { parser ->
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "exclude") {
                    val domain = parser.getAttributeValue(null, "domain")
                    val path = parser.getAttributeValue(null, "path")
                    if (domain != null && path == ".") {
                        fullBackupExcludes.add(domain)
                    }
                }
                event = parser.next()
            }
        }
        assertEquals(
            "backup_rules.xml must exclude every backup domain",
            requiredDomains,
            fullBackupExcludes
        )

        // API 31+ data-extraction-rules (both cloud-backup AND device-transfer)
        val cloudExcludes = mutableSetOf<String>()
        val transferExcludes = mutableSetOf<String>()
        var currentSection: String? = null
        var cloudDisableIfNoEncryption: String? = null

        context.resources.getXml(R.xml.data_extraction_rules).use { parser ->
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "cloud-backup" -> {
                            currentSection = "cloud-backup"
                            cloudDisableIfNoEncryption =
                                parser.getAttributeValue(null, "disableIfNoEncryptionCapabilities")
                        }
                        "device-transfer" -> currentSection = "device-transfer"
                        "exclude" -> {
                            val domain = parser.getAttributeValue(null, "domain")
                            val path = parser.getAttributeValue(null, "path")
                            if (domain != null && path == ".") {
                                if (currentSection == "cloud-backup") cloudExcludes.add(domain)
                                if (currentSection == "device-transfer") transferExcludes.add(domain)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "cloud-backup" || parser.name == "device-transfer") {
                            currentSection = null
                        }
                    }
                }
                event = parser.next()
            }
        }

        assertEquals("true", cloudDisableIfNoEncryption)
        assertEquals(
            "data_extraction_rules.xml <cloud-backup> must exclude every domain",
            requiredDomains,
            cloudExcludes
        )
        assertEquals(
            "data_extraction_rules.xml <device-transfer> must exclude every domain",
            requiredDomains,
            transferExcludes
        )
    }

    @Test
    fun manifestRequestsOnlyJustifiedLeastPrivilegePermissions() {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val declared = packageInfo.requestedPermissions?.toSet().orEmpty()

        // Explicitly confirm unused VIBRATE and prohibited/broad permissions are absent.
        val disallowed = setOf(
            "android.permission.VIBRATE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_MEDIA_VIDEO",
            "android.permission.READ_CONTACTS",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.READ_SMS",
            "android.permission.QUERY_ALL_PACKAGES"
        )
        val foundDisallowed = declared.intersect(disallowed)
        assertTrue(
            "Disallowed or unused permissions found in manifest: $foundDisallowed",
            foundDisallowed.isEmpty()
        )

        // INTERNET remains solely for optional user-initiated EmberDnsVpnService.
        assertTrue(declared.contains("android.permission.INTERNET"))
        assertTrue(declared.contains("android.permission.ACCESS_NETWORK_STATE"))
        assertTrue(declared.contains("android.permission.POST_NOTIFICATIONS"))
        assertTrue(declared.contains("android.permission.FOREGROUND_SERVICE"))
    }

    @Test
    fun offlineRepositoryPersistsEncryptedJournalLocallyWithoutNetwork() = runBlocking {
        val offlineMonitor = StaticConnectivityMonitor(initialOnline = false)
        assertFalse(offlineMonitor.isOnline.value)

        val secStore = LocalSecurityStore(
            PreferenceDataStoreFactory.create(scope = testScope) {
                File(tempDir, "offline_sec.preferences_pb")
            }
        )
        val sessionStore = AppSessionStore(
            PreferenceDataStoreFactory.create(scope = testScope) {
                File(tempDir, "offline_session.preferences_pb")
            }
        )

        val repo = EmberRepository(
            localDb = database,
            cipher = cipher,
            localSecurityStore = secStore,
            sessionStore = sessionStore,
            connectivityMonitor = offlineMonitor
        )
        repo.initializeSession(ownerKey = GUEST_OWNER_KEY).getOrThrow()

        val entryTitle = "Offline Reflection"
        val entryBody = "Strictly local encrypted note."
        repo.saveJournalEntry(
            ownerKey = GUEST_OWNER_KEY,
            existingId = null,
            section = JournalSection.JOURNAL,
            title = entryTitle,
            body = entryBody,
            mood = "Calm",
            scheduledDateKey = "",
            dueTimeLabel = "",
            reminderMinutesBefore = 0L,
            existingUnlockedIds = emptyList()
        ).getOrThrow()

        val rawRows = database.journalDao().getAllForOwner(GUEST_OWNER_KEY)
        assertEquals(1, rawRows.size)
        // Stored columns must be encrypted, never plaintext.
        assertTrue(rawRows.first().title.startsWith(SoftwareAesFieldCipher.PREFIX_SW_V1))
        assertTrue(rawRows.first().body.startsWith(SoftwareAesFieldCipher.PREFIX_SW_V1))
        assertFalse(rawRows.first().title.contains(entryTitle))
        assertFalse(rawRows.first().body.contains(entryBody))

        val snapshot = repo.observeDashboard(GUEST_OWNER_KEY).first()
        assertEquals(1, snapshot?.journalEntries?.size)
        assertEquals(entryTitle, snapshot?.journalEntries?.first()?.title)
        assertEquals(entryBody, snapshot?.journalEntries?.first()?.body)
    }

    @Test
    fun pinSecurityUsesSaltedPbkdf2AndNeverStoresPlaintext() = runBlocking {
        val hashA = PinHashUtil.hashPin("4829", iterations = 10_000)
        val hashB = PinHashUtil.hashPin("4829", iterations = 10_000)

        assertNotEquals("Each PIN hash must use a unique random salt", hashA, hashB)
        assertFalse(hashA.contains("4829"))
        assertTrue(hashA.startsWith("pbkdf2_sha256$") || hashA.startsWith("pbkdf2_sha1$"))
        assertTrue(PinHashUtil.verifyPin("4829", hashA))
        assertFalse(PinHashUtil.verifyPin("4820", hashA))
        assertFalse(PinHashUtil.verifyPin("4829", "4829"))

        val pinFile = File(tempDir, "security.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = testScope) { pinFile }
        val store = LocalSecurityStore(dataStore)

        store.savePin(GUEST_OWNER_KEY, "7391")
        assertTrue(store.hasLocalPin(GUEST_OWNER_KEY))
        assertTrue(store.verifyPin(GUEST_OWNER_KEY, "7391"))
        assertFalse(store.verifyPin(GUEST_OWNER_KEY, "1111"))

        val rawBytes = pinFile.readText(Charsets.ISO_8859_1)
        assertFalse("DataStore file must not contain plaintext PIN", rawBytes.contains("7391"))

        store.clearAll()
        assertFalse(store.hasLocalPin(GUEST_OWNER_KEY))
    }

    @Test
    fun dnsUpstreamValidationAcceptsOnlyIpLiterals() {
        assertTrue(DnsHostnameValidator.isValidIpv4("1.1.1.3"))
        assertTrue(DnsHostnameValidator.isValidIpv6("2606:4700:4700::1113"))
        assertFalse(DnsHostnameValidator.isValidIpv4("family.cloudflare-dns.com"))
        assertFalse(DnsHostnameValidator.isValidIpv6("family.cloudflare-dns.com"))
        assertFalse(DnsHostnameValidator.isValidIpv4("999.1.1.1"))
    }

    @Test
    fun clearTempBackupCacheFilesRemovesOnlyStaleBackupFiles() {
        val staleBackup = File(context.cacheDir, "temp_export.wgb").apply { writeText("stale") }
        val staleNamed = File(context.cacheDir, "old_backup_draft.tmp").apply { writeText("stale") }
        val unrelated = File(context.cacheDir, "unrelated_ui_asset.bin").apply { writeText("keep") }
        try {
            LocalBackupManager.clearTempBackupCacheFiles(context)
            assertFalse("Stale .wgb file must be removed", staleBackup.exists())
            assertFalse("Stale backup temp file must be removed", staleNamed.exists())
            assertTrue("Unrelated cache file must remain untouched", unrelated.exists())
        } finally {
            staleBackup.delete()
            staleNamed.delete()
            unrelated.delete()
        }
    }

    @Test
    fun settingsDataAndPrivacyCardShowsHonestDisclosures() {
        val sampleData = EmberDashboardData(
            profile = UserProfile(
                userId = GUEST_OWNER_KEY,
                displayName = "Alex",
                onboardingCompleted = true
            ),
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList(),
            isGuest = true
        )

        composeTestRule.setContent {
            EmberTheme {
                SettingsScreen(
                    data = sampleData,
                    onBack = {},
                    onUpdatePreferences = { _, _ -> },
                    onRequestResetStreak = {},
                    lastBackupInfo = null,
                    onExportBackup = {},
                    onRestoreBackup = {},
                    onDeleteLocalData = {},
                    onSignOut = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("settings_privacy_disclosures")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("What leaves this device").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manual encrypted backups").assertIsDisplayed()
        composeTestRule.onNodeWithText("Excluded from backups").assertIsDisplayed()
        composeTestRule.onNodeWithText("How to restore").assertIsDisplayed()
        composeTestRule.onNodeWithText("Uninstall & Delete All Local Data").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Local DNS Shield VPN",
            substring = true
        ).assertIsDisplayed()
    }
}
