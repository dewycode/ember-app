package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.biometric.BiometricManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.accountability.AccountabilityNotifier
import com.example.data.backup.BackupMetadataStore
import com.example.data.backup.LocalBackupManager
import com.example.data.firebase.EmberRepository
import com.example.data.journal.JournalReminderNotifier
import com.example.data.journal.JournalReminderTimeParser
import com.example.data.journal.WorkManagerJournalReminderScheduler
import com.example.data.local.EmberDatabase
import com.example.data.local.GUEST_OWNER_KEY
import com.example.data.local.LocalHabitDayEntity
import com.example.data.local.LocalJournalEntryEntity
import com.example.data.local.LocalSyncStatus
import com.example.data.local.StaticConnectivityMonitor
import com.example.data.local.toDomain
import com.example.data.model.HabitType
import com.example.data.model.JournalEntry
import com.example.data.model.JournalSection
import com.example.data.security.AppSessionStore
import com.example.data.security.DecryptionResult
import com.example.data.security.DeviceAuthCapability
import com.example.data.security.DeviceAuthHelper
import com.example.data.security.LocalSecurityStore
import com.example.data.security.LockPolicy
import com.example.data.security.SoftwareAesFieldCipher
import com.example.ui.screens.SafeguardBadgeTone
import com.example.ui.screens.resolveBiometricBadge
import com.example.ui.viewmodel.EmberViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class AuditRemediationTest {

    private lateinit var context: Context
    private lateinit var db: EmberDatabase
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var securityStore: LocalSecurityStore
    private lateinit var sessionStore: AppSessionStore
    private lateinit var backupMetadataStore: BackupMetadataStore
    private lateinit var cipher: SoftwareAesFieldCipher
    private lateinit var tempDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, EmberDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "audit_test_${UUID.randomUUID()}").apply { mkdirs() }
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        securityStore = LocalSecurityStore(
            PreferenceDataStoreFactory.create(scope = dataStoreScope) { File(tempDir, "sec.preferences_pb") }
        )
        sessionStore = AppSessionStore(
            PreferenceDataStoreFactory.create(scope = dataStoreScope) { File(tempDir, "sess.preferences_pb") }
        )
        backupMetadataStore = BackupMetadataStore(
            PreferenceDataStoreFactory.create(scope = dataStoreScope) { File(tempDir, "backup.preferences_pb") }
        )
        cipher = SoftwareAesFieldCipher(ByteArray(32) { (it + 11).toByte() })
        AccountabilityNotifier.resetDedupState()
    }

    @After
    fun tearDown() {
        AccountabilityNotifier.resetDedupState()
        db.close()
        dataStoreScope.cancel()
        tempDir.deleteRecursively()
        Dispatchers.resetMain()
    }

    // --- Priority 1D: AccountabilityNotifier permission check at posting boundary ---

    @Test
    fun accountabilityNotifier_skipsWhenPermissionDeniedAndPostsWhenGranted() {
        val app = context as Application
        val shadowApp = shadowOf(app)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNm = shadowOf(nm)

        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AccountabilityNotifier.notifyTimeDelayReady(context, "req-1", "Protect Mode")
        assertEquals(0, shadowNm.allNotifications.size)

        // Same requestId must still deliver once permission is later granted (dedup not poisoned).
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        AccountabilityNotifier.notifyTimeDelayReady(context, "req-1", "Protect Mode")
        assertEquals(1, shadowNm.allNotifications.size)

        // Repeating the same requestId after a successful post deduplicates.
        AccountabilityNotifier.notifyTimeDelayReady(context, "req-1", "Protect Mode")
        assertEquals(1, shadowNm.allNotifications.size)
    }

    // --- Priority 1A: saveLocalPin does not silently enable biometricLockEnabled ---

    @Test
    fun saveLocalPin_enablesSettingsLockOnlyAndNotBiometricLock() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val repo = EmberRepository(
            localDb = db,
            cipher = cipher,
            localSecurityStore = securityStore,
            sessionStore = sessionStore,
            connectivityMonitor = StaticConnectivityMonitor(false)
        )
        repo.initializeSession(GUEST_OWNER_KEY)

        val vm = EmberViewModel(
            repository = repo,
            localSecurityStore = securityStore,
            currentOwnerKey = GUEST_OWNER_KEY,
            initialDisplayName = ""
        )
        advanceUntilIdle()

        vm.saveLocalPin("4829")
        val savedProfile = kotlinx.coroutines.withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeout(15_000L) {
                while (true) {
                    val p = db.profileDao().getProfile(GUEST_OWNER_KEY)
                    if (p != null && p.inAppSettingsLock && securityStore.hasLocalPin(GUEST_OWNER_KEY)) {
                        break
                    }
                    advanceUntilIdle()
                    kotlinx.coroutines.delay(25L)
                }
                db.profileDao().getProfile(GUEST_OWNER_KEY)!!
            }
        }
        assertTrue(savedProfile.inAppSettingsLock)
        assertFalse(savedProfile.biometricLockEnabled)
        assertTrue(securityStore.hasLocalPin(GUEST_OWNER_KEY))
        assertTrue(securityStore.verifyPin(GUEST_OWNER_KEY, "4829"))
        assertTrue(
            LockPolicy.hasActiveLock(
                inAppSettingsLock = savedProfile.inAppSettingsLock,
                biometricLockEnabled = savedProfile.biometricLockEnabled,
                hasLocalPin = true,
                canUseDeviceAuth = false
            )
        )

        vm.clearLocalPin()
        val cleared = kotlinx.coroutines.withContext(Dispatchers.IO) {
            kotlinx.coroutines.withTimeout(15_000L) {
                while (true) {
                    val p = db.profileDao().getProfile(GUEST_OWNER_KEY)
                    if (p != null && !p.inAppSettingsLock && !securityStore.hasLocalPin(GUEST_OWNER_KEY)) {
                        break
                    }
                    advanceUntilIdle()
                    kotlinx.coroutines.delay(25L)
                }
                db.profileDao().getProfile(GUEST_OWNER_KEY)!!
            }
        }
        assertFalse(cleared.inAppSettingsLock)
        assertFalse(cleared.biometricLockEnabled)
        assertFalse(securityStore.hasLocalPin(GUEST_OWNER_KEY))
    }

    // --- Priority 1B: Biometric vs Device Credential capability accuracy ---

    @Test
    fun deviceAuthCapability_distinguishesBiometricFromDeviceCredential() {
        assertEquals(
            DeviceAuthCapability.BIOMETRIC_READY,
            DeviceAuthHelper.resolveCapability(
                biometricResult = BiometricManager.BIOMETRIC_SUCCESS,
                deviceCredentialResult = BiometricManager.BIOMETRIC_SUCCESS
            )
        )
        assertEquals(
            DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY,
            DeviceAuthHelper.resolveCapability(
                biometricResult = BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
                deviceCredentialResult = BiometricManager.BIOMETRIC_SUCCESS
            )
        )
        assertEquals(
            DeviceAuthCapability.BIOMETRIC_UNENROLLED,
            DeviceAuthHelper.resolveCapability(
                biometricResult = BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED,
                deviceCredentialResult = BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
            )
        )
        assertEquals(
            DeviceAuthCapability.UNAVAILABLE,
            DeviceAuthHelper.resolveCapability(
                biometricResult = BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                deviceCredentialResult = BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE
            )
        )

        val devOnlyActive = resolveBiometricBadge(DeviceAuthCapability.DEVICE_CREDENTIAL_ONLY, enabled = true)
        assertEquals("Device Lock", devOnlyActive.label)
        assertEquals(SafeguardBadgeTone.ACTIVE, devOnlyActive.tone)

        val unenrolled = resolveBiometricBadge(DeviceAuthCapability.BIOMETRIC_UNENROLLED, enabled = false)
        assertEquals("Unenrolled", unenrolled.label)
        assertEquals(SafeguardBadgeTone.WARN_MANUAL, unenrolled.tone)
    }

    // --- Priority 1C: Journal schedule reminder parsing, scheduling, cancellation & permission ---

    @Test
    fun journalReminderTimeParser_parses24hAnd12hAndRejectsInvalid() {
        val tz = TimeZone.getTimeZone("UTC")
        val expected = Calendar.getInstance(tz).apply {
            clear()
            set(2027, Calendar.MARCH, 15, 21, 15, 0)
        }.timeInMillis

        assertEquals(
            expected,
            JournalReminderTimeParser.computeTriggerTimeMs("2027-03-15", "21:30", 15L, tz)
        )
        assertEquals(
            expected,
            JournalReminderTimeParser.computeTriggerTimeMs("2027-03-15", "9:30 PM", 15L, tz)
        )
        assertNull(JournalReminderTimeParser.computeTriggerTimeMs("not-a-date", "21:30", 15L, tz))
        assertNull(JournalReminderTimeParser.computeTriggerTimeMs("2027-03-15", "sometime tonight", 15L, tz))
    }

    @Test
    fun journalReminderScheduler_enqueuesFutureUpdatesAndCancelsOnCompleteOrDelete() {
        val enqueued = mutableMapOf<String, Pair<Long, String>>()
        val cancelled = mutableListOf<String>()
        val cancelledTags = mutableListOf<String>()
        val scheduler = WorkManagerJournalReminderScheduler(
            enqueueUnique = { name, delayMs, _, tag -> enqueued[name] = delayMs to tag },
            cancelUnique = { name -> cancelled.add(name); enqueued.remove(name) },
            cancelByTag = { tag -> cancelledTags.add(tag); enqueued.clear() }
        )

        val nowMs = System.currentTimeMillis()
        val futureDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs + 2L * 86_400_000L))
        val uniqueKey = WorkManagerJournalReminderScheduler.uniqueWorkName("sched-1")

        val entry = JournalEntry(
            id = "sched-1",
            userId = GUEST_OWNER_KEY,
            section = JournalSection.SCHEDULE.name,
            title = "Evening check-in",
            scheduledDateKey = futureDate,
            dueTimeLabel = "20:00",
            reminderMinutesBefore = 15L,
            taskCompleted = false
        )
        scheduler.syncForEntry(entry, nowMs)
        assertTrue(enqueued.containsKey(uniqueKey))
        assertEquals(WorkManagerJournalReminderScheduler.TAG_JOURNAL_REMINDERS, enqueued[uniqueKey]!!.second)
        assertTrue(enqueued[uniqueKey]!!.first > 0L)

        // Editing time replaces the existing work entry with an updated delay.
        val firstDelay = enqueued[uniqueKey]!!.first
        scheduler.syncForEntry(entry.copy(reminderMinutesBefore = 30L), nowMs)
        val updatedDelay = enqueued[uniqueKey]!!.first
        assertEquals(firstDelay - 15L * 60_000L, updatedDelay)

        // Completed entry cancels the scheduled reminder.
        scheduler.syncForEntry(entry.copy(taskCompleted = true), nowMs)
        assertFalse(enqueued.containsKey(uniqueKey))
        assertTrue(cancelled.contains(uniqueKey))

        // Past entry is skipped cleanly (and cancels any stale work).
        val pastEntry = entry.copy(id = "sched-past", scheduledDateKey = "2020-01-01", dueTimeLabel = "09:00")
        scheduler.syncForEntry(pastEntry, nowMs)
        assertFalse(enqueued.containsKey(WorkManagerJournalReminderScheduler.uniqueWorkName("sched-past")))
        assertTrue(cancelled.contains(WorkManagerJournalReminderScheduler.uniqueWorkName("sched-past")))

        // Cancel all cancels by tag.
        scheduler.cancelAll()
        assertTrue(cancelledTags.contains(WorkManagerJournalReminderScheduler.TAG_JOURNAL_REMINDERS))

        // Notification permission denied prevents posting.
        val shadowApp = shadowOf(context as Application)
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(JournalReminderNotifier.notifyReminder(context, "sched-1", "Evening check-in", "20:00"))
    }

    // --- Priority 2A: resetStreak atomicity & trackedClean=false calendar marker ---

    @Test
    fun resetStreak_writesRunAndMarksTodayTrackedCleanFalseWhilePreservingHabits() = runTest {
        val baseNow = Calendar.getInstance(Locale.US).apply {
            set(2026, Calendar.MAY, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(baseNow))
        val yesterdayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(baseNow - 86_400_000L))

        val repo = EmberRepository(
            localDb = db,
            cipher = cipher,
            localSecurityStore = securityStore,
            sessionStore = sessionStore,
            connectivityMonitor = StaticConnectivityMonitor(false),
            clockMs = { baseNow }
        )
        repo.initializeSession(GUEST_OWNER_KEY)

        // Start streak 2 days earlier and log habits for yesterday and today.
        val profile = db.profileDao().getProfile(GUEST_OWNER_KEY)!!
        db.profileDao().upsert(profile.copy(streakStartedAtMs = baseNow - 2L * 86_400_000L))
        db.habitDayDao().upsert(
            LocalHabitDayEntity(
                ownerKey = GUEST_OWNER_KEY,
                dateKey = yesterdayKey,
                exerciseDone = true,
                trackedClean = true,
                createdAtMs = baseNow - 86_400_000L,
                updatedAtMs = baseNow - 86_400_000L,
                syncStatus = LocalSyncStatus.LOCAL_ONLY.name
            )
        )
        repo.toggleHabit(GUEST_OWNER_KEY, todayKey, HabitType.EXERCISE, null, emptyList())

        val result = repo.resetStreak(GUEST_OWNER_KEY, "Had a tough evening", restartImmediately = true)
        assertTrue(result.isSuccess)

        val todayRow = db.habitDayDao().getByDateKey(GUEST_OWNER_KEY, todayKey)!!
        assertFalse(todayRow.trackedClean)
        assertTrue(todayRow.exerciseDone)

        // Unrelated day untouched.
        val yesterdayRow = db.habitDayDao().getByDateKey(GUEST_OWNER_KEY, yesterdayKey)!!
        assertTrue(yesterdayRow.trackedClean)

        val runs = db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY)
        assertEquals(1, runs.size)
        assertEquals("Had a tough evening", runs.first().toDomain(cipher).reflectionNote)

        // Repeated reset with 0 elapsed seconds does not add a bogus run and keeps trackedClean=false.
        val secondReset = repo.resetStreak(GUEST_OWNER_KEY, "Second check", restartImmediately = false)
        assertTrue(secondReset.isSuccess)
        assertEquals(1, db.streakRunDao().getAllForOwner(GUEST_OWNER_KEY).size)
        assertFalse(db.habitDayDao().getByDateKey(GUEST_OWNER_KEY, todayKey)!!.trackedClean)
        assertEquals(0L, db.profileDao().getProfile(GUEST_OWNER_KEY)!!.streakStartedAtMs)
    }

    // --- Priority 2B: Decryption error preservation (no silent overwrite or silent lossy export) ---

    @Test
    fun decryptionFailure_preservesCiphertextAndBlocksOverwriteAndExport() = runTest {
        val otherCipher = SoftwareAesFieldCipher(ByteArray(32) { (it + 99).toByte() })
        val originalEncryptedTitle = otherCipher.encrypt("Secret Title")
        val originalEncryptedBody = otherCipher.encrypt("Secret Body")

        // Valid empty string succeeds.
        assertEquals(DecryptionResult.Success(""), cipher.decryptWithStatus(""))
        // Legacy plaintext succeeds explicitly.
        assertEquals(DecryptionResult.Success("Legacy note"), cipher.decryptWithStatus("Legacy note"))
        // Wrong key returns Error preserving raw payload.
        assertTrue(cipher.decryptWithStatus(originalEncryptedBody) is DecryptionResult.Error)
        // Corrupted ciphertext returns Error.
        assertTrue(cipher.decryptWithStatus("enc:sw1:broken") is DecryptionResult.Error)

        val repo = EmberRepository(
            localDb = db,
            cipher = cipher,
            localSecurityStore = securityStore,
            sessionStore = sessionStore,
            connectivityMonitor = StaticConnectivityMonitor(false)
        )
        repo.initializeSession(GUEST_OWNER_KEY)
        db.journalDao().upsert(
            LocalJournalEntryEntity(
                id = "locked-1",
                ownerKey = GUEST_OWNER_KEY,
                section = JournalSection.JOURNAL.name,
                title = originalEncryptedTitle,
                body = originalEncryptedBody,
                mood = "",
                taskCompleted = false,
                scheduledDateKey = "",
                dueTimeLabel = "",
                reminderMinutesBefore = 0L,
                createdAtMs = 1000L,
                updatedAtMs = 1000L,
                syncStatus = LocalSyncStatus.LOCAL_ONLY.name
            )
        )

        val mapped = db.journalDao().getById(GUEST_OWNER_KEY, "locked-1")!!.toDomain(cipher)
        assertTrue(mapped.isDecryptionError)
        assertEquals("", mapped.title)
        assertEquals("", mapped.body)

        // Attempting to save over an unreadable row must fail and keep original ciphertext intact.
        val saveAttempt = repo.saveJournalEntry(
            ownerKey = GUEST_OWNER_KEY,
            existingId = "locked-1",
            section = JournalSection.JOURNAL,
            title = "Overwrite",
            body = "Should be blocked",
            mood = "",
            scheduledDateKey = "",
            dueTimeLabel = "",
            reminderMinutesBefore = 0L,
            existingUnlockedIds = emptyList()
        )
        assertTrue(saveAttempt.isFailure)
        val preserved = db.journalDao().getById(GUEST_OWNER_KEY, "locked-1")!!
        assertEquals(originalEncryptedTitle, preserved.title)
        assertEquals(originalEncryptedBody, preserved.body)

        // Backup export must fail instead of silently exporting empty strings for locked records.
        val backupManager = LocalBackupManager(
            database = db,
            cipher = cipher,
            localSecurityStore = securityStore,
            sessionStore = sessionStore,
            backupMetadataStore = backupMetadataStore
        )
        val exportResult = backupManager.exportBackup(
            outputStream = ByteArrayOutputStream(),
            password = "StrongTestPassword123!",
            appVersionName = "1.0",
            kdfIterationsOverride = 10_000
        )
        assertTrue(exportResult.isFailure)
        assertNotNull(exportResult.exceptionOrNull())
    }
}
