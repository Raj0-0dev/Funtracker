package com.contestpulse.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.ui.graphics.Color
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

private val BgDark = Color(0xFF0F172A)
private val CardDark = Color(0xFF1E293B)
private val TodayCardBg = Color(0xFF2A1215)
private val TodayAccent = Color(0xFFEF4444)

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
    var permissionDeniedHint by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDeniedHint = !granted
        onSetNotificationsEnabled(granted)
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BgDark,
                    titleContentColor = Color(0xFFF8FAFC),
                ),
                title = {
                    Column {
                        Text(
                            text = "ContestPulse",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        val syncSubtitle = buildSyncSubtitle(state.lastSyncedEpochSec, state.sourceLabel, zoneId)
                        Text(
                            text = syncSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8),
                        )
                    }
                },
                actions = {
                    if (pinSupported) {
                        IconButton(onClick = { WidgetPinHelper.requestPinWidget(context) }) {
                            Icon(
                                imageVector = Icons.Rounded.Widgets,
                                contentDescription = "Add widget to home screen",
                                tint = Color(0xFFE2E8F0),
                            )
                        }
                    }
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh contests",
                            tint = Color(0xFFE2E8F0),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = TodayAccent,
                    trackColor = CardDark,
                )
            }

            PlatformFilterBar(
                enabledPlatforms = state.enabledPlatforms,
                onTogglePlatform = onTogglePlatform,
            )

            MaxContestsSelector(
                currentLimit = state.maxUpcomingContests,
                onChangeLimit = onChangeMaxContests,
            )

            ReminderControlsRow(
                enabled = state.notificationsEnabled,
                leadMinutes = state.reminderLeadMinutes,
                permissionDeniedHint = permissionDeniedHint,
                onToggle = { wantEnabled ->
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

            state.errorMessage?.let { msg ->
                Text(
                    text = msg,
                    color = Color(0xFFFCA5A5),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            if (state.contests.isEmpty() && !state.isRefreshing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "No upcoming contests found for selected platforms.",
                            color = Color(0xFFCBD5E1),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = onRefresh) {
                            Text("Refresh now", color = Color(0xFFF8FAFC))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.contests, key = { it.id }) { contest ->
                        val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
                        ContestCard(
                            contest = contest,
                            isToday = isToday,
                            nowEpochSec = nowEpochSec,
                            zoneId = zoneId,
                            onOpenContest = {
                                if (SafeUrlValidator.isAllowedContestUrl(contest.url, contest.platform)) {
                                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(contest.url)).apply {
                                        addCategory(Intent.CATEGORY_BROWSABLE)
                                    }
                                    runCatching { context.startActivity(browserIntent) }
                                }
                            },
                            onAddToCalendar = {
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
                            },
                        )
                    }
                }
            }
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
            .padding(horizontal = 16.dp, vertical = 6.dp),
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
                    selectedContainerColor = Color(platform.accentColorHex).copy(alpha = 0.25f),
                    selectedLabelColor = Color(0xFFF8FAFC),
                    containerColor = CardDark,
                    labelColor = Color(0xFF94A3B8),
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = Color(0xFF334155),
                    selectedBorderColor = Color(platform.accentColorHex),
                ),
            )
        }
    }
}

@Composable
private fun MaxContestsSelector(
    currentLimit: Int,
    onChangeLimit: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Max upcoming contests: $currentLimit (cap ${UserPreferences.MAX_CONTESTS_LIMIT})",
            color = Color(0xFFCBD5E1),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onChangeLimit(currentLimit - 1) },
                enabled = currentLimit > UserPreferences.MIN_CONTESTS,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = "Decrease contest limit",
                    tint = if (currentLimit > UserPreferences.MIN_CONTESTS) {
                        Color(0xFFF8FAFC)
                    } else {
                        Color(0xFF475569)
                    },
                )
            }
            Text(
                text = currentLimit.toString(),
                color = Color(0xFFF8FAFC),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            IconButton(
                onClick = { onChangeLimit(currentLimit + 1) },
                enabled = currentLimit < UserPreferences.MAX_CONTESTS_LIMIT,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Increase contest limit",
                    tint = if (currentLimit < UserPreferences.MAX_CONTESTS_LIMIT) {
                        Color(0xFFF8FAFC)
                    } else {
                        Color(0xFF475569)
                    },
                )
            }
        }
    }
}

@Composable
private fun ReminderControlsRow(
    enabled: Boolean,
    leadMinutes: Int,
    permissionDeniedHint: Boolean,
    onToggle: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = if (enabled) TodayAccent else Color(0xFF94A3B8),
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
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = TodayAccent,
                    uncheckedThumbColor = Color(0xFF94A3B8),
                    uncheckedTrackColor = CardDark,
                ),
            )
        }

        if (enabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Alert before:",
                    color = Color(0xFF94A3B8),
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
                            selectedLabelColor = Color(0xFFF8FAFC),
                            containerColor = CardDark,
                            labelColor = Color(0xFF94A3B8),
                        ),
                    )
                }
            }
        } else if (permissionDeniedHint) {
            Text(
                text = "Notification permission denied. App & widget continue working normally.",
                color = Color(0xFFFCA5A5),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun ContestCard(
    contest: Contest,
    isToday: Boolean,
    nowEpochSec: Long,
    zoneId: ZoneId,
    onOpenContest: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    val pulseAlpha = if (isToday) {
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
        anim
    } else {
        1f
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenContest),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isToday) TodayCardBg else CardDark,
        ),
        border = if (isToday) BorderStroke(1.5.dp, TodayAccent.copy(alpha = pulseAlpha)) else null,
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
                    .clip(RoundedCornerShape(10.dp))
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
                        color = Color(0xFF94A3B8),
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
                    color = Color(0xFFF8FAFC),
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
                    tint = Color(0xFF94A3B8),
                )
            }

            Icon(
                imageVector = Icons.Rounded.OpenInNew,
                contentDescription = "Open contest",
                tint = Color(0xFF64748B),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun buildSyncSubtitle(
    lastSyncedEpochSec: Long,
    sourceLabel: String,
    zoneId: ZoneId,
): String {
    if (lastSyncedEpochSec <= 0L) return "Not synced yet"
    val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    val time = Instant.ofEpochSecond(lastSyncedEpochSec).atZone(zoneId).format(fmt)
    return if (sourceLabel.isNotBlank()) "Updated $time • $sourceLabel" else "Updated $time"
}
