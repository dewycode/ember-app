package com.example.data.study

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Available offline ambient background sound options for the fullscreen Flip Clock.
 * Synthesized locally in pure Kotlin via Android's [AudioTrack] — zero copyrighted
 * recordings, zero internet access, zero extra APK size, and zero new permissions.
 */
enum class AmbientSoundType(val label: String) {
    OFF("Sound Off"),
    RAIN("Rain"),
    NATURE("Nature ambience"),
    WHITE_NOISE("White noise")
}

data class AmbientSoundState(
    val selectedSound: AmbientSoundType = AmbientSoundType.OFF,
    val isPlaying: Boolean = false,
    val isInterrupted: Boolean = false,
    val isDucked: Boolean = false,
    val volume: Float = DEFAULT_VOLUME
) {
    companion object {
        const val DEFAULT_VOLUME = 0.6f
    }
}

interface AmbientAudioBackend {
    fun start(sound: AmbientSoundType, effectiveVolume: Float)
    fun setVolume(effectiveVolume: Float)
    fun stop()
    fun release()
}

interface AmbientFocusHandler {
    fun requestFocus(onFocusChange: (Int) -> Unit): Boolean
    fun abandonFocus()
}

/**
 * Manages offline ambient audio playback, Android audio focus/interruption handling,
 * volume control, and safe cleanup when exiting fullscreen Flip Clock.
 *
 * Strictly enforces:
 * - Default sound is ALWAYS [AmbientSoundType.OFF].
 * - Never autoplays on open or session start.
 * - Independent volume control (`0f..1f`).
 */
class AmbientSoundController(
    private val backend: AmbientAudioBackend,
    private val focusHandler: AmbientFocusHandler,
    initialVolume: Float = AmbientSoundState.DEFAULT_VOLUME,
    private val onVolumePersisted: (Float) -> Unit = {}
) {
    private val _state = MutableStateFlow(
        AmbientSoundState(
            selectedSound = AmbientSoundType.OFF,
            isPlaying = false,
            isInterrupted = false,
            isDucked = false,
            volume = initialVolume.coerceIn(0f, 1f)
        )
    )
    val state: StateFlow<AmbientSoundState> = _state.asStateFlow()

    private var pausedByTransientFocusLoss = false

    fun selectSound(sound: AmbientSoundType) {
        if (sound == AmbientSoundType.OFF) {
            stop()
            return
        }
        val current = _state.value
        if (current.selectedSound == sound && current.isPlaying && !current.isInterrupted) {
            return
        }

        val granted = focusHandler.requestFocus(::handleAudioFocusChange)
        if (!granted) {
            backend.stop()
            pausedByTransientFocusLoss = false
            _state.value = current.copy(
                selectedSound = sound,
                isPlaying = false,
                isInterrupted = true,
                isDucked = false
            )
            return
        }

        pausedByTransientFocusLoss = false
        val effective = current.volume.coerceIn(0f, 1f)
        backend.start(sound, effective)
        _state.value = current.copy(
            selectedSound = sound,
            isPlaying = true,
            isInterrupted = false,
            isDucked = false
        )
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        val current = _state.value
        val next = current.copy(volume = clamped)
        _state.value = next
        if (next.isPlaying) {
            backend.setVolume(effectiveVolume(next))
        }
        onVolumePersisted(clamped)
    }

    fun stop() {
        pausedByTransientFocusLoss = false
        backend.stop()
        focusHandler.abandonFocus()
        _state.value = _state.value.copy(
            selectedSound = AmbientSoundType.OFF,
            isPlaying = false,
            isInterrupted = false,
            isDucked = false
        )
    }

    fun handleAudioFocusChange(focusChange: Int) {
        val current = _state.value
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pausedByTransientFocusLoss = false
                backend.stop()
                focusHandler.abandonFocus()
                _state.value = current.copy(
                    isPlaying = false,
                    isInterrupted = current.selectedSound != AmbientSoundType.OFF,
                    isDucked = false
                )
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (current.isPlaying) {
                    pausedByTransientFocusLoss = true
                    backend.stop()
                    _state.value = current.copy(
                        isPlaying = false,
                        isInterrupted = true,
                        isDucked = false
                    )
                }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (current.isPlaying) {
                    val ducked = current.copy(isDucked = true)
                    _state.value = ducked
                    backend.setVolume(effectiveVolume(ducked))
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                val unducked = current.copy(isDucked = false)
                if (pausedByTransientFocusLoss && unducked.selectedSound != AmbientSoundType.OFF) {
                    pausedByTransientFocusLoss = false
                    backend.start(unducked.selectedSound, effectiveVolume(unducked))
                    _state.value = unducked.copy(isPlaying = true, isInterrupted = false)
                } else {
                    _state.value = unducked
                    if (unducked.isPlaying) {
                        backend.setVolume(effectiveVolume(unducked))
                    }
                }
            }
        }
    }

    fun release() {
        pausedByTransientFocusLoss = false
        backend.release()
        focusHandler.abandonFocus()
        _state.value = _state.value.copy(
            selectedSound = AmbientSoundType.OFF,
            isPlaying = false,
            isInterrupted = false,
            isDucked = false
        )
    }

    private fun effectiveVolume(state: AmbientSoundState): Float =
        (state.volume * if (state.isDucked) DUCK_MULTIPLIER else 1f).coerceIn(0f, 1f)

    companion object {
        const val DUCK_MULTIPLIER = 0.28f

        fun createAndroid(
            context: Context,
            initialVolume: Float,
            onVolumePersisted: (Float) -> Unit
        ): AmbientSoundController = AmbientSoundController(
            backend = AudioTrackAmbientBackend(),
            focusHandler = AndroidAudioFocusHandler(context.applicationContext),
            initialVolume = initialVolume,
            onVolumePersisted = onVolumePersisted
        )
    }
}

/**
 * Pure-Kotlin acoustic DSP generator producing warm, non-looping 16-bit mono PCM ambience
 * for Rain, Nature ambience, and softened White noise.
 */
internal class AmbientAudioSynthesizer(
    private val sampleRate: Int = SAMPLE_RATE,
    seed: Int = 2026
) {
    private val rng = Random(seed)

    // Paul Kellet pink-noise filter state
    private var b0 = 0.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var b3 = 0.0
    private var b4 = 0.0
    private var b5 = 0.0
    private var b6 = 0.0

    // Low-pass / band-pass smoothing state
    private var lp1 = 0.0
    private var lp2 = 0.0
    private var brown = 0.0

    // Rain droplet impulse envelope
    private var dropEnv = 0.0
    private var dropPhase = 0.0
    private var dropFreq = 1800.0

    // Nature breeze & brook LFO phase
    private var breezePhase = 0.0
    private var brookPhase = 0.0

    fun fillBuffer(sound: AmbientSoundType, output: ShortArray) {
        when (sound) {
            AmbientSoundType.OFF -> output.fill(0)
            AmbientSoundType.WHITE_NOISE -> fillWhiteNoise(output)
            AmbientSoundType.RAIN -> fillRain(output)
            AmbientSoundType.NATURE -> fillNature(output)
        }
    }

    private fun nextWhite(): Double = rng.nextDouble() * 2.0 - 1.0

    private fun nextPink(): Double {
        val white = nextWhite()
        b0 = 0.99886 * b0 + white * 0.0555179
        b1 = 0.99332 * b1 + white * 0.0750759
        b2 = 0.96900 * b2 + white * 0.1538520
        b3 = 0.86650 * b3 + white * 0.3104856
        b4 = 0.55000 * b4 + white * 0.5329522
        b5 = -0.7616 * b5 - white * 0.0168980
        val pink = b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362
        b6 = white * 0.115926
        return (pink * 0.085).coerceIn(-1.0, 1.0)
    }

    private fun fillWhiteNoise(output: ShortArray) {
        // Velvety softened white noise (gentle low-pass rolloff so it stays restful)
        for (i in output.indices) {
            val blended = nextWhite() * 0.32 + nextPink() * 0.68
            lp1 += 0.36 * (blended - lp1)
            output[i] = toPcm16(lp1 * 0.42)
        }
    }

    private fun fillRain(output: ShortArray) {
        for (i in output.indices) {
            val pink = nextPink()
            // Warm distant rumble bed
            brown = (brown + nextWhite() * 0.025).coerceIn(-1.0, 1.0) * 0.997
            // Band-limited rain hiss
            lp1 += 0.42 * (pink - lp1)
            lp2 += 0.09 * (lp1 - lp2)
            val rainBed = (lp1 - lp2 * 0.55) * 0.72 + brown * 0.28

            // Occasional gentle soft droplets
            if (dropEnv < 0.002 && rng.nextDouble() < 0.00055) {
                dropEnv = 0.14 + rng.nextDouble() * 0.16
                dropFreq = 1200.0 + rng.nextDouble() * 2100.0
                dropPhase = 0.0
            }
            val droplet = if (dropEnv > 0.0005) {
                val sample = sin(dropPhase) * dropEnv
                dropPhase += 2.0 * PI * dropFreq / sampleRate
                dropEnv *= 0.9945
                sample
            } else {
                0.0
            }

            output[i] = toPcm16((rainBed + droplet * 0.45) * 0.65)
        }
    }

    private fun fillNature(output: ShortArray) {
        val breezeInc = 2.0 * PI * 0.085 / sampleRate
        val brookInc = 2.0 * PI * 0.31 / sampleRate
        for (i in output.indices) {
            val pink = nextPink()
            // Slow wind-through-leaves modulation
            val breezeMod = 0.45 + 0.55 * (0.5 + 0.5 * sin(breezePhase))
            breezePhase += breezeInc
            if (breezePhase > 2.0 * PI) breezePhase -= 2.0 * PI

            // Gentle brook murmur shimmer
            val brookMod = 0.72 + 0.28 * cos(brookPhase)
            brookPhase += brookInc
            if (brookPhase > 2.0 * PI) brookPhase -= 2.0 * PI

            val cutoff = 0.08 + 0.18 * breezeMod
            lp1 += cutoff * (pink - lp1)
            lp2 += 0.03 * (lp1 - lp2)
            val sample = lp1 * breezeMod * 0.85 + (lp1 - lp2) * brookMod * 0.22
            output[i] = toPcm16(sample * 0.62)
        }
    }

    private fun toPcm16(value: Double): Short =
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    companion object {
        const val SAMPLE_RATE = 22_050
    }
}

private class AudioTrackAmbientBackend : AmbientAudioBackend {
    @Volatile
    private var running = false

    @Volatile
    private var currentVolume = AmbientSoundState.DEFAULT_VOLUME

    private var workerThread: Thread? = null
    private var activeTrack: AudioTrack? = null
    private val lock = Any()

    override fun start(sound: AmbientSoundType, effectiveVolume: Float) {
        stop()
        if (sound == AmbientSoundType.OFF) return
        currentVolume = effectiveVolume.coerceIn(0f, 1f)
        running = true

        val thread = Thread({
            val sampleRate = AmbientAudioSynthesizer.SAMPLE_RATE
            val minBufBytes = AudioTrack.getMinBufferSize(
                sampleRate,
                android.media.AudioFormat.CHANNEL_OUT_MONO,
                android.media.AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufBytes <= 0) {
                running = false
                return@Thread
            }
            val bufferBytes = maxOf(minBufBytes * 2, sampleRate / 2)
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        android.media.AudioFormat.Builder()
                            .setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
                runCatching { track?.release() }
                running = false
                return@Thread
            }

            synchronized(lock) {
                if (!running) {
                    runCatching { track.release() }
                    return@Thread
                }
                activeTrack = track
            }

            val synth = AmbientAudioSynthesizer(sampleRate = sampleRate)
            val chunk = ShortArray(2048)

            try {
                track.setVolume(currentVolume)
                track.play()
                while (running) {
                    synth.fillBuffer(sound, chunk)
                    if (!running) break
                    val written = track.write(chunk, 0, chunk.size)
                    if (written < 0) break
                }
            } catch (_: Throwable) {
                // Swallow unexpected AudioTrack stop/release races cleanly.
            } finally {
                synchronized(lock) {
                    if (activeTrack === track) {
                        activeTrack = null
                    }
                }
                runCatching { track.pause() }
                runCatching { track.flush() }
                runCatching { track.release() }
            }
        }, "willguard-ambient-audio").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
        workerThread = thread
        thread.start()
    }

    override fun setVolume(effectiveVolume: Float) {
        val clamped = effectiveVolume.coerceIn(0f, 1f)
        currentVolume = clamped
        synchronized(lock) {
            runCatching { activeTrack?.setVolume(clamped) }
        }
    }

    override fun stop() {
        running = false
        val trackToStop: AudioTrack?
        val threadToJoin: Thread?
        synchronized(lock) {
            trackToStop = activeTrack
            threadToJoin = workerThread
            workerThread = null
        }
        runCatching { trackToStop?.pause() }
        runCatching { trackToStop?.flush() }
        if (threadToJoin != null && threadToJoin !== Thread.currentThread()) {
            runCatching { threadToJoin.join(350L) }
        }
    }

    override fun release() {
        stop()
    }
}

private class AndroidAudioFocusHandler(context: Context) : AmbientFocusHandler {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var legacyListener: AudioManager.OnAudioFocusChangeListener? = null

    override fun requestFocus(onFocusChange: (Int) -> Unit): Boolean {
        val manager = audioManager ?: return false
        abandonFocus()
        val listener = AudioManager.OnAudioFocusChangeListener { change -> onFocusChange(change) }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setWillPauseWhenDucked(false)
                .setOnAudioFocusChangeListener(listener)
                .build()
            focusRequest = request
            manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            legacyListener = listener
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                listener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    override fun abandonFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { req -> runCatching { manager.abandonAudioFocusRequest(req) } }
            focusRequest = null
        } else {
            legacyListener?.let { listener ->
                @Suppress("DEPRECATION")
                runCatching { manager.abandonAudioFocus(listener) }
            }
            legacyListener = null
        }
    }
}
