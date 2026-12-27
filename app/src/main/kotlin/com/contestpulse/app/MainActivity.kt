package com.contestpulse.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.contestpulse.app.ui.ContestListScreen
import com.contestpulse.app.ui.ContestListViewModel
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.WidgetIntentContract

private val AmoledColorScheme = darkColorScheme(
    background = Color(0xFF0A0B0E),
    surface = Color(0xFF12141B),
    surfaceVariant = Color(0xFF191C26),
    primary = Color(0xFFFF3B5C),
    onBackground = Color(0xFFF3F4F6),
    onSurface = Color(0xFFF3F4F6),
)

class MainActivity : ComponentActivity() {

    private val viewModel: ContestListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Reject touch events while another app draws an overlay above our window (tapjacking defense)
        window.decorView.filterTouchesWhenObscured = true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        handleWidgetOpenIntent(intent)
        setContent {
            MaterialTheme(colorScheme = AmoledColorScheme) {
                val state by viewModel.uiState.collectAsState()
                ContestListScreen(
                    state = state,
                    onRefresh = { viewModel.refresh(force = true) },
                    onTogglePlatform = { platform -> viewModel.togglePlatform(platform) },
                    onChangeMaxContests = { limit -> viewModel.updateMaxContests(limit) },
                    onSetNotificationsEnabled = { enabled -> viewModel.setNotificationsEnabled(enabled) },
                    onSetReminderLeadMinutes = { mins -> viewModel.setReminderLeadMinutes(mins) },
                    onTogglePlatformNotification = { platform -> viewModel.togglePlatformNotification(platform) },
                    onToggleContestNotification = { contest -> viewModel.toggleContestNotification(contest) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWidgetOpenIntent(intent)
    }

    private fun handleWidgetOpenIntent(incomingIntent: Intent?) {
        val url = incomingIntent?.getStringExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_URL) ?: return
        val rawPlatform = incomingIntent.getStringExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_PLATFORM) ?: return
        incomingIntent.removeExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_URL)
        incomingIntent.removeExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_PLATFORM)

        val platform = Platform.fromWireName(rawPlatform) ?: return
        if (SafeUrlValidator.isAllowedContestUrl(url, platform)) {
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            runCatching { startActivity(browserIntent) }
        }
    }
}
