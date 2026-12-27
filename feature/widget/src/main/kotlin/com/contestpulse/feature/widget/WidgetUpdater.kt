package com.contestpulse.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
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
        val snapshot = repo.getWidgetSnapshot(UserPreferences.WIDGET_MAX_ROWS)
        val nowEpochSec = System.currentTimeMillis() / 1000L
        val zoneId = ZoneId.systemDefault()

        for (widgetId in widgetIds) {
            val views = buildRemoteViews(
                context = context,
                contests = snapshot.contests,
                lastSyncedEpochSec = snapshot.preferences.lastSyncedEpochSec,
                nowEpochSec = nowEpochSec,
                zoneId = zoneId,
                statusOverride = statusOverride,
            )
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildRemoteViews(
        context: Context,
        contests: List<Contest>,
        lastSyncedEpochSec: Long,
        nowEpochSec: Long,
        zoneId: ZoneId,
        statusOverride: String?,
    ): RemoteViews {
        val root = RemoteViews(context.packageName, R.layout.widget_contest_list)

        val subtitle = statusOverride ?: formatUpdatedLabel(lastSyncedEpochSec, zoneId)
        root.setTextViewText(R.id.widget_subtitle, subtitle)

        // Open main app when tapping header
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launchIntent != null) {
            val openAppPending = PendingIntent.getActivity(
                context,
                100,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            root.setOnClickPendingIntent(R.id.widget_header, openAppPending)
        }

        // Refresh button PendingIntent -> non-exported internal receiver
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

        val todayCount = contests.count { it.isHappeningToday(zoneId, nowEpochSec) }
        if (todayCount > 0) {
            root.setViewVisibility(R.id.widget_today_count, View.VISIBLE)
            root.setTextViewText(R.id.widget_today_count, "$todayCount TODAY")
        } else {
            root.setViewVisibility(R.id.widget_today_count, View.GONE)
        }

        root.removeAllViews(R.id.widget_rows_container)

        if (contests.isEmpty()) {
            root.setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
        } else {
            root.setViewVisibility(R.id.widget_empty_text, View.GONE)
            contests.forEachIndexed { index, contest ->
                val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
                val row = RemoteViews(context.packageName, R.layout.widget_contest_row)

                row.setInt(
                    R.id.widget_row_root,
                    "setBackgroundResource",
                    if (isToday) R.drawable.bg_widget_row_today else R.drawable.bg_widget_row_normal,
                )
                row.setTextViewText(R.id.row_platform_badge, contest.platform.shortCode)
                val pillBg = when (contest.platform) {
                    Platform.CODEFORCES -> R.drawable.bg_pill_cf
                    Platform.LEETCODE -> R.drawable.bg_pill_lc
                    Platform.CODECHEF -> R.drawable.bg_pill_cc
                    Platform.ATCODER -> R.drawable.bg_pill_ac
                }
                row.setInt(R.id.row_platform_badge, "setBackgroundResource", pillBg)
                row.setTextViewText(R.id.row_contest_title, contest.title)
                row.setTextViewText(
                    R.id.row_contest_time,
                    "${contest.formattedLocalStart(zoneId, nowEpochSec)} • ${contest.formattedDuration()}",
                )
                row.setViewVisibility(
                    R.id.today_flash_flipper,
                    if (isToday) View.VISIBLE else View.GONE,
                )

                if (SafeUrlValidator.isAllowedContestUrl(contest.url, contest.platform)) {
                    val urlIntent = Intent(Intent.ACTION_VIEW, Uri.parse(contest.url)).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                    }
                    val rowPending = PendingIntent.getActivity(
                        context,
                        200 + index,
                        urlIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    row.setOnClickPendingIntent(R.id.widget_row_root, rowPending)
                }

                root.addView(R.id.widget_rows_container, row)
            }
        }

        return root
    }

    private fun formatUpdatedLabel(lastSyncedEpochSec: Long, zoneId: ZoneId): String {
        if (lastSyncedEpochSec <= 0L) return "Tap refresh to sync"
        val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        val formatted = Instant.ofEpochSecond(lastSyncedEpochSec).atZone(zoneId).format(fmt)
        return "Updated $formatted"
    }
}
