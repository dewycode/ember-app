package com.example.ui.screens

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.study.AmbientSoundController
import com.example.data.study.AmbientSoundState
import com.example.data.study.AmbientSoundType
import com.example.data.study.StudyTimerEngine
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.WillguardDisplayFontFamily
import com.example.ui.theme.tabular
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Semantic key exposed for verifying that only changed digits animate.
 */
internal val FlipDigitAnimatingKey = SemanticsPropertyKey<Boolean>("FlipDigitAnimating")
internal var SemanticsPropertyReceiver.flipDigitAnimating: Boolean by FlipDigitAnimatingKey

private val TopHalfClipShape: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, 0f, size.width, size.height * 0.5f))
}

private val BottomHalfClipShape: Shape = object : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rectangle(Rect(0f, size.height * 0.5f, size.width, size.height))
}

private val FlipClockEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
private const val FLIP_DURATION_MS = 420

private val FlipBgDeepBlack = Color(0xFF000000)
private val FlipPanelTop = Color(0xFF222222)
private val FlipPanelBottom = Color(0xFF1A1A1A)
private val FlipDigitColor = Color(0xFFF0F0F0)
private val FlipHingeLine = Color(0xFF050505)
private val FlipAccentBlue = Color(0xFF6BA6E8)
private val FlipSheetSurface = Color(0xFF0E1520)
private val FlipSheetBorder = Color(0x3D6A95C7)

/**
 * Immersive fullscreen Flip Clock route.
 * Contains ONLY:
 * 1. The large animated mechanical flip clock in the center (`HH : MM : SS`).
 * 2. One small ambient-sound icon near the top-right.
 */
@Composable
fun FlipClockScreen(
    displayDurationMs: Long,
    initialAmbientVolume: Float,
    onAmbientVolumeChange: (Float) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    soundControllerOverride: AmbientSoundController? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val appReducedMotion = LocalReducedMotion.current
    val systemReducedMotion = remember(context) { isSystemReducedMotion(context) }
    val reducedMotion = appReducedMotion || systemReducedMotion

    val soundController = soundControllerOverride ?: remember(context) {
        AmbientSoundController.createAndroid(
            context = context,
            initialVolume = initialAmbientVolume,
            onVolumePersisted = onAmbientVolumeChange
        )
    }
    val soundState by soundController.state.collectAsStateWithLifecycle()
    var showSoundSelector by remember { mutableStateOf(false) }

    // Hide system bars for genuine immersive fullscreen; restore cleanly on exit.
    DisposableEffect(view) {
        val activity = view.context as? Activity
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                prevLightStatus?.let { controller.isAppearanceLightStatusBars = it }
                prevLightNav?.let { controller.isAppearanceLightNavigationBars = it }
            }
        }
    }

    // Stop playback immediately if headphones/Bluetooth audio unplugs.
    DisposableEffect(context, soundController) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    soundController.stop()
                }
            }
        }
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // Always clean up audio resources when leaving fullscreen Flip Clock.
    DisposableEffect(soundController) {
        onDispose {
            soundController.release()
        }
    }

    BackHandler(enabled = true) {
        if (showSoundSelector) {
            showSoundSelector = false
        } else {
            onExit()
        }
    }

    val parts = remember(displayDurationMs) {
        StudyTimerEngine.formatFlipClockParts(displayDurationMs)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FlipBgDeepBlack)
            .testTag("flip_clock_root")
    ) {
        // 1. Centered animated flip clock (HH : MM : SS)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            val isWide = maxWidth >= 560.dp
            val maxClockWidth = if (isWide) min(maxWidth.value * 0.88f, 840f).dp else maxWidth
            val panelGap: Dp = if (isWide) 16.dp else (maxClockWidth.value * 0.025f).coerceIn(7f, 12f).dp
            val widthBound = (maxClockWidth - panelGap * 2) / 3f
            val heightBound = if (isWide) maxHeight * 0.66f else maxHeight * 0.34f
            val panelHeight = min(heightBound.value, widthBound.value * 1.24f).coerceAtLeast(92f).dp
            val panelWidth = min(widthBound.value, panelHeight.value * 0.96f).coerceAtLeast(78f).dp
            val cornerRadius = (panelWidth.value * 0.11f).coerceIn(10f, 18f).dp
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val digitSp = with(LocalDensity.current) {
                ((panelHeight.toPx() * 0.54f) / fontScale).toSp()
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(panelGap),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .semantics(mergeDescendants = true) {
                        contentDescription = "Flip clock timer ${parts.formatted}"
                    }
                    .testTag("flip_clock_display")
            ) {
                FlipClockGroupPanel(
                    value = parts.hours,
                    panelWidth = panelWidth,
                    panelHeight = panelHeight,
                    cornerRadius = cornerRadius,
                    digitSize = digitSp,
                    reducedMotion = reducedMotion,
                    groupTestTag = "flip_clock_hours",
                    tensTestTag = "flip_digit_h0",
                    onesTestTag = "flip_digit_h1"
                )
                FlipClockGroupPanel(
                    value = parts.minutes,
                    panelWidth = panelWidth,
                    panelHeight = panelHeight,
                    cornerRadius = cornerRadius,
                    digitSize = digitSp,
                    reducedMotion = reducedMotion,
                    groupTestTag = "flip_clock_minutes",
                    tensTestTag = "flip_digit_m0",
                    onesTestTag = "flip_digit_m1"
                )
                FlipClockGroupPanel(
                    value = parts.seconds,
                    panelWidth = panelWidth,
                    panelHeight = panelHeight,
                    cornerRadius = cornerRadius,
                    digitSize = digitSp,
                    reducedMotion = reducedMotion,
                    groupTestTag = "flip_clock_seconds",
                    tensTestTag = "flip_digit_s0",
                    onesTestTag = "flip_digit_s1"
                )
            }
        }

        // 2. Single small ambient-sound control near the top-right (48×48 dp touch target)
        val soundActive = soundState.selectedSound != AmbientSoundType.OFF && soundState.isPlaying
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 12.dp, end = 12.dp)
        ) {
            IconButton(
                onClick = { showSoundSelector = !showSoundSelector },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("flip_clock_sound_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (soundActive) Color(0x2B6BA6E8) else Color(0x14FFFFFF)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (soundActive) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                        contentDescription = if (soundActive) {
                            "Ambient sound: ${soundState.selectedSound.label}. Tap to adjust or stop."
                        } else {
                            "Ambient sound off. Tap to choose background sound."
                        },
                        tint = if (soundActive) FlipAccentBlue else Color(0xA6FFFFFF),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Tap-outside scrim + compact ambient sound selector (visible ONLY when opened)
        AnimatedVisibility(
            visible = showSoundSelector,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showSoundSelector = false }
                    )
                    .testTag("ambient_sound_scrim")
            )
        }

        AnimatedVisibility(
            visible = showSoundSelector,
            enter = fadeIn(tween(160)) + scaleIn(initialScale = 0.94f, transformOrigin = TransformOrigin(1f, 0f)),
            exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.94f, transformOrigin = TransformOrigin(1f, 0f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(top = 64.dp, end = 16.dp)
        ) {
            AmbientSoundSelectorCard(
                soundState = soundState,
                onSelectSound = { sound -> soundController.selectSound(sound) },
                onVolumeChange = { volume -> soundController.setVolume(volume) }
            )
        }
    }
}

@Composable
private fun FlipClockGroupPanel(
    value: String,
    panelWidth: Dp,
    panelHeight: Dp,
    cornerRadius: Dp,
    digitSize: TextUnit,
    reducedMotion: Boolean,
    groupTestTag: String,
    tensTestTag: String,
    onesTestTag: String
) {
    val safeValue = value.padStart(2, '0').takeLast(2)
    val panelBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to FlipPanelTop,
                0.5f to FlipPanelTop,
                0.5f to FlipPanelBottom,
                1.0f to FlipPanelBottom
            )
        )
    }

    Box(
        modifier = Modifier
            .width(panelWidth)
            .height(panelHeight)
            .clip(RoundedCornerShape(cornerRadius))
            .background(panelBrush)
            .testTag(groupTestTag),
        contentAlignment = Alignment.Center
    ) {
        val digitWidth = (panelWidth - (panelWidth * 0.14f)) / 2f
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            MechanicalFlipDigit(
                digit = safeValue[0],
                width = digitWidth,
                height = panelHeight,
                fontSize = digitSize,
                reducedMotion = reducedMotion,
                testTag = tensTestTag
            )
            MechanicalFlipDigit(
                digit = safeValue[1],
                width = digitWidth,
                height = panelHeight,
                fontSize = digitSize,
                reducedMotion = reducedMotion,
                testTag = onesTestTag
            )
        }

        // Crisp subtle horizontal split line across the entire panel center
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((panelHeight.value * 0.016f).coerceIn(1.5f, 2.5f).dp)
                .background(FlipHingeLine)
                .align(Alignment.Center)
        )
    }
}

/**
 * Single digit slot with split-panel vertical rotation around the exact horizontal center seam.
 * Only animates when this digit's own [digit] value changes.
 */
@Composable
internal fun MechanicalFlipDigit(
    digit: Char,
    width: Dp,
    height: Dp,
    fontSize: TextUnit,
    reducedMotion: Boolean,
    testTag: String
) {
    val density = LocalDensity.current.density
    var previousDigit by remember { mutableStateOf(digit) }
    var targetDigit by remember { mutableStateOf(digit) }
    var isFlipping by remember { mutableStateOf(false) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(digit, reducedMotion) {
        if (digit == targetDigit) return@LaunchedEffect
        if (reducedMotion) {
            progress.snapTo(1f)
            previousDigit = digit
            targetDigit = digit
            isFlipping = false
        } else {
            previousDigit = targetDigit
            targetDigit = digit
            isFlipping = true
            progress.snapTo(0f)
            try {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = FLIP_DURATION_MS,
                        easing = FlipClockEasing
                    )
                )
            } finally {
                previousDigit = digit
                targetDigit = digit
                isFlipping = false
            }
        }
    }

    val digitTextStyle = remember(fontSize) {
        TextStyle(
            fontFamily = WillguardDisplayFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            lineHeight = fontSize,
            letterSpacing = (-1).sp,
            textAlign = TextAlign.Center,
            platformStyle = PlatformTextStyle(includeFontPadding = false)
        ).tabular()
    }

    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .semantics {
                flipDigitAnimating = isFlipping
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isFlipping || reducedMotion) {
            DigitFace(
                char = targetDigit,
                style = digitTextStyle,
                backgroundColor = Color.Transparent,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val p = progress.value
            // Back Layer 1: Static top half showing the incoming new digit
            DigitFace(
                char = targetDigit,
                style = digitTextStyle,
                backgroundColor = FlipPanelTop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = true
                        shape = TopHalfClipShape
                    }
            )
            // Back Layer 2: Static bottom half showing the outgoing old digit
            DigitFace(
                char = previousDigit,
                style = digitTextStyle,
                backgroundColor = FlipPanelBottom,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = true
                        shape = BottomHalfClipShape
                    }
            )

            // Front Flipping Flap: rotates strictly around the exact center hinge (y = 0.5f)
            if (p < 0.5f) {
                val angle = -(p * 180f) // 0° -> -90°
                val shade = (p * 0.55f).coerceIn(0f, 0.35f)
                DigitFace(
                    char = previousDigit,
                    style = digitTextStyle,
                    backgroundColor = FlipPanelTop,
                    shadeAlpha = shade,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            rotationX = angle
                            cameraDistance = 12f * density
                            clip = true
                            shape = TopHalfClipShape
                        }
                )
            } else {
                val angle = 180f - (p * 180f) // +90° -> 0°
                val shade = ((1f - p) * 0.55f).coerceIn(0f, 0.35f)
                DigitFace(
                    char = targetDigit,
                    style = digitTextStyle,
                    backgroundColor = FlipPanelBottom,
                    shadeAlpha = shade,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                            rotationX = angle
                            cameraDistance = 12f * density
                            clip = true
                            shape = BottomHalfClipShape
                        }
                )
            }
        }
    }
}

@Composable
private fun DigitFace(
    char: Char,
    style: TextStyle,
    backgroundColor: Color,
    shadeAlpha: Float = 0f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(backgroundColor)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = char.toString(),
            style = style,
            color = FlipDigitColor,
            maxLines = 1,
            softWrap = false
        )
        if (shadeAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = shadeAlpha))
            )
        }
    }
}

@Composable
private fun AmbientSoundSelectorCard(
    soundState: AmbientSoundState,
    onSelectSound: (AmbientSoundType) -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FlipSheetSurface,
        border = BorderStroke(1.dp, FlipSheetBorder),
        shadowElevation = 8.dp,
        modifier = Modifier
            .widthIn(min = 232.dp, max = 276.dp)
            .testTag("ambient_sound_selector")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            AmbientSoundType.entries.forEach { sound ->
                val isSelected = soundState.selectedSound == sound &&
                    (sound == AmbientSoundType.OFF || soundState.isPlaying || soundState.isInterrupted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.RadioButton) { onSelectSound(sound) }
                        .semantics { selected = isSelected }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = sound.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) FlipAccentBlue else Color(0xFFE4ECF5)
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = "Selected",
                            tint = FlipAccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (soundState.isInterrupted && soundState.selectedSound != AmbientSoundType.OFF) {
                Text(
                    text = "Audio paused by system",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF9EB3CB),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(thickness = 1.dp, color = Color(0x266A95C7))
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Volume",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFB4C5D8)
                    )
                    Text(
                        text = "${(soundState.volume * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = Color(0xFFE4ECF5),
                        modifier = Modifier.testTag("ambient_sound_volume_label")
                    )
                }
                Slider(
                    value = soundState.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = FlipAccentBlue,
                        activeTrackColor = FlipAccentBlue,
                        inactiveTrackColor = Color(0xFF1F2D40)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ambient_sound_volume_slider")
                )
            }
        }
    }
}

private fun isSystemReducedMotion(context: Context): Boolean = runCatching {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    )
    scale == 0f
}.getOrDefault(false)
