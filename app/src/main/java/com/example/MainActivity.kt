package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.fragment.app.FragmentActivity
import com.example.data.commitment.AndroidProtectionNotifier
import com.example.ui.EmberAppRoot

class MainActivity : FragmentActivity() {
    private val pendingOpenRoute = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingRoute(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            EmberAppRoot(
                pendingOpenRoute = pendingOpenRoute.value,
                onPendingOpenRouteConsumed = { pendingOpenRoute.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingRoute(intent)
    }

    private fun handleIncomingRoute(intent: Intent?) {
        val route = intent?.getStringExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE)
        if (!route.isNullOrBlank()) {
            pendingOpenRoute.value = route
            intent.removeExtra(AndroidProtectionNotifier.EXTRA_OPEN_ROUTE)
        }
    }
}
