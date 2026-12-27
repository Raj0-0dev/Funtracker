package com.contestpulse.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.UserPreferences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object WidgetUpdater {

    suspend fun renderAllWidgets(
        context: Context,
        statusOverride: String? = null,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val componentName = ComponentName(context, ContestWidgetProvider::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)
        if (widgetIds.isEmpty()) return

        val repo = DataModuleContainer.repository(context)
        val snapshot = repo.getAllEnabledContestsForWidget()
        val nowEpochSec = System.currentTimeMillis() / 1000L
        val zoneId = ZoneId.systemDefault()

        for (widgetId in widgetIds) {
            val views = buildRemoteViews(
                context = context,
                contests = snapshot.contests,
                prefs = snapshot.preferences,
                nowEpochSec = nowEpochSec,
                zoneId = zoneId,
                statusOverride = statusOverride,
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
        appWidgetManager.notifyAppWidgetViewDataChanged(widgetIds, R.id.widget_list_view)
    }

    private fun buildRemoteViews(
        context: Context,
        contests: List<Contest>,
        prefs: UserPreferences,
        nowEpochSec: Long,
        zoneId: ZoneId,
        statusOverride: String?,
    ): RemoteViews {
        val root = RemoteViews(context.packageName, R.layout.widget_contest_list)

        val subtitle = statusOverride ?: formatUpdatedLabel(prefs.lastSyncedEpochSec, zoneId)
        root.setTextViewText(R.id.widget_subtitle, subtitle)

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launchIntent != null) {
            val openAppPending = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            root.setOnClickPendingIntent(R.id.widget_header, openAppPending)

            // Explicit Activity PendingIntent template required for Android 14+ ListView item clicks
            val templateIntent = Intent(launchIntent)
            val templatePending = PendingIntent.getActivity(
                context,
                300,
                templateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            root.setPendingIntentTemplate(R.id.widget_list_view, templatePending)
        }

        val refreshIntent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = WidgetRefreshReceiver.ACTION_REFRESH
        }
        val refreshPending = PendingIntent.getBroadcast(
            context,
            101,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        root.setOnClickPendingIntent(R.id.btn_widget_refresh, refreshPending)

        val activeTab = prefs.widgetSelectedPlatform?.takeIf { it in prefs.enabledPlatforms }
        bindPlatformTabs(context, root, prefs.enabledPlatforms, activeTab)

        val todayCount = contests.count { it.isHappeningToday(zoneId, nowEpochSec) }
        if (todayCount > 0) {
            root.setViewVisibility(R.id.widget_header_today_flipper, View.VISIBLE)
            root.setViewVisibility(R.id.widget_today_empty_pill, View.GONE)
            val label = if (todayCount == 1) "1 TODAY" else "$todayCount TODAY"
            root.setTextViewText(R.id.widget_today_count_on, label)
            root.setTextViewText(R.id.widget_today_count_off, label)
        } else {
            root.setViewVisibility(R.id.widget_header_today_flipper, View.GONE)
            root.setViewVisibility(R.id.widget_today_empty_pill, View.VISIBLE)
        }

        val serviceIntent = Intent(context, ContestWidgetService::class.java)
        root.setRemoteAdapter(R.id.widget_list_view, serviceIntent)
        root.setEmptyView(R.id.widget_list_view, R.id.widget_empty_text)

        return root
    }

    private fun bindPlatformTabs(
        context: Context,
        root: RemoteViews,
        enabledPlatforms: Set<Platform>,
        selected: Platform?,
    ) {
        bindTab(context, root, R.id.tab_all, null, selected == null, visible = true, reqCode = 110)
        bindTab(context, root, R.id.tab_cf, Platform.CODEFORCES, selected == Platform.CODEFORCES, Platform.CODEFORCES in enabledPlatforms, reqCode = 111)
        bindTab(context, root, R.id.tab_lc, Platform.LEETCODE, selected == Platform.LEETCODE, Platform.LEETCODE in enabledPlatforms, reqCode = 112)
        bindTab(context, root, R.id.tab_cc, Platform.CODECHEF, selected == Platform.CODECHEF, Platform.CODECHEF in enabledPlatforms, reqCode = 113)
        bindTab(context, root, R.id.tab_ac, Platform.ATCODER, selected == Platform.ATCODER, Platform.ATCODER in enabledPlatforms, reqCode = 114)
    }

    private fun bindTab(
        context: Context,
        root: RemoteViews,
        viewId: Int,
        platform: Platform?,
        isSelected: Boolean,
        visible: Boolean,
        reqCode: Int,
    ) {
        root.setViewVisibility(viewId, if (visible) View.VISIBLE else View.GONE)
        if (!visible) return

        root.setInt(
            viewId,
            "setBackgroundResource",
            if (isSelected) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected,
        )
        root.setTextColor(viewId, if (isSelected) Color.BLACK else Color.parseColor("#94A3B8"))

        val intent = Intent(context, WidgetRefreshReceiver::class.java).apply {
            action = WidgetRefreshReceiver.ACTION_SELECT_PLATFORM
            putExtra(WidgetRefreshReceiver.EXTRA_PLATFORM, platform?.name)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        root.setOnClickPendingIntent(viewId, pending)
    }

    private fun formatUpdatedLabel(lastSyncedEpochSec: Long, zoneId: ZoneId): String {
        if (lastSyncedEpochSec <= 0L) return "Tap refresh to sync"
        val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val formatted = Instant.ofEpochSecond(lastSyncedEpochSec).atZone(zoneId).format(fmt)
        return "Updated $formatted"
    }
}
