package com.contestpulse.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.contestpulse.app.ui.ContestListScreen
import com.contestpulse.app.ui.ContestListViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: ContestListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Reject touch events while another app draws an overlay above our window (tapjacking defense)
        window.decorView.filterTouchesWhenObscured = true
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val state by viewModel.uiState.collectAsState()
                ContestListScreen(
                    state = state,
                    onRefresh = { viewModel.refresh(force = true) },
                    onTogglePlatform = { platform -> viewModel.togglePlatform(platform) },
                    onChangeMaxContests = { limit -> viewModel.updateMaxContests(limit) },
                    onSetNotificationsEnabled = { enabled -> viewModel.setNotificationsEnabled(enabled) },
                    onSetReminderLeadMinutes = { mins -> viewModel.setReminderLeadMinutes(mins) },
                )
            }
        }
    }
}
