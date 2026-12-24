package com.example.ui.screens

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.data.accountability.AccountabilityNotifier
import com.example.data.commitment.AndroidProtectionNotifier
import com.example.data.commitment.EmberAccessibilityService
import com.example.ui.components.EmberCard
import com.example.ui.components.EmberPrimaryButton
import com.example.ui.components.EmberSecondaryButton
import com.example.ui.theme.EmberColors
import com.example.ui.theme.EmberTheme

/**
 * Lightweight, Play-policy-friendly blocking screen displayed when Telegram Search is detected.
 * Does NOT require SYSTEM_ALERT_WINDOW and never falsely claims the search screen was closed
 * if returning automatically is not reliable.
 */
class TelegramSearchBlockActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        val initialBackSucceeded = intent?.getBooleanExtra(EXTRA_BACK_ACTION_ATTEMPTED, false) == true

        setContent {
            EmberTheme {
                var fallbackMessage by remember {
                    mutableStateOf(
                        if (initialBackSucceeded) {
                            "WILLGUARD asked Telegram to close the search view before showing this notice. If search is still open when you return, press Back once inside Telegram."
                        } else {
                            "WILLGUARD could not automatically close Telegram's search screen on this device. Tap Return and press Back once inside Telegram to return to your chats."
                        }
                    )
                }

                TelegramSearchBlockedContent(
                    fallbackNote = fallbackMessage,
                    onReturn = {
                        // Also try a single best-effort back action before finishing if needed.
                        EmberAccessibilityService.requestBestEffortBack()
                        finish()
                    },
                    onOpenEmberSettings = {
                        val openEmber = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(
                                AndroidProtectionNotifier.EXTRA_OPEN_ROUTE,
                                AccountabilityNotifier.ROUTE_ACCOUNTABILITY
                            )
                        }
                        startActivity(openEmber)
                        finish()
                    }
                )
            }
        }
    }

    companion object {
        const val EXTRA_BACK_ACTION_ATTEMPTED = "extra_back_action_attempted"
    }
}

@Composable
private fun TelegramSearchBlockedContent(
    fallbackNote: String,
    onReturn: () -> Unit,
    onOpenEmberSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EmberColors.Background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        EmberCard(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .testTag("telegram_search_block_card"),
            containerColor = EmberColors.ElevatedCard,
            borderColor = EmberColors.Primary.copy(alpha = 0.55f),
            contentPadding = PaddingValues(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(EmberColors.PrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SearchOff,
                        contentDescription = null,
                        tint = EmberColors.PrimaryBright,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Telegram Search Restricted",
                    style = MaterialTheme.typography.headlineSmall,
                    color = EmberColors.PrimaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Telegram Search is restricted by your WILLGUARD protection settings. Your normal chats, channels, and calls remain available.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = EmberColors.SecondaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = EmberColors.SecondaryBackground,
                    border = BorderStroke(1.dp, EmberColors.Border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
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
                            text = fallbackNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = EmberColors.SecondaryText
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                EmberPrimaryButton(
                    text = "Return",
                    onClick = onReturn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telegram_block_return_button")
                )
                Spacer(modifier = Modifier.height(10.dp))
                EmberSecondaryButton(
                    text = "Open WILLGUARD Accountability Settings",
                    onClick = onOpenEmberSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("telegram_block_open_settings_button")
                )
            }
        }
    }
}
