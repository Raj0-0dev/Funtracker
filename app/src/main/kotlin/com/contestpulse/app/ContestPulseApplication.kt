package com.contestpulse.app

import android.app.Application
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.feature.notifications.ContestReminderScheduler
import com.contestpulse.feature.widget.WidgetRefreshWorker

class ContestPulseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DataModuleContainer.init(
            context = this,
            staticFeedUrl = BuildConfig.STATIC_FEED_URL,
            onContestsSynced = { appCtx ->
                ContestReminderScheduler.reschedule(appCtx)
            },
        )
        WidgetRefreshWorker.ensurePeriodicSync(this)
    }
}
