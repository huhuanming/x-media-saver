package com.xmediasaver.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xmediasaver.app.ui.MainScreen
import com.xmediasaver.app.ui.MainViewModel
import com.xmediasaver.app.ui.theme.XMediaSaverTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        val apkUpdater = (application as PlumeApplication).apkUpdater

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = state.darkThemeOverride ?: isSystemInDarkTheme()
            XMediaSaverTheme(darkTheme = darkTheme) {
                MainScreen(
                    viewModel = viewModel,
                    apkUpdater = apkUpdater,
                    isDarkTheme = darkTheme
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        (application as PlumeApplication).apkUpdater.check(automatic = true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!shared.isNullOrBlank()) {
                viewModel.handleIncomingSharedText(shared)
            }
        }
    }
}
