package com.contestpulse.feature.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.core.model.Platform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Non-exported receiver triggered solely by this app's immutable widget PendingIntents.
 * External apps cannot broadcast to this component.
 */
class WidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val prefsRepo = DataModuleContainer.preferencesRepository(context)
                when (intent.action) {
                    ACTION_REFRESH -> {
                        WidgetUpdater.renderAllWidgets(context, statusOverride = "Refreshing...")
                        WidgetRefreshWorker.enqueueImmediateSync(context, force = true)
                    }
                    ACTION_SELECT_PLATFORM -> {
                        val rawPlatform = intent.getStringExtra(EXTRA_PLATFORM)
                        val selected = rawPlatform?.let { Platform.fromWireName(it) }
                        prefsRepo.setWidgetSelectedPlatform(selected)
                        WidgetUpdater.renderAllWidgets(context)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.contestpulse.feature.widget.ACTION_REFRESH"
        const val ACTION_SELECT_PLATFORM = "com.contestpulse.feature.widget.ACTION_SELECT_PLATFORM"
        const val EXTRA_PLATFORM = "extra_platform"
    }
}
