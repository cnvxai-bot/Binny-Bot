package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.ai.configureAppCheck
import com.example.data.notifications.WorkspaceNotificationHelper
import com.example.ui.components.WithSafeTextToolbar
import com.example.ui.navigation.BinnyLabApp
import com.example.ui.theme.BinnyLabTheme

class MainActivity : ComponentActivity() {
    private var launchThreadId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels
        configureAppCheck(this, intent)
        launchThreadId = intent?.getStringExtra(WorkspaceNotificationHelper.EXTRA_THREAD_ID)

        // STEP 2: Dark edge-to-edge system bars matching #111114 surface
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        // STEP 3: Render Compose UI
        setContent {
            BinnyLabTheme {
                WithSafeTextToolbar {
                    BinnyLabApp(
                        initialThreadId = launchThreadId,
                        onConsumedInitialThread = { launchThreadId = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val threadId = intent.getStringExtra(WorkspaceNotificationHelper.EXTRA_THREAD_ID)
        if (!threadId.isNullOrBlank()) {
            launchThreadId = threadId
        }
    }
}
