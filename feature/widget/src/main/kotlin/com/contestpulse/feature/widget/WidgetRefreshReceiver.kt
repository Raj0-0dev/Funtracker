package com.contestpulse.feature.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Non-exported receiver triggered solely by this app's immutable widget PendingIntent.
 * External apps cannot broadcast to this component.
 */
class WidgetRefreshReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REFRESH) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdater.renderAllWidgets(context, statusOverride = "Refreshing...")
                WidgetRefreshWorker.enqueueImmediateSync(context, force = true)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.contestpulse.feature.widget.ACTION_REFRESH"
    }
}
