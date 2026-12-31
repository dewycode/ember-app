package com.example

import android.content.Context
import android.media.AudioManager
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupSerializer
import com.example.data.local.EmberDatabase
import com.example.data.model.StudyMode
import com.example.data.model.StudyPreferences
import com.example.data.model.StudySession
import com.example.data.model.StudySessionPhase
import com.example.data.model.StudySessionStatus
import com.example.data.study.AmbientAudioBackend
import com.example.data.study.AmbientAudioSynthesizer
import com.example.data.study.AmbientFocusHandler
import com.example.data.study.AmbientSoundController
import com.example.data.study.AmbientSoundType
import com.example.data.study.ClockSnapshot
import com.example.data.study.StudyClock
import com.example.data.study.StudyOpResult
import com.example.data.study.StudyPreferencesStore
import com.example.data.study.StudyRepository
import com.example.data.study.StudyTimerEngine
import com.example.ui.screens.FlipClockScreen
import com.example.ui.screens.FlipDigitAnimatingKey
import com.example.ui.screens.StudyModeScreen
import com.example.ui.theme.EmberTheme
import com.example.ui.viewmodel.StudyModeUiState
import com.example.ui.viewmodel.StudySection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FlipClockTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var tempDir: File
    private lateinit var scope: CoroutineScope
    private val openedDbs = mutableListOf<EmberDatabase>()

    private class FakeClock(
        var wallMs: Long = 1_766_580_000_000L,
        var elapsedMs: Long = 100_000L,
        var bootCount: Int? = 7,
        var dateKey: String = "2026-12-30"
    ) : StudyClock {
        override fun wallTimeMs(): Long = wallMs
        override fun elapsedRealtimeMs(): Long = elapsedMs
        override fun bootCount(): Int? = bootCount
        override fun localDateKey(wallMs: Long): String = dateKey
        fun snap(): ClockSnapshot = ClockSnapshot(wallMs, elapsedMs, bootCount, dateKey)
        fun advanceBoth(ms: Long) {
            wallMs += ms
            elapsedMs += ms
        }
    }

    private class FakeAudioBackend : AmbientAudioBackend {
        var startedSound: AmbientSoundType? = null
        var lastVolume: Float? = null
        var startCount = 0
        var stopCount = 0
        var releaseCount = 0

        override fun start(sound: AmbientSoundType, effectiveVolume: Float) {
            startedSound = sound
            lastVolume = effectiveVolume
            startCount++
        }

        override fun setVolume(effectiveVolume: Float) {
            lastVolume = effectiveVolume
        }

        override fun stop() {
            stopCount++
        }

        override fun release() {
            releaseCount++
        }
    }

    private class FakeFocusHandler(var grantFocus: Boolean = true) : AmbientFocusHandler {
        var requestCount = 0
        var abandonCount = 0
        var listener: ((Int) -> Unit)? = null

        override fun requestFocus(onFocusChange: (Int) -> Unit): Boolean {
            requestCount++
            listener = onFocusChange
            return grantFocus
        }

        override fun abandonFocus() {
            abandonCount++
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempDir = File(context.cacheDir, "flip_clock_test_${UUID.randomUUID()}").apply { mkdirs() }
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        openedDbs.forEach { runCatching { it.close() } }
        openedDbs.clear()
        scope.cancel()
        tempDir.deleteRecursively()
    }

    private fun newDb(): EmberDatabase =
        Room.inMemoryDatabaseBuilder(context, EmberDatabase::class.java)
            .allowMainThreadQueries()
            .build()
            .also { openedDbs.add(it) }

    private fun newPrefs(fileName: String = "flip_prefs_${UUID.randomUUID()}.preferences_pb"): StudyPreferencesStore =
        StudyPreferencesStore(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(tempDir, fileName)
            }
        )

    // --- 1. Preferences, Persistence & Active Session Safety ---

    @Test
    fun flipClockPreferenceDefaultsOffPersistsAcrossRestartAndLeavesActiveSessionUntouched() = runBlocking {
        val prefsFile = "persist_flip_${UUID.randomUUID()}.preferences_pb"
        val db = newDb()
        val clock = FakeClock()
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val prefs1 = StudyPreferencesStore(
            PreferenceDataStoreFactory.create(scope = scope1) {
                File(tempDir, prefsFile)
            }
        )
        val repo1 = StudyRepository(db, prefs1, clock, null)

        // Default OFF
        val initial = prefs1.getSnapshot()
        assertFalse(initial.flipClockEnabled)
        assertEquals(0.6f, initial.ambientSoundVolume, 0.001f)

        // Persist ON and independent ambient volume
        repo1.setFlipClockEnabled(true)
        repo1.setAmbientSoundVolume(0.35f)

        // Cancel first scope & wait briefly to simulate full process restart before reopening file
        scope1.cancel()
        kotlinx.coroutines.delay(50L)

        val prefs2 = newPrefs(prefsFile)
        val restored = prefs2.getSnapshot()
        assertTrue(restored.flipClockEnabled)
        assertEquals(0.35f, restored.ambientSoundVolume, 0.001f)

        // Start active session, then toggle FLIP Clock OFF -> session stays RUNNING untouched
        val repo2 = StudyRepository(db, prefs2, clock, null)
        val started = (repo2.startSession(StudyMode.FOCUS, null, 50) as StudyOpResult.Ok).value
        clock.advanceBoth(15_000L)
        repo2.setFlipClockEnabled(false)

        val activeAfterToggle = db.studySessionDao().getActiveSession()
        assertNotNull(activeAfterToggle)
        assertEquals(started.id, activeAfterToggle!!.id)
        assertEquals(StudySessionStatus.RUNNING.name, activeAfterToggle.status)
        assertEquals(15_000L, StudyTimerEngine.computeEffectiveElapsedMs(started, clock.snap()))
        assertFalse(prefs2.getSnapshot().flipClockEnabled)
        // Independent ambient volume untouched
        assertEquals(0.35f, prefs2.getSnapshot().ambientSoundVolume, 0.001f)

        // Backup round-trip & legacy default OFF
        val payload = BackupPayload(
            profile = null,
            habitDays = emptyList(),
            streakRuns = emptyList(),
            journalEntries = emptyList(),
            supportSessions = emptyList(),
            challenges = emptyList(),
            commitmentConfig = null,
            dnsProtectionConfig = null,
            dnsCustomRules = emptyList(),
            keywordRules = emptyList(),
            accountabilityConfig = null,
            timeDelayRequests = emptyList(),
            studyPreferences = restored
        )
        val encoded = BackupSerializer.encode(payload)
        val decoded = BackupSerializer.decodeAndValidate(encoded)
        assertEquals(true, decoded.studyPreferences?.flipClockEnabled)
        assertEquals(0.35f, decoded.studyPreferences?.ambientSoundVolume ?: 0f, 0.001f)

        val legacy = JSONObject(String(encoded, Charsets.UTF_8))
        legacy.getJSONObject("studyPreferences").remove("flipClockEnabled")
        legacy.getJSONObject("studyPreferences").remove("ambientSoundVolume")
        val decodedLegacy = BackupSerializer.decodeAndValidate(legacy.toString().toByteArray(Charsets.UTF_8))
        assertEquals(false, decodedLegacy.studyPreferences?.flipClockEnabled)
        assertEquals(0.6f, decodedLegacy.studyPreferences?.ambientSoundVolume ?: 0f, 0.001f)
    }

    // --- 2. Timer Display Rules, Formatting & Process Recreation ---

    @Test
    fun flipClockDisplayRulesForFreeStudyFocusPomodoroAndFormatting() {
        val start = ClockSnapshot(wallMs = 1_766_580_000_000L, elapsedMs = 10_000L, bootCount = 3)

        // Transient pre-emission fallback (session == null)
        assertEquals(
            0L,
            StudyTimerEngine.computeFlipClockDisplayMs(null, StudyMode.FREE_STUDY, 50, 25, start)
        )
        assertEquals(
            50 * 60_000L,
            StudyTimerEngine.computeFlipClockDisplayMs(null, StudyMode.FOCUS, 50, 25, start)
        )
        assertEquals(
            25 * 60_000L,
            StudyTimerEngine.computeFlipClockDisplayMs(null, StudyMode.POMODORO, 50, 25, start)
        )

        // Free Study displays elapsed HH : MM : SS (crossing hour transition)
        val freeSession = StudyTimerEngine.createRunningSession(
            subjectId = null,
            subjectNameSnapshot = "General Study",
            mode = StudyMode.FREE_STUDY,
            now = start,
            id = "free_1"
        )
        val after1h02m05s = ClockSnapshot(
            wallMs = start.wallMs + 3_725_000L,
            elapsedMs = start.elapsedMs + 3_725_000L,
            bootCount = 3
        )
        val freeMs = StudyTimerEngine.computeFlipClockDisplayMs(freeSession, StudyMode.FREE_STUDY, 50, 25, after1h02m05s)
        assertEquals("01 : 02 : 05", StudyTimerEngine.formatFlipClockParts(freeMs).formatted)

        // Focus displays remaining time clamped >= 0
        val focusSession = StudyTimerEngine.createRunningSession(
            subjectId = null,
            subjectNameSnapshot = "Math",
            mode = StudyMode.FOCUS,
            focusMinutes = 50,
            now = start,
            id = "focus_1"
        )
        val after1s = ClockSnapshot(start.wallMs + 1_000L, start.elapsedMs + 1_000L, 3)
        val focusRemMs = StudyTimerEngine.computeFlipClockDisplayMs(focusSession, StudyMode.FOCUS, 50, 25, after1s)
        assertEquals("00 : 49 : 59", StudyTimerEngine.formatFlipClockParts(focusRemMs).formatted)

        // Overdue focus clamps cleanly to 00 : 00 : 00 (never negative)
        val wayLater = ClockSnapshot(start.wallMs + 999 * 60_000L, start.elapsedMs + 999 * 60_000L, 3)
        val clampedZero = StudyTimerEngine.computeFlipClockDisplayMs(focusSession, StudyMode.FOCUS, 50, 25, wayLater)
        assertEquals(0L, clampedZero)
        assertEquals("00 : 00 : 00", StudyTimerEngine.formatFlipClockParts(clampedZero).formatted)
        assertEquals("00 : 00 : 00", StudyTimerEngine.formatFlipClockParts(-5_000L).formatted)

        // Pomodoro break displays remaining break phase time
        val breakSession = StudyTimerEngine.createRunningSession(
            subjectId = null,
            subjectNameSnapshot = "Physics",
            mode = StudyMode.POMODORO,
            phase = StudySessionPhase.SHORT_BREAK,
            pomodoroShortBreakMinutes = 5,
            now = start,
            id = "break_1"
        )
        val breakRemMs = StudyTimerEngine.computeFlipClockDisplayMs(breakSession, StudyMode.POMODORO, 50, 25, after1s)
        assertEquals("00 : 04 : 59", StudyTimerEngine.formatFlipClockParts(breakRemMs).formatted)
    }

    @Test
    fun processRecreationPreservesActiveSessionAndPreventsDuplicateStart() = runBlocking {
        val db = newDb()
        val clock = FakeClock()
        val prefs = newPrefs()
        val repo1 = StudyRepository(db, prefs, clock, null)

        val first = (repo1.startSession(StudyMode.FOCUS, null, 50) as StudyOpResult.Ok).value
        // Attempting to start again while active fails cleanly -> single session only
        val secondAttempt = repo1.startSession(StudyMode.FOCUS, null, 50)
        assertTrue(secondAttempt is StudyOpResult.Err)
        assertEquals(1, db.studySessionDao().getAll().size)

        // Simulate process recreation with new repository instance & rebooted bootCount
        clock.bootCount = 8
        clock.wallMs += 10 * 60_000L
        clock.elapsedMs = 5_000L // reset monotonic clock after reboot
        val repo2 = StudyRepository(db, prefs, clock, null)
        val activeAfterRestart = repo2.reconcileActiveSessionNow()
        assertNotNull(activeAfterRestart)
        assertEquals(first.id, activeAfterRestart!!.id)
        val remaining = StudyTimerEngine.computeFlipClockDisplayMs(
            activeAfterRestart,
            StudyMode.FOCUS,
            50,
            25,
            clock.snap()
        )
        assertEquals("00 : 40 : 00", StudyTimerEngine.formatFlipClockParts(remaining).formatted)
    }

    // --- 3. Ambient Sound Controller & Offline DSP ---

    @Test
    fun ambientSoundLifecycleFocusInterruptionsVolumeAndCleanup() {
        val backend = FakeAudioBackend()
        val focus = FakeFocusHandler(grantFocus = true)
        var persistedVol: Float? = null
        val controller = AmbientSoundController(
            backend = backend,
            focusHandler = focus,
            initialVolume = 0.6f,
            onVolumePersisted = { persistedVol = it }
        )

        // Defaults OFF, never autoplays
        assertEquals(AmbientSoundType.OFF, controller.state.value.selectedSound)
        assertFalse(controller.state.value.isPlaying)
        assertEquals(0, backend.startCount)

        // Select Rain -> starts playing
        controller.selectSound(AmbientSoundType.RAIN)
        assertEquals(AmbientSoundType.RAIN, controller.state.value.selectedSound)
        assertTrue(controller.state.value.isPlaying)
        assertEquals(AmbientSoundType.RAIN, backend.startedSound)
        assertEquals(0.6f, backend.lastVolume ?: -1f, 0.001f)

        // Switch to White noise -> updates sound cleanly
        controller.selectSound(AmbientSoundType.WHITE_NOISE)
        assertEquals(AmbientSoundType.WHITE_NOISE, controller.state.value.selectedSound)
        assertEquals(AmbientSoundType.WHITE_NOISE, backend.startedSound)

        // Adjust volume -> clamped and persisted
        controller.setVolume(0.8f)
        assertEquals(0.8f, controller.state.value.volume, 0.001f)
        assertEquals(0.8f, backend.lastVolume ?: -1f, 0.001f)
        assertEquals(0.8f, persistedVol ?: -1f, 0.001f)

        // Transient duck -> lowers effective volume
        focus.listener?.invoke(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(controller.state.value.isDucked)
        assertEquals(0.8f * AmbientSoundController.DUCK_MULTIPLIER, backend.lastVolume ?: -1f, 0.001f)

        // Focus gain -> restores volume
        focus.listener?.invoke(AudioManager.AUDIOFOCUS_GAIN)
        assertFalse(controller.state.value.isDucked)
        assertEquals(0.8f, backend.lastVolume ?: -1f, 0.001f)

        // Transient loss -> pauses, then resumes on gain
        focus.listener?.invoke(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(controller.state.value.isPlaying)
        assertTrue(controller.state.value.isInterrupted)
        focus.listener?.invoke(AudioManager.AUDIOFOCUS_GAIN)
        assertTrue(controller.state.value.isPlaying)
        assertFalse(controller.state.value.isInterrupted)

        // Permanent loss -> stops & abandons focus
        val prevAbandon = focus.abandonCount
        focus.listener?.invoke(AudioManager.AUDIOFOCUS_LOSS)
        assertFalse(controller.state.value.isPlaying)
        assertTrue(focus.abandonCount > prevAbandon)

        // Focus denied -> does not start playback
        focus.grantFocus = false
        controller.selectSound(AmbientSoundType.NATURE)
        assertFalse(controller.state.value.isPlaying)
        assertTrue(controller.state.value.isInterrupted)

        // Stop -> OFF
        controller.stop()
        assertEquals(AmbientSoundType.OFF, controller.state.value.selectedSound)
        assertFalse(controller.state.value.isPlaying)

        // Release -> cleans up backend & resets to OFF
        focus.grantFocus = true
        controller.selectSound(AmbientSoundType.RAIN)
        controller.release()
        assertTrue(backend.releaseCount >= 1)
        assertEquals(AmbientSoundType.OFF, controller.state.value.selectedSound)
        assertFalse(controller.state.value.isPlaying)
    }

    @Test
    fun ambientSynthesizerGeneratesOfflineNonSilentPcmAndSilenceForOff() {
        val synth = AmbientAudioSynthesizer()
        val buf = ShortArray(2048)

        synth.fillBuffer(AmbientSoundType.OFF, buf)
        assertTrue("OFF should be silent", buf.all { it.toInt() == 0 })

        listOf(
            AmbientSoundType.RAIN,
            AmbientSoundType.NATURE,
            AmbientSoundType.WHITE_NOISE
        ).forEach { sound ->
            synth.fillBuffer(sound, buf)
            val nonZero = buf.count { it.toInt() != 0 }
            assertTrue("$sound should produce non-silent PCM samples", nonZero > 1800)
        }
    }

    // --- 4. Animation, Reduced Motion, Minimal UI, Accessibility & Navigation ---

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun onlyChangedDigitAnimatesAndReducedMotionSkipsAnimation() {
        android.provider.Settings.Global.putFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        val timeMs = mutableLongStateOf((9 * 3600 + 34 * 60 + 58) * 1000L) // 09 : 34 : 58
        val backend = FakeAudioBackend()
        val focus = FakeFocusHandler()
        val soundController = AmbientSoundController(backend, focus)

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = false) {
                FlipClockScreen(
                    displayDurationMs = timeMs.longValue,
                    initialAmbientVolume = 0.6f,
                    onAmbientVolumeChange = {},
                    onExit = {},
                    soundControllerOverride = soundController
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()

        // Change ONLY seconds ones digit: 09:34:58 -> 09:34:59
        composeRule.runOnUiThread {
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                timeMs.longValue = (9 * 3600 + 34 * 60 + 59) * 1000L
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(120L)

        fun isAnimating(tag: String): Boolean =
            composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[FlipDigitAnimatingKey]

        val displayDesc = composeRule.onNodeWithTag("flip_clock_display")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("Flip clock timer 09 : 34 : 59"), displayDesc)
        assertTrue("Changed digit s1 should animate", isAnimating("flip_digit_s1"))
        listOf("flip_digit_h0", "flip_digit_h1", "flip_digit_m0", "flip_digit_m1", "flip_digit_s0").forEach { tag ->
            assertFalse("Unchanged digit $tag must remain still", isAnimating(tag))
        }

        // Complete animation
        composeRule.mainClock.advanceTimeBy(450L)
        assertFalse("s1 should settle after animation", isAnimating("flip_digit_s1"))
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun reducedMotionUpdatesDigitWithoutAnimating() {
        val timeMs = mutableLongStateOf((9 * 3600 + 34 * 60 + 58) * 1000L)
        val soundController = AmbientSoundController(FakeAudioBackend(), FakeFocusHandler())

        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                FlipClockScreen(
                    displayDurationMs = timeMs.longValue,
                    initialAmbientVolume = 0.6f,
                    onAmbientVolumeChange = {},
                    onExit = {},
                    soundControllerOverride = soundController
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.runOnUiThread {
            androidx.compose.runtime.snapshots.Snapshot.withMutableSnapshot {
                timeMs.longValue = (9 * 3600 + 35 * 60 + 0) * 1000L
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(80L)

        val displayDesc = composeRule.onNodeWithTag("flip_clock_display")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
        assertEquals(listOf("Flip clock timer 09 : 35 : 00"), displayDesc)

        listOf("flip_digit_h0", "flip_digit_h1", "flip_digit_m0", "flip_digit_m1", "flip_digit_s0", "flip_digit_s1").forEach { tag ->
            val animating = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[FlipDigitAnimatingKey]
            assertFalse("Reduced motion must not animate $tag", animating)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun flipClockMinimalUiSoundSelectorBackExitAndAccessibilityOnNarrowScreen() {
        val backend = FakeAudioBackend()
        val focus = FakeFocusHandler()
        val soundController = AmbientSoundController(backend, focus, initialVolume = 0.6f)
        var exitCalled = false
        var backDispatcher: OnBackPressedDispatcher? = null

        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            EmberTheme(darkTheme = true, reducedMotion = true) {
                FlipClockScreen(
                    displayDurationMs = (9 * 3600 + 34 * 60 + 58) * 1000L,
                    initialAmbientVolume = 0.6f,
                    onAmbientVolumeChange = {},
                    onExit = { exitCalled = true },
                    soundControllerOverride = soundController
                )
            }
        }

        // Only clock + sound icon visible; selector closed initially
        composeRule.onNodeWithTag("flip_clock_display").assertIsDisplayed()
        val desc = composeRule.onNodeWithTag("flip_clock_display")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription]
        assertTrue(desc.any { it.contains("09 : 34 : 58") })
        composeRule.onNodeWithTag("ambient_sound_selector").assertDoesNotExist()

        // Sound button touch target >= 48 x 48 dp
        val soundBtn = composeRule.onNodeWithTag("flip_clock_sound_button")
        val touch = soundBtn.fetchSemanticsNode().touchBoundsInRoot
        assertTrue(with(composeRule.density) { touch.width.toDp() } >= 47.9.dp)
        assertTrue(with(composeRule.density) { touch.height.toDp() } >= 47.9.dp)

        // Open selector -> shows exact 4 options + volume slider
        soundBtn.performClick()
        composeRule.onNodeWithTag("ambient_sound_selector").assertIsDisplayed()
        composeRule.onNodeWithText("Sound Off").assertIsDisplayed()
        composeRule.onNodeWithText("Rain").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("Nature ambience").assertIsDisplayed()
        composeRule.onNodeWithText("White noise").assertIsDisplayed()
        composeRule.onNodeWithTag("ambient_sound_volume_slider").assertIsDisplayed()
        assertEquals(AmbientSoundType.RAIN, soundController.state.value.selectedSound)
        assertTrue(soundController.state.value.isPlaying)

        // First Back closes only the sound selector without exiting fullscreen
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        composeRule.onNodeWithTag("ambient_sound_selector").assertDoesNotExist()
        assertFalse(exitCalled)

        // Second Back exits fullscreen
        composeRule.runOnIdle { backDispatcher?.onBackPressed() }
        assertTrue(exitCalled)
    }

    @Test
    @Config(qualifiers = "w840dp-h411dp-xxhdpi")
    fun flipClockRendersCleanlyInWideLandscapeProportion() {
        val soundController = AmbientSoundController(FakeAudioBackend(), FakeFocusHandler())
        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                FlipClockScreen(
                    displayDurationMs = (0 * 3600 + 50 * 60 + 0) * 1000L,
                    initialAmbientVolume = 0.6f,
                    onAmbientVolumeChange = {},
                    onExit = {},
                    soundControllerOverride = soundController
                )
            }
        }
        val hours = composeRule.onNodeWithTag("flip_clock_hours", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val mins = composeRule.onNodeWithTag("flip_clock_minutes", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val secs = composeRule.onNodeWithTag("flip_clock_seconds", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("Hours left of minutes", hours.right < mins.left)
        assertTrue("Minutes left of seconds", mins.right < secs.left)
        assertTrue("Generous wide panel height", (hours.bottom - hours.top) >= 180.dp)
    }

    @Test
    @Config(qualifiers = "w411dp-h915dp-xxhdpi")
    fun flipClockPreferenceRowAppearsDirectlyBelowPrimaryStartButton() {
        var toggledTo: Boolean? = null
        val state = StudyModeUiState(
            preferences = StudyPreferences(flipClockEnabled = false, defaultFocusMinutes = 50),
            focusMinutesDraft = 50,
            modeDraft = StudyMode.FOCUS,
            selectedSection = StudySection.TIMER,
            isLoading = false
        )

        composeRule.setContent {
            EmberTheme(darkTheme = true, reducedMotion = true) {
                StudyModeScreen(
                    state = state,
                    onBack = {},
                    onSelectSection = {},
                    onSelectMode = {},
                    onSelectFocusMinutes = {},
                    onSelectSubject = {},
                    onQuickStartFreeStudy = {},
                    onStartPrimary = {},
                    onPause = {},
                    onResume = {},
                    onFinish = {},
                    onDiscard = {},
                    onConfirmNextPomodoro = {},
                    onDeleteSession = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onOpenDetail = {},
                    onOpenChapter = {},
                    onNavigateBackInternal = { false },
                    onCreateSubject = {},
                    onRenameSubject = { _, _ -> },
                    onSetSubjectArchived = { _, _ -> },
                    onCreatePaper = { _, _ -> },
                    onRenamePaper = { _, _ -> },
                    onSetPaperArchived = { _, _ -> },
                    onCreateChapter = { _, _, _, _ -> },
                    onRenameChapter = { _, _ -> },
                    onSetChapterArchived = { _, _ -> },
                    onToggleCheckpoint = { _, _ -> },
                    onAddCustomCheckpoint = { _, _ -> },
                    onRenameCheckpoint = { _, _ -> },
                    onDeleteCheckpoint = { _ -> },
                    onSaveSettings = { _, _, _, _, _, _, _ -> },
                    onApplyPomodoroSession = { _, _, _ -> },
                    onToggleFlipClock = { toggledTo = it },
                    onOpenFlipClock = {}
                )
            }
        }

        val startBounds = composeRule.onNodeWithTag("study_primary_start_button").getUnclippedBoundsInRoot()
        val rowBounds = composeRule.onNodeWithTag("study_flip_clock_row").getUnclippedBoundsInRoot()
        assertTrue(
            "FLIP Clock row must sit BELOW Start button (row.top=${rowBounds.top}, start.bottom=${startBounds.bottom})",
            rowBounds.top >= startBounds.bottom
        )
        composeRule.onNodeWithText("FLIP Clock").assertIsDisplayed()
        composeRule.onNodeWithText("Start your session in an immersive animated flip clock.").assertIsDisplayed()
        composeRule.onNodeWithTag("study_flip_clock_toggle").assertIsOff().performClick()
        assertEquals(true, toggledTo)
    }
}
