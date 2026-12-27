package com.contestpulse.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.UserPreferences
import com.contestpulse.feature.notifications.ContestNotificationHelper
import com.contestpulse.feature.widget.WidgetPinHelper
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AmoledBlack = Color(0xFF0A0B0E)
private val ObsidianCard = Color(0xFF12141B)
private val ObsidianSurface = Color(0xFF191C26)
private val ObsidianBorder = Color(0xFF262B38)
private val TodayCardBg = Color(0xFF1B0B11)
private val TodayAccent = Color(0xFFFF3B5C)
private val TextPrimary = Color(0xFFF3F4F6)
private val TextSecondary = Color(0xFF94A3B8)

private enum class FeedViewMode { BY_PLATFORM, TIMELINE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContestListScreen(
    state: ContestUiState,
    onRefresh: () -> Unit,
    onTogglePlatform: (Platform) -> Unit,
    onChangeMaxContests: (Int) -> Unit,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetReminderLeadMinutes: (Int) -> Unit,
) {
    val context = LocalContext.current
    val nowEpochSec = System.currentTimeMillis() / 1000L
    val zoneId = ZoneId.systemDefault()
    val pinSupported = WidgetPinHelper.isPinSupported(context)

    var showPreferences by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(FeedViewMode.BY_PLATFORM) }
    var permissionDeniedHint by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDeniedHint = !granted
        onSetNotificationsEnabled(granted)
    }

    val pulseAlpha = rememberTodayPulseAlpha()

    Scaffold(
        containerColor = AmoledBlack,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AmoledBlack,
                    titleContentColor = TextPrimary,
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TrophyPulseBadge(pulseAlpha = pulseAlpha)
                        Column {
                            Text(
                                text = "ContestPulse",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            Text(
                                text = buildSyncSubtitle(state.lastSyncedEpochSec, state.sourceLabel, zoneId),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showPreferences = !showPreferences }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Preferences",
                            tint = if (showPreferences) TodayAccent else Color(0xFFD1D5DB),
                        )
                    }
                    if (pinSupported) {
                        IconButton(onClick = { WidgetPinHelper.requestPinWidget(context) }) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = "Add widget to home screen",
                                tint = Color(0xFFD1D5DB),
                            )
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh contests",
                            tint = Color(0xFFD1D5DB),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AmoledBlack)
                .padding(innerPadding),
        ) {
            if (state.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = TodayAccent,
                    trackColor = ObsidianCard,
                )
            }

            // View mode + Platform filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ViewModePill(
                    label = "By Platform",
                    selected = viewMode == FeedViewMode.BY_PLATFORM,
                    onClick = { viewMode = FeedViewMode.BY_PLATFORM },
                )
                ViewModePill(
                    label = "Timeline",
                    selected = viewMode == FeedViewMode.TIMELINE,
                    onClick = { viewMode = FeedViewMode.TIMELINE },
                )
            }

            PlatformFilterBar(
                enabledPlatforms = state.enabledPlatforms,
                onTogglePlatform = onTogglePlatform,
            )

            AnimatedVisibility(visible = showPreferences) {
                PreferencesPanel(
                    currentLimit = state.maxUpcomingContests,
                    notificationsEnabled = state.notificationsEnabled,
                    leadMinutes = state.reminderLeadMinutes,
                    permissionDeniedHint = permissionDeniedHint,
                    onChangeLimit = onChangeMaxContests,
                    onToggleReminders = { wantEnabled ->
                        if (!wantEnabled) {
                            permissionDeniedHint = false
                            onSetNotificationsEnabled(false)
                        } else if (
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !ContestNotificationHelper.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            permissionDeniedHint = false
                            onSetNotificationsEnabled(true)
                        }
                    },
                    onSelectLeadMinutes = onSetReminderLeadMinutes,
                )
            }

            state.errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = Color(0xFFFF8FA3),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            val allPlatformContests = state.contestsByPlatform.values.flatten()
            if (allPlatformContests.isEmpty() && state.contests.isEmpty() && !state.isRefreshing) {
                EmptyScheduleState(onRefresh = onRefresh)
            } else if (viewMode == FeedViewMode.BY_PLATFORM) {
                GroupedPlatformFeed(
                    contestsByPlatform = state.contestsByPlatform,
                    enabledPlatforms = state.enabledPlatforms,
                    nowEpochSec = nowEpochSec,
                    zoneId = zoneId,
                    pulseAlpha = pulseAlpha,
                    context = context,
                )
            } else {
                TimelineFeed(
                    contests = state.contests,
                    nowEpochSec = nowEpochSec,
                    zoneId = zoneId,
                    pulseAlpha = pulseAlpha,
                    context = context,
                )
            }
        }
    }
}

@Composable
private fun rememberTodayPulseAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "todayPulse")
    val anim by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "todayBadgeAlpha",
    )
    return anim
}

@Composable
private fun TrophyPulseBadge(pulseAlpha: Float) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianCard,
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.size(34.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
        ) {
            val w = size.width
            val h = size.height
            fun x(pct: Float) = w * pct
            fun y(pct: Float) = h * pct

            // Handles
            val leftHandle = Path().apply {
                moveTo(x(0.24f), y(0.22f))
                lineTo(x(0.10f), y(0.22f))
                cubicTo(x(0.06f), y(0.22f), x(0.05f), y(0.26f), x(0.05f), y(0.32f))
                cubicTo(x(0.05f), y(0.42f), x(0.12f), y(0.48f), x(0.24f), y(0.48f))
            }
            val rightHandle = Path().apply {
                moveTo(x(0.76f), y(0.22f))
                lineTo(x(0.90f), y(0.22f))
                cubicTo(x(0.94f), y(0.22f), x(0.95f), y(0.26f), x(0.95f), y(0.32f))
                cubicTo(x(0.95f), y(0.42f), x(0.88f), y(0.48f), x(0.76f), y(0.48f))
            }
            drawPath(leftHandle, color = TextSecondary, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))
            drawPath(rightHandle, color = TextSecondary, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))

            // Cup body
            val cup = Path().apply {
                moveTo(x(0.24f), y(0.14f))
                lineTo(x(0.76f), y(0.14f))
                lineTo(x(0.72f), y(0.50f))
                cubicTo(x(0.70f), y(0.64f), x(0.61f), y(0.72f), x(0.50f), y(0.72f))
                cubicTo(x(0.39f), y(0.72f), x(0.30f), y(0.64f), x(0.28f), y(0.50f))
                close()
            }
            drawPath(cup, color = ObsidianSurface)
            drawPath(
                cup,
                color = TextPrimary,
                style = Stroke(width = w * 0.09f, join = StrokeJoin.Round),
            )

            // Stem & base
            drawLine(
                color = TextPrimary,
                start = Offset(x(0.50f), y(0.72f)),
                end = Offset(x(0.50f), y(0.92f)),
                strokeWidth = w * 0.09f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = TextPrimary,
                start = Offset(x(0.30f), y(0.93f)),
                end = Offset(x(0.70f), y(0.93f)),
                strokeWidth = w * 0.09f,
                cap = StrokeCap.Round,
            )

            // Blinking crimson ECG pulse wave inside the cup
            val ecg = Path().apply {
                moveTo(x(0.32f), y(0.41f))
                lineTo(x(0.41f), y(0.41f))
                lineTo(x(0.46f), y(0.25f))
                lineTo(x(0.54f), y(0.56f))
                lineTo(x(0.59f), y(0.41f))
                lineTo(x(0.68f), y(0.41f))
            }
            drawPath(
                ecg,
                color = TodayAccent.copy(alpha = pulseAlpha * 0.35f),
                style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                ecg,
                color = TodayAccent.copy(alpha = pulseAlpha),
                style = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

@Composable
private fun ViewModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TextPrimary else ObsidianCard,
        border = if (selected) null else BorderStroke(1.dp, ObsidianBorder),
    ) {
        Text(
            text = label,
            color = if (selected) AmoledBlack else TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun GroupedPlatformFeed(
    contestsByPlatform: Map<Platform, List<Contest>>,
    enabledPlatforms: Set<Platform>,
    nowEpochSec: Long,
    zoneId: ZoneId,
    pulseAlpha: Float,
    context: Context,
) {
    val orderedPlatforms = listOf(
        Platform.CODEFORCES,
        Platform.LEETCODE,
        Platform.CODECHEF,
        Platform.ATCODER,
    ).filter { it in enabledPlatforms }

    val todayContests = orderedPlatforms
        .flatMap { contestsByPlatform[it].orEmpty() }
        .filter { it.isHappeningToday(zoneId, nowEpochSec) }
        .sortedBy { it.startTimeEpochSec }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (todayContests.isNotEmpty()) {
            item(key = "today_spotlight") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(TodayAccent.copy(alpha = pulseAlpha)),
                        )
                        Text(
                            text = "HAPPENING TODAY",
                            color = TodayAccent,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(todayContests, key = { "today_${it.id}" }) { contest ->
                            HorizontalContestCard(
                                contest = contest,
                                isToday = true,
                                pulseAlpha = pulseAlpha,
                                nowEpochSec = nowEpochSec,
                                zoneId = zoneId,
                                showPlatformPill = true,
                                onOpenContest = { openContestUrl(context, contest) },
                                onAddToCalendar = { openCalendarInsert(context, contest) },
                            )
                        }
                    }
                }
            }
        }

        items(orderedPlatforms, key = { it.name }) { platform ->
            val list = contestsByPlatform[platform].orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(platform.accentColorHex)),
                        )
                        Text(
                            text = platform.displayName,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Surface(
                        color = ObsidianSurface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, ObsidianBorder),
                    ) {
                        Text(
                            text = "${list.size} upcoming",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                if (list.isEmpty()) {
                    Text(
                        text = "No upcoming ${platform.displayName} contests scheduled right now.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(list, key = { it.id }) { contest ->
                            val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
                            HorizontalContestCard(
                                contest = contest,
                                isToday = isToday,
                                pulseAlpha = pulseAlpha,
                                nowEpochSec = nowEpochSec,
                                zoneId = zoneId,
                                showPlatformPill = false,
                                onOpenContest = { openContestUrl(context, contest) },
                                onAddToCalendar = { openCalendarInsert(context, contest) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineFeed(
    contests: List<Contest>,
    nowEpochSec: Long,
    zoneId: ZoneId,
    pulseAlpha: Float,
    context: Context,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(contests, key = { it.id }) { contest ->
            val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
            TimelineContestCard(
                contest = contest,
                isToday = isToday,
                pulseAlpha = pulseAlpha,
                nowEpochSec = nowEpochSec,
                zoneId = zoneId,
                onOpenContest = { openContestUrl(context, contest) },
                onAddToCalendar = { openCalendarInsert(context, contest) },
            )
        }
    }
}

@Composable
private fun HorizontalContestCard(
    contest: Contest,
    isToday: Boolean,
    pulseAlpha: Float,
    nowEpochSec: Long,
    zoneId: ZoneId,
    showPlatformPill: Boolean,
    onOpenContest: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    Card(
        modifier = Modifier
            .width(264.dp)
            .clickable(onClick = onOpenContest),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) TodayCardBg else ObsidianCard,
        ),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = if (isToday) TodayAccent.copy(alpha = pulseAlpha) else ObsidianBorder,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showPlatformPill) {
                        Surface(
                            color = Color(contest.platform.accentColorHex),
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = contest.platform.shortCode,
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (isToday) {
                        Surface(
                            color = TodayAccent,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.alpha(pulseAlpha),
                        ) {
                            Text(
                                text = if (contest.isLive(nowEpochSec)) "LIVE NOW" else "TODAY",
                                color = TextPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Text(
                            text = contest.formattedDuration(),
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                IconButton(
                    onClick = onAddToCalendar,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = "Add to calendar",
                        tint = TextSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = contest.title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = contest.formattedLocalStart(zoneId, nowEpochSec),
                    color = if (isToday) Color(0xFFFFB3C1) else Color(0xFFCBD5E1),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = "Open contest",
                    tint = TextSecondary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
private fun TimelineContestCard(
    contest: Contest,
    isToday: Boolean,
    pulseAlpha: Float,
    nowEpochSec: Long,
    zoneId: ZoneId,
    onOpenContest: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenContest),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) TodayCardBg else ObsidianCard,
        ),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = if (isToday) TodayAccent.copy(alpha = pulseAlpha) else ObsidianBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(contest.platform.accentColorHex)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = contest.platform.shortCode,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = contest.platform.displayName,
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (isToday) {
                        Surface(
                            color = TodayAccent,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.alpha(pulseAlpha),
                        ) {
                            Text(
                                text = if (contest.isLive(nowEpochSec)) "LIVE" else "TODAY",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = contest.title,
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${contest.formattedLocalStart(zoneId, nowEpochSec)} • ${contest.formattedDuration()}",
                    color = Color(0xFFCBD5E1),
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            IconButton(onClick = onAddToCalendar) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = "Add to calendar",
                    tint = TextSecondary,
                )
            }

            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = "Open contest",
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PlatformFilterBar(
    enabledPlatforms: Set<Platform>,
    onTogglePlatform: (Platform) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Platform.entries.forEach { platform ->
            val selected = platform in enabledPlatforms
            FilterChip(
                selected = selected,
                onClick = { onTogglePlatform(platform) },
                label = {
                    Text(
                        text = platform.displayName,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Color(platform.accentColorHex).copy(alpha = 0.22f),
                    selectedLabelColor = TextPrimary,
                    containerColor = ObsidianCard,
                    labelColor = TextSecondary,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = ObsidianBorder,
                    selectedBorderColor = Color(platform.accentColorHex),
                ),
            )
        }
    }
}

@Composable
private fun PreferencesPanel(
    currentLimit: Int,
    notificationsEnabled: Boolean,
    leadMinutes: Int,
    permissionDeniedHint: Boolean,
    onChangeLimit: (Int) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, ObsidianBorder),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Max contests per view (cap ${UserPreferences.MAX_CONTESTS_LIMIT})",
                    color = Color(0xFFCBD5E1),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onChangeLimit(currentLimit - 1) },
                        enabled = currentLimit > UserPreferences.MIN_CONTESTS,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Decrease contest limit",
                            tint = if (currentLimit > UserPreferences.MIN_CONTESTS) TextPrimary else Color(0xFF475569),
                        )
                    }
                    Text(
                        text = currentLimit.toString(),
                        color = TextPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    IconButton(
                        onClick = { onChangeLimit(currentLimit + 1) },
                        enabled = currentLimit < UserPreferences.MAX_CONTESTS_LIMIT,
                        modifier = Modifier.size(30.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Increase contest limit",
                            tint = if (currentLimit < UserPreferences.MAX_CONTESTS_LIMIT) TextPrimary else Color(0xFF475569),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = if (notificationsEnabled) TodayAccent else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Local contest reminders",
                        color = Color(0xFFCBD5E1),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = notificationsEnabled,
                    onCheckedChange = onToggleReminders,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = TodayAccent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = ObsidianSurface,
                    ),
                )
            }

            if (notificationsEnabled) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Alert before:",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    UserPreferences.REMINDER_LEAD_OPTIONS.forEach { mins ->
                        val selected = mins == leadMinutes
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLeadMinutes(mins) },
                            label = { Text("${mins}m", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TodayAccent.copy(alpha = 0.25f),
                                selectedLabelColor = TextPrimary,
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = TodayAccent,
                            ),
                        )
                    }
                }
            } else if (permissionDeniedHint) {
                Text(
                    text = "Notification permission denied. App & widget continue working normally.",
                    color = Color(0xFFFF8FA3),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
}

@Composable
private fun EmptyScheduleState(onRefresh: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "No upcoming contests found for selected platforms.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRefresh,
                border = BorderStroke(1.dp, ObsidianBorder),
            ) {
                Text("Refresh now", color = TextPrimary)
            }
        }
    }
}

private fun openContestUrl(context: Context, contest: Contest) {
    if (SafeUrlValidator.isAllowedContestUrl(contest.url, contest.platform)) {
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(contest.url)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        runCatching { context.startActivity(browserIntent) }
    }
}

private fun openCalendarInsert(context: Context, contest: Contest) {
    val intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(
            CalendarContract.Events.TITLE,
            "[${contest.platform.displayName}] ${contest.title}",
        )
        putExtra(
            CalendarContract.Events.DESCRIPTION,
            "Contest URL: ${contest.url}",
        )
        putExtra(
            CalendarContract.EXTRA_EVENT_BEGIN_TIME,
            contest.startTimeEpochSec * 1000L,
        )
        putExtra(
            CalendarContract.EXTRA_EVENT_END_TIME,
            contest.endTimeEpochSec * 1000L,
        )
    }
    runCatching { context.startActivity(intent) }
}

private fun buildSyncSubtitle(
    lastSyncedEpochSec: Long,
    sourceLabel: String,
    zoneId: ZoneId,
): String {
    if (lastSyncedEpochSec <= 0L) return "Syncing schedule..."
    val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    val time = Instant.ofEpochSecond(lastSyncedEpochSec).atZone(zoneId).format(fmt)
    return if (sourceLabel.isNotBlank()) "Updated $time • $sourceLabel" else "Updated $time"
}
