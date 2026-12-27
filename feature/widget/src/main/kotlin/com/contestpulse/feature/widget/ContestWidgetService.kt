package com.contestpulse.feature.widget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.WidgetIntentContract
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

class ContestWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        ContestRemoteViewsFactory(applicationContext)
}

private sealed interface WidgetListRow {
    val stableId: Long

    data class SectionHeader(
        val platform: Platform,
        val count: Int,
    ) : WidgetListRow {
        override val stableId: Long = ("header:" + platform.name).hashCode().toLong()
    }

    data class CardPair(
        val left: Contest,
        val right: Contest?,
    ) : WidgetListRow {
        override val stableId: Long = ("pair:" + left.id + ":" + (right?.id ?: "")).hashCode().toLong()
    }
}

private class ContestRemoteViewsFactory(
    private val context: Context,
) : RemoteViewsService.RemoteViewsFactory {

    private val platformOrder = listOf(
        Platform.CODEFORCES,
        Platform.LEETCODE,
        Platform.CODECHEF,
        Platform.ATCODER,
    )

    private var rows: List<WidgetListRow> = emptyList()
    private var nowEpochSec: Long = 0L
    private var zoneId: ZoneId = ZoneId.systemDefault()

    override fun onCreate() = Unit

    override fun onDataSetChanged() {
        nowEpochSec = System.currentTimeMillis() / 1000L
        zoneId = ZoneId.systemDefault()

        val snapshot = runBlocking {
            DataModuleContainer.repository(context).getAllEnabledContestsForWidget()
        }
        val prefs = snapshot.preferences
        val grouped = snapshot.contests.groupBy { it.platform }
        val activeTab = prefs.widgetSelectedPlatform?.takeIf { it in prefs.enabledPlatforms }

        val targetPlatforms = if (activeTab != null) {
            listOf(activeTab)
        } else {
            platformOrder.filter { it in prefs.enabledPlatforms }
        }

        val built = ArrayList<WidgetListRow>()
        for (platform in targetPlatforms) {
            val list = grouped[platform].orEmpty()
            built.add(WidgetListRow.SectionHeader(platform = platform, count = list.size))
            list.chunked(2).forEach { pair ->
                built.add(WidgetListRow.CardPair(left = pair[0], right = pair.getOrNull(1)))
            }
        }
        rows = built
    }

    override fun onDestroy() {
        rows = emptyList()
    }

    override fun getCount(): Int = rows.size

    override fun getViewTypeCount(): Int = 2

    override fun hasStableIds(): Boolean = true

    override fun getItemId(position: Int): Long = rows.getOrNull(position)?.stableId ?: position.toLong()

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewAt(position: Int): RemoteViews {
        val item = rows.getOrNull(position)
            ?: return RemoteViews(context.packageName, R.layout.widget_list_section_header)

        return when (item) {
            is WidgetListRow.SectionHeader -> buildHeaderView(item)
            is WidgetListRow.CardPair -> buildCardPairView(item)
        }
    }

    private fun buildHeaderView(item: WidgetListRow.SectionHeader): RemoteViews {
        val view = RemoteViews(context.packageName, R.layout.widget_list_section_header)
        view.setTextViewText(R.id.section_platform_badge, item.platform.shortCode)
        view.setInt(R.id.section_platform_badge, "setBackgroundResource", badgeDrawable(item.platform))
        val countLabel = if (item.count == 0) {
            "${item.platform.displayName} • None upcoming"
        } else {
            "${item.platform.displayName} • ${item.count}"
        }
        view.setTextViewText(R.id.section_platform_title, countLabel)
        return view
    }

    private fun buildCardPairView(item: WidgetListRow.CardPair): RemoteViews {
        val view = RemoteViews(context.packageName, R.layout.widget_list_card_pair)
        bindCard(
            view = view,
            cardId = R.id.card_left,
            titleId = R.id.card_left_title,
            timeId = R.id.card_left_time,
            todayBadgeId = R.id.card_left_today_badge,
            contest = item.left,
        )

        if (item.right != null) {
            view.setViewVisibility(R.id.card_spacer, View.VISIBLE)
            view.setViewVisibility(R.id.card_right, View.VISIBLE)
            bindCard(
                view = view,
                cardId = R.id.card_right,
                titleId = R.id.card_right_title,
                timeId = R.id.card_right_time,
                todayBadgeId = R.id.card_right_today_badge,
                contest = item.right,
            )
        } else {
            view.setViewVisibility(R.id.card_spacer, View.GONE)
            view.setViewVisibility(R.id.card_right, View.GONE)
        }
        return view
    }

    private fun bindCard(
        view: RemoteViews,
        cardId: Int,
        titleId: Int,
        timeId: Int,
        todayBadgeId: Int,
        contest: Contest,
    ) {
        val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
        val daysUntil = contest.daysUntilStart(zoneId, nowEpochSec)
        view.setInt(
            cardId,
            "setBackgroundResource",
            if (isToday) R.drawable.bg_widget_row_today else R.drawable.bg_widget_row_normal,
        )
        view.setTextViewText(titleId, contest.title)
        view.setTextViewText(
            timeId,
            "${contest.formattedShortDayAndTime(zoneId, nowEpochSec)} • ${contest.formattedDuration()}",
        )
        view.setViewVisibility(todayBadgeId, View.VISIBLE)
        view.setTextViewText(todayBadgeId, contest.formattedCornerBadge(zoneId, nowEpochSec))
        when {
            isToday -> {
                view.setInt(todayBadgeId, "setBackgroundResource", R.drawable.bg_today_flash_on)
                view.setTextColor(todayBadgeId, android.graphics.Color.WHITE)
            }
            daysUntil in 1L..2L -> {
                view.setInt(todayBadgeId, "setBackgroundResource", R.drawable.bg_soon_pill)
                view.setTextColor(todayBadgeId, android.graphics.Color.parseColor("#FDE68A"))
            }
            else -> {
                view.setInt(todayBadgeId, "setBackgroundResource", R.drawable.bg_date_pill)
                view.setTextColor(todayBadgeId, android.graphics.Color.parseColor("#F1F5F9"))
            }
        }

        if (SafeUrlValidator.isAllowedContestUrl(contest.url, contest.platform)) {
            val fillIn = Intent().apply {
                putExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_URL, contest.url)
                putExtra(WidgetIntentContract.EXTRA_OPEN_CONTEST_PLATFORM, contest.platform.name)
            }
            view.setOnClickFillInIntent(cardId, fillIn)
        }
    }

    private fun badgeDrawable(platform: Platform): Int = when (platform) {
        Platform.CODEFORCES -> R.drawable.bg_pill_cf
        Platform.LEETCODE -> R.drawable.bg_pill_lc
        Platform.CODECHEF -> R.drawable.bg_pill_cc
        Platform.ATCODER -> R.drawable.bg_pill_ac
    }
}
