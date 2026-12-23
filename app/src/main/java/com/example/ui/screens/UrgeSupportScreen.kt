package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.Spellcheck
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.model.SupportExerciseType
import com.example.ui.components.EmberBrandMark
import com.example.ui.components.EmberCard
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme

private data class SupportCardSpec(
    val type: SupportExerciseType,
    val icon: ImageVector,
    val accent: Color,
    val subtleBg: Color
)

@Composable
fun UrgeSupportScreen(
    onBack: () -> Unit,
    onSelectExercise: (SupportExerciseType) -> Unit,
    onOpenMeditation: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val cards = listOf(
        SupportCardSpec(SupportExerciseType.MEMORY_RECALL, Icons.Outlined.GridView, EmberColors.PrimaryBright, EmberColors.PrimaryContainer),
        SupportCardSpec(SupportExerciseType.FIND_IT_FAST, Icons.Outlined.CenterFocusWeak, EmberColors.SuccessTeal, EmberColors.TealContainer),
        SupportCardSpec(SupportExerciseType.WORD_SCRAMBLE, Icons.Outlined.Spellcheck, EmberColors.SecondaryBlue, EmberColors.ElevatedCard),
        SupportCardSpec(SupportExerciseType.STROOP_TEST, Icons.Outlined.Palette, EmberColors.MilestoneAmber, EmberColors.AmberContainer),
        SupportCardSpec(SupportExerciseType.MATH_BLITZ, Icons.Outlined.Calculate, EmberColors.Primary, EmberColors.PrimaryContainer),
        SupportCardSpec(SupportExerciseType.PACED_BREATHING, Icons.Outlined.Air, EmberColors.SuccessTeal, EmberColors.TealContainer),
        SupportCardSpec(SupportExerciseType.GROUNDING, Icons.Outlined.Landscape, EmberColors.PrimaryBright, EmberColors.ElevatedCard)
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(EmberColors.Background, EmberColors.SecondaryBackground, EmberColors.Background)
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("urge_support_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = EmberColors.PrimaryText
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                EmberBrandMark(size = 24.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "URGE SUPPORT",
                    style = MaterialTheme.typography.labelLarge,
                    color = EmberColors.Primary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Take a moment.",
                style = MaterialTheme.typography.displayMedium,
                color = EmberColors.PrimaryText
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "You can pause and choose your next step.",
                style = MaterialTheme.typography.bodyLarge,
                color = EmberColors.SecondaryText
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 2-Column Grid of the 7 Activity Cards
            val rows = cards.chunked(2)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        pair.forEach { item ->
                            SupportActivityCard(
                                spec = item,
                                onClick = { onSelectExercise(item.type) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Guided Meditation Link
            EmberCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("urge_support_meditation_card"),
                containerColor = EmberColors.ElevatedCard,
                borderColor = EmberColors.SuccessTeal.copy(alpha = 0.45f),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp),
                onClick = onOpenMeditation
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(EmberColors.TealContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SelfImprovement,
                            contentDescription = null,
                            tint = EmberColors.SuccessTeal,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Guided Meditation Library",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmberColors.PrimaryText
                        )
                        Text(
                            text = "Quiet timed mindfulness sessions to settle urges.",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = "Open Guided Meditation",
                        tint = EmberColors.SuccessTeal
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            EmberCard(
                containerColor = EmberColors.SecondaryBackground,
                borderColor = EmberColors.Border,
                cornerRadius = 16.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = null,
                        tint = EmberColors.MutedText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "EMBER is a self-control tool and is not a replacement for professional, medical, or trusted human support.",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmberColors.SecondaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SupportActivityCard(
    spec: SupportCardSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    EmberCard(
        modifier = modifier.testTag("support_card_${spec.type.name.lowercase()}"),
        containerColor = EmberColors.Card,
        borderColor = spec.accent.copy(alpha = 0.35f),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(spec.subtleBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = spec.accent,
                    modifier = Modifier.size(20.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EmberColors.SecondaryBackground,
                border = BorderStroke(1.dp, EmberColors.Border)
            ) {
                Text(
                    text = spec.type.durationLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = EmberColors.SecondaryText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = spec.type.title,
            style = MaterialTheme.typography.titleMedium,
            color = EmberColors.PrimaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = spec.type.description,
            style = MaterialTheme.typography.bodySmall,
            color = EmberColors.SecondaryText,
            minLines = 2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF07131F, widthDp = 393)
@Composable
private fun UrgeSupportPreview() {
    EmberTheme {
        UrgeSupportScreen(onBack = {}, onSelectExercise = {})
    }
}
