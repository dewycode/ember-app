package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.SupportExerciseType
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.tabular
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun SupportExerciseSessionScreen(
    exerciseType: SupportExerciseType,
    onBack: () -> Unit,
    onFinished: (durationSeconds: Long, score: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val startMs = remember { System.currentTimeMillis() }
    var elapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            elapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).coerceAtLeast(1L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = EmberColors.PrimaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = exerciseType.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = EmberColors.PrimaryText
                    )
                }
                Text(
                    text = "${elapsedSec}s",
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = EmberColors.PrimaryBright
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (exerciseType) {
                SupportExerciseType.MEMORY_RECALL -> MemoryRecallExercise { score ->
                    onFinished(maxOf(elapsedSec, 15L), score)
                }
                SupportExerciseType.FIND_IT_FAST -> FindItFastExercise { score ->
                    onFinished(maxOf(elapsedSec, 15L), score)
                }
                SupportExerciseType.WORD_SCRAMBLE -> WordScrambleExercise { score ->
                    onFinished(maxOf(elapsedSec, 15L), score)
                }
                SupportExerciseType.STROOP_TEST -> StroopTestExercise { score ->
                    onFinished(maxOf(elapsedSec, 15L), score)
                }
                SupportExerciseType.MATH_BLITZ -> MathBlitzExercise { score ->
                    onFinished(maxOf(elapsedSec, 15L), score)
                }
                SupportExerciseType.PACED_BREATHING -> PacedBreathingExercise {
                    onFinished(maxOf(elapsedSec, 30L), 100L)
                }
                SupportExerciseType.GROUNDING -> GroundingExercise {
                    onFinished(maxOf(elapsedSec, 30L), 100L)
                }
                SupportExerciseType.MEDITATION -> PacedBreathingExercise {
                    onFinished(maxOf(elapsedSec, 60L), 100L)
                }
            }
        }
    }
}

@Composable
private fun MemoryRecallExercise(onComplete: (Long) -> Unit) {
    var round by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }
    var sequence by remember { mutableStateOf(listOf(1, 4, 7)) }
    var highlightedNode by remember { mutableIntStateOf(-1) }
    var showingPattern by remember { mutableStateOf(true) }
    var inputIndex by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Watch the sequence...") }

    LaunchedEffect(round) {
        showingPattern = true
        inputIndex = 0
        val length = 2 + round
        val seq = List(length) { Random.nextInt(0, 9) }
        sequence = seq
        statusText = "Round $round of 3 • Watch carefully"
        delay(500L)
        seq.forEach { cell ->
            highlightedNode = cell
            delay(550L)
            highlightedNode = -1
            delay(220L)
        }
        showingPattern = false
        statusText = "Tap the ${seq.size} nodes in order"
    }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryBright
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Score: $score",
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(18.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (r in 0 until 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    for (c in 0 until 3) {
                        val idx = r * 3 + c
                        val isLit = highlightedNode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isLit) EmberColors.Primary else EmberColors.ElevatedCard)
                                .border(
                                    1.dp,
                                    if (isLit) EmberColors.PrimaryBright else EmberColors.Border,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable(enabled = !showingPattern) {
                                    if (sequence.getOrNull(inputIndex) == idx) {
                                        score += 25
                                        inputIndex += 1
                                        if (inputIndex >= sequence.size) {
                                            if (round >= 3) onComplete(score.toLong())
                                            else round += 1
                                        }
                                    } else {
                                        statusText = "Resetting round—watch the sequence again"
                                        inputIndex = 0
                                        round = round
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = if (isLit) EmberColors.OnPrimaryDark else EmberColors.SecondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindItFastExercise(onComplete: (Long) -> Unit) {
    val numbers = remember { (1..12).shuffled() }
    var nextTarget by remember { mutableIntStateOf(1) }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Tap numbers in order from 1 to 12",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Next target: $nextTarget",
            style = MaterialTheme.typography.titleSmall.tabular(),
            color = EmberColors.SuccessTeal
        )
        Spacer(modifier = Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            numbers.chunked(4).forEach { rowNums ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowNums.forEach { num ->
                        val found = num < nextTarget
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (found) EmberColors.TealContainer else EmberColors.ElevatedCard)
                                .border(
                                    1.dp,
                                    if (found) EmberColors.SuccessTeal.copy(alpha = 0.6f) else EmberColors.Border,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable(enabled = !found) {
                                    if (num == nextTarget) {
                                        if (nextTarget == 12) onComplete(120L)
                                        else nextTarget += 1
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$num",
                                style = MaterialTheme.typography.titleLarge.tabular(),
                                color = if (found) EmberColors.SuccessTeal else EmberColors.PrimaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordScrambleExercise(onComplete: (Long) -> Unit) {
    val words = remember { listOf("ANCHOR", "STEADY", "BREATHE", "CLARITY") }
    var wordIdx by remember { mutableIntStateOf(0) }
    val target = words[wordIdx]
    val scrambled = remember(wordIdx) { target.toList().shuffled() }
    val pickedIndices = remember(wordIdx) { mutableStateListOf<Int>() }
    val guess = pickedIndices.map { scrambled[it] }.joinToString("")

    LaunchedEffect(guess) {
        if (guess == target) {
            delay(300L)
            if (wordIdx + 1 >= words.size) {
                onComplete(100L)
            } else {
                wordIdx += 1
            }
        }
    }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Word ${wordIdx + 1} of ${words.size}",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = EmberColors.Primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Unscramble the calm focus word",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = EmberColors.SecondaryBackground,
            border = BorderStroke(1.dp, EmberColors.Border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = guess.ifEmpty { "_ ".repeat(target.length).trim() },
                style = MaterialTheme.typography.headlineMedium,
                color = if (guess == target) EmberColors.SuccessTeal else EmberColors.PrimaryBright,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            scrambled.forEachIndexed { idx, ch ->
                val used = pickedIndices.contains(idx)
                Surface(
                    onClick = { if (!used) pickedIndices.add(idx) },
                    enabled = !used,
                    shape = RoundedCornerShape(12.dp),
                    color = if (used) EmberColors.SecondaryBackground else EmberColors.ElevatedCard,
                    border = BorderStroke(1.dp, if (used) EmberColors.Border else EmberColors.Primary.copy(alpha = 0.5f)),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = ch.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (used) EmberColors.MutedText else EmberColors.PrimaryText
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        EmberSecondaryButton(
            text = "Clear Letters",
            onClick = { pickedIndices.clear() },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun StroopTestExercise(onComplete: (Long) -> Unit) {
    val palette = remember {
        listOf(
            "OCEAN" to EmberColors.PrimaryBright,
            "TEAL" to EmberColors.SuccessTeal,
            "AMBER" to EmberColors.MilestoneAmber,
            "CORAL" to EmberColors.DangerCoral
        )
    }
    var round by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }
    var wordIndex by remember(round) { mutableIntStateOf(Random.nextInt(palette.size)) }
    var inkIndex by remember(round) {
        val candidate = Random.nextInt(palette.size)
        mutableIntStateOf(if (candidate == wordIndex) (candidate + 1) % palette.size else candidate)
    }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Round $round of 6",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = EmberColors.Primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Tap the INK COLOR of the word, not what it spells.",
            style = MaterialTheme.typography.bodyMedium,
            color = EmberColors.SecondaryText
        )
        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(EmberColors.SecondaryBackground)
                .padding(vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = palette[wordIndex].first,
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = palette[inkIndex].second
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            palette.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEachIndexed { colIdx, (label, color) ->
                        val optionIdx = rowIdx * 2 + colIdx
                        Surface(
                            onClick = {
                                if (optionIdx == inkIndex) score += 20
                                if (round >= 6) onComplete(score.toLong())
                                else round += 1
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = EmberColors.ElevatedCard,
                            border = BorderStroke(1.dp, color.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MathBlitzExercise(onComplete: (Long) -> Unit) {
    var round by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }
    val a = remember(round) { Random.nextInt(12, 48) }
    val b = remember(round) { Random.nextInt(7, 29) }
    val isAdd = remember(round) { round % 2 == 1 }
    val answer = if (isAdd) a + b else a - b
    val choices = remember(round) {
        listOf(answer, answer + 3, answer - 2, answer + 7).distinct().shuffled()
    }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "Prompt $round of 6 • Score $score",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = EmberColors.Primary
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = if (isAdd) "$a + $b = ?" else "$a − $b = ?",
            style = MaterialTheme.typography.displayMedium.tabular(),
            color = EmberColors.PrimaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            choices.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { opt ->
                        EmberSecondaryButton(
                            text = "$opt",
                            onClick = {
                                if (opt == answer) score += 20
                                if (round >= 6) onComplete(score.toLong())
                                else round += 1
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PacedBreathingExercise(onComplete: () -> Unit) {
    val reducedMotion = LocalReducedMotion.current
    var cycle by remember { mutableIntStateOf(1) }
    var phaseLabel by remember { mutableStateOf("Inhale") }
    var phaseSeconds by remember { mutableIntStateOf(4) }
    var targetScale by remember { mutableStateOf(1.18f) }

    LaunchedEffect(cycle) {
        phaseLabel = "Inhale slowly"
        targetScale = 1.22f
        for (s in 4 downTo 1) {
            phaseSeconds = s
            delay(1000L)
        }
        phaseLabel = "Hold gently"
        for (s in 7 downTo 1) {
            phaseSeconds = s
            delay(1000L)
        }
        phaseLabel = "Exhale steady"
        targetScale = 0.82f
        for (s in 8 downTo 1) {
            phaseSeconds = s
            delay(1000L)
        }
        if (cycle < 3) {
            cycle += 1
        }
    }

    val animatedScale by animateFloatAsState(
        targetValue = if (reducedMotion) 1f else targetScale,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 1200),
        label = "breathScale"
    )

    EmberCard(contentPadding = PaddingValues(20.dp)) {
        Text(
            text = "4-7-8 Paced Breathing • Cycle $cycle of 3",
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = EmberColors.SuccessTeal
        )
        Spacer(modifier = Modifier.height(28.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .scale(animatedScale)
                    .clip(CircleShape)
                    .background(EmberColors.PrimaryContainer)
                    .border(2.dp, EmberColors.PrimaryBright, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "$phaseSeconds",
                        style = MaterialTheme.typography.displayMedium.tabular(),
                        color = EmberColors.PrimaryText
                    )
                    Text(
                        text = phaseLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = EmberColors.PrimaryBright
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        EmberPrimaryButton(
            text = "Finish & Log Calm Reset",
            onClick = onComplete,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("breathing_finish_button")
        )
    }
}

@Composable
private fun GroundingExercise(onComplete: () -> Unit) {
    val steps = remember {
        listOf(
            "5 things you can see right now",
            "4 physical surfaces you can touch",
            "3 distinct sounds in the room",
            "2 scents or air qualities you notice",
            "1 steady breath and physical step forward"
        )
    }
    val checked = remember { mutableStateListOf(false, false, false, false, false) }
    val doneCount = checked.count { it }

    EmberCard(contentPadding = PaddingValues(18.dp)) {
        Text(
            text = "5-4-3-2-1 Sensory Grounding",
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText
        )
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { doneCount / 5f },
            color = EmberColors.SuccessTeal,
            trackColor = EmberColors.ElevatedCard,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Spacer(modifier = Modifier.height(14.dp))

        steps.forEachIndexed { idx, prompt ->
            val isDone = checked[idx]
            Surface(
                onClick = { checked[idx] = !isDone },
                shape = RoundedCornerShape(14.dp),
                color = if (isDone) EmberColors.TealContainer else EmberColors.SecondaryBackground,
                border = BorderStroke(
                    1.dp,
                    if (isDone) EmberColors.SuccessTeal.copy(alpha = 0.55f) else EmberColors.Border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isDone) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (isDone) EmberColors.SuccessTeal else EmberColors.MutedText
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmberColors.PrimaryText
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        EmberPrimaryButton(
            text = if (doneCount == 5) "Complete Grounding" else "Complete ($doneCount/5 checked)",
            onClick = onComplete,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
