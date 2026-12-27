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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.NotificationsNone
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
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.UserPreferences
import com.contestpulse.feature.notifications.ContestNotificationHelper
import com.contestpulse.feature.widget.PinWidgetResult
import com.contestpulse.feature.widget.WidgetPinHelper
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AmoledBlack = Color(0xFF0A0B0E)
private val ObsidianCard = Color(0xFF12141B)
private val ObsidianSurface = Color(0xFF191C26)
private val ObsidianBorder = Color(0xFF262B38)

private fun Platform.chartAccentColor(): Color = when (this) {
    Platform.CODEFORCES -> Color(0xFF38BDF8)
    Platform.LEETCODE -> Color(0xFFFFB020)
    Platform.CODECHEF -> Color(0xFFE89254)
    Platform.ATCODER -> Color(0xFF34D399)
}
private val TodayCardBg = Color(0xFF1B0B11)
private val TodayAccent = Color(0xFFFF3B5C)
private val SoonCardBg = Color(0xFF17130B)
private val SoonBorder = Color(0xFFF59E0B)
private val SoonBadgeBg = Color(0xFF2B1F0A)
private val SoonBadgeText = Color(0xFFFDE68A)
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
    onTogglePlatformNotification: (Platform) -> Unit,
    onToggleContestNotification: (Contest) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val nowEpochSec = System.currentTimeMillis() / 1000L
    val zoneId = ZoneId.systemDefault()
    val pinSupported = WidgetPinHelper.isPinSupported(context)

    var showPreferences by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(FeedViewMode.BY_PLATFORM) }
    var selectedPlatform by remember { mutableStateOf<Platform?>(null) }
    val activePlatformFilter = selectedPlatform?.takeIf { it in state.enabledPlatforms }
    var permissionDeniedHint by remember { mutableStateOf(false) }
    var hasPinnedWidget by remember { mutableStateOf(WidgetPinHelper.hasPinnedWidget(context)) }
    var lastPinAttemptMs by remember { mutableLongStateOf(0L) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val showNeedEnableNotificationsMessage: () -> Unit = {
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val res = snackbarHostState.showSnackbar(
                message = "Please enable Push notifications from Settings to get alerts",
                actionLabel = "Settings",
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) {
                showPreferences = true
            }
        }
    }

    val isContestAlertActive: (Contest) -> Boolean = { contest ->
        state.notificationsEnabled && if (contest.platform in state.subscribedPlatforms) {
            contest.id !in state.mutedContestIds
        } else {
            contest.id in state.subscribedContestIds
        }
    }

    val handleTogglePlatformBell: (Platform) -> Unit = { platform ->
        if (!state.notificationsEnabled) {
            showNeedEnableNotificationsMessage()
        } else {
            val wasPlatformEnabled = platform in state.subscribedPlatforms
            onTogglePlatformNotification(platform)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = if (wasPlatformEnabled) {
                        "All-contest alerts turned off for ${platform.displayName}"
                    } else {
                        "Alerts ON for all ${platform.displayName} contests — tap any card bell to mute one"
                    },
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    val handleToggleContestBell: (Contest) -> Unit = { contest ->
        if (!state.notificationsEnabled) {
            showNeedEnableNotificationsMessage()
        } else {
            val wasActive = isContestAlertActive(contest)
            val platformAllOn = contest.platform in state.subscribedPlatforms
            onToggleContestNotification(contest)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val msg = when {
                    platformAllOn && wasActive ->
                        "Muted ${contest.title} (other ${contest.platform.displayName} contests stay ON)"
                    wasActive ->
                        "Alert turned off for ${contest.title}"
                    else ->
                        "Alert ON (${state.reminderLeadMinutes}m before): ${contest.title}"
                }
                snackbarHostState.showSnackbar(
                    message = msg,
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPinnedWidget = WidgetPinHelper.hasPinnedWidget(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDeniedHint = !granted
        onSetNotificationsEnabled(granted)
    }

    val pulseAlpha = rememberTodayPulseAlpha()

    Scaffold(
        containerColor = AmoledBlack,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianCard,
                    contentColor = TextPrimary,
                    actionColor = TodayAccent,
                )
            }
        },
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
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildSyncSubtitle(state.lastSyncedEpochSec, state.sourceLabel, zoneId),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    TopBarActionButton(
                        icon = Icons.Rounded.Tune,
                        label = "Settings",
                        contentDescription = "Settings",
                        tint = if (showPreferences) TodayAccent else Color(0xFFD1D5DB),
                        labelColor = if (showPreferences) TodayAccent else TextSecondary,
                        onClick = { showPreferences = !showPreferences },
                    )
                    if (pinSupported) {
                        TopBarActionButton(
                            icon = Icons.Rounded.Widgets,
                            label = "Widget",
                            contentDescription = if (hasPinnedWidget) {
                                "Widget already added to home screen"
                            } else {
                                "Add widget to home screen"
                            },
                            tint = if (hasPinnedWidget) TodayAccent else Color(0xFFD1D5DB),
                            labelColor = if (hasPinnedWidget) TodayAccent else TextSecondary,
                            onClick = {
                                val alreadyPinned = WidgetPinHelper.hasPinnedWidget(context)
                                hasPinnedWidget = alreadyPinned
                                if (alreadyPinned) {
                                    coroutineScope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar("Widget is already added to your home screen")
                                    }
                                    return@TopBarActionButton
                                }
                                val nowMs = System.currentTimeMillis()
                                if (nowMs - lastPinAttemptMs < 2500L) return@TopBarActionButton
                                lastPinAttemptMs = nowMs
                                when (WidgetPinHelper.requestPinWidget(context)) {
                                    PinWidgetResult.ALREADY_PINNED -> {
                                        hasPinnedWidget = true
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar("Widget is already added to your home screen")
                                        }
                                    }
                                    PinWidgetResult.REQUESTED -> Unit
                                    PinWidgetResult.UNSUPPORTED -> {
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar("Launcher does not support pinning widgets directly")
                                        }
                                    }
                                }
                            },
                        )
                    }
                    TopBarActionButton(
                        icon = Icons.Rounded.Refresh,
                        label = "Refresh",
                        contentDescription = "Refresh contests",
                        tint = Color(0xFFD1D5DB),
                        labelColor = TextSecondary,
                        enabled = !state.isRefreshing,
                        onClick = onRefresh,
                    )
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
                selectedPlatform = activePlatformFilter,
                onSelectPlatform = { platform ->
                    selectedPlatform = if (platform == null || activePlatformFilter == platform) {
                        null
                    } else {
                        platform
                    }
                },
            )

            AnimatedVisibility(visible = showPreferences) {
                PreferencesPanel(
                    currentLimit = state.maxUpcomingContests,
                    enabledPlatforms = state.enabledPlatforms,
                    notificationsEnabled = state.notificationsEnabled,
                    leadMinutes = state.reminderLeadMinutes,
                    subscribedPlatforms = state.subscribedPlatforms,
                    permissionDeniedHint = permissionDeniedHint,
                    onTogglePlatform = onTogglePlatform,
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
                    onTogglePlatformNotification = handleTogglePlatformBell,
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
                    selectedPlatform = activePlatformFilter,
                    subscribedPlatforms = state.subscribedPlatforms,
                    isContestAlertActive = isContestAlertActive,
                    notificationsEnabled = state.notificationsEnabled,
                    nowEpochSec = nowEpochSec,
                    zoneId = zoneId,
                    pulseAlpha = pulseAlpha,
                    context = context,
                    onTogglePlatformBell = handleTogglePlatformBell,
                    onToggleContestBell = handleToggleContestBell,
                )
            } else {
                val timelineContests = if (activePlatformFilter != null) {
                    state.contestsByPlatform[activePlatformFilter].orEmpty()
                } else {
                    state.contests
                }
                TimelineFeed(
                    contests = timelineContests,
                    isContestAlertActive = isContestAlertActive,
                    nowEpochSec = nowEpochSec,
                    zoneId = zoneId,
                    pulseAlpha = pulseAlpha,
                    context = context,
                    onToggleContestBell = handleToggleContestBell,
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
    selectedPlatform: Platform?,
    subscribedPlatforms: Set<Platform>,
    isContestAlertActive: (Contest) -> Boolean,
    notificationsEnabled: Boolean,
    nowEpochSec: Long,
    zoneId: ZoneId,
    pulseAlpha: Float,
    context: Context,
    onTogglePlatformBell: (Platform) -> Unit,
    onToggleContestBell: (Contest) -> Unit,
) {
    val orderedPlatforms = listOf(
        Platform.CODEFORCES,
        Platform.LEETCODE,
        Platform.CODECHEF,
        Platform.ATCODER,
    ).filter { it in enabledPlatforms }

    val visiblePlatforms = if (selectedPlatform != null) {
        orderedPlatforms.filter { it == selectedPlatform }
    } else {
        orderedPlatforms
    }

    val todayContests = visiblePlatforms
        .flatMap { contestsByPlatform[it].orEmpty() }
        .filter { it.isHappeningToday(zoneId, nowEpochSec) }
        .sortedBy { it.startTimeEpochSec }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 10.dp),
    ) {
        // Keep index 0 stably anchored so late-arriving Today rounds never insert off-screen above scroll 0
        item(key = "today_spotlight") {
            if (todayContests.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                                isBellActive = isContestAlertActive(contest),
                                pulseAlpha = pulseAlpha,
                                nowEpochSec = nowEpochSec,
                                zoneId = zoneId,
                                showPlatformPill = true,
                                onOpenContest = { openContestUrl(context, contest) },
                                onToggleBell = { onToggleContestBell(contest) },
                                onAddToCalendar = { openCalendarInsert(context, contest) },
                            )
                        }
                    }
                }
            }
        }

        items(visiblePlatforms, key = { it.name }) { platform ->
            val list = contestsByPlatform[platform].orEmpty()
            Column(
                modifier = Modifier.padding(bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val isPlatformBellOn = notificationsEnabled && platform in subscribedPlatforms
                        Surface(
                            onClick = { onTogglePlatformBell(platform) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPlatformBellOn) TodayAccent.copy(alpha = 0.16f) else ObsidianSurface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isPlatformBellOn) TodayAccent.copy(alpha = 0.7f) else ObsidianBorder,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = if (isPlatformBellOn) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                    contentDescription = if (isPlatformBellOn) {
                                        "All ${platform.displayName} alerts enabled"
                                    } else {
                                        "Notify all ${platform.displayName} contests"
                                    },
                                    tint = if (isPlatformBellOn) TodayAccent else TextSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = if (isPlatformBellOn) "All ON" else "All alerts",
                                    color = if (isPlatformBellOn) TodayAccent else TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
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
                                isBellActive = isContestAlertActive(contest),
                                pulseAlpha = pulseAlpha,
                                nowEpochSec = nowEpochSec,
                                zoneId = zoneId,
                                showPlatformPill = false,
                                onOpenContest = { openContestUrl(context, contest) },
                                onToggleBell = { onToggleContestBell(contest) },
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
    isContestAlertActive: (Contest) -> Boolean,
    nowEpochSec: Long,
    zoneId: ZoneId,
    pulseAlpha: Float,
    context: Context,
    onToggleContestBell: (Contest) -> Unit,
) {
    val today = remember(nowEpochSec, zoneId) {
        Instant.ofEpochSecond(nowEpochSec).atZone(zoneId).toLocalDate()
    }
    val contestsByDate = remember(contests, zoneId) {
        contests.groupBy { contest ->
            Instant.ofEpochSecond(contest.startTimeEpochSec).atZone(zoneId).toLocalDate()
        }
    }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    val activeSelectedDate = selectedDate?.takeIf { !contestsByDate[it].isNullOrEmpty() }

    val displayedDateGroups = remember(contestsByDate, activeSelectedDate) {
        val entries = contestsByDate.entries.toList()
        if (activeSelectedDate != null) {
            entries.filter { it.key == activeSelectedDate }
        } else {
            entries
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "seven_day_activity_graph") {
            SevenDayActivityGraphCard(
                today = today,
                contestsByDate = contestsByDate,
                selectedDate = activeSelectedDate,
                pulseAlpha = pulseAlpha,
                onSelectDate = { tappedDate ->
                    selectedDate = if (activeSelectedDate == tappedDate) null else tappedDate
                },
                onClearFilter = { selectedDate = null },
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        displayedDateGroups.forEachIndexed { groupIndex, (date, dayContests) ->
            val isFirstGroup = groupIndex == 0
            val isLastGroup = groupIndex == displayedDateGroups.lastIndex
            val isTodayGroup = date == today

            item(key = "day_header_$date") {
                TimelineDayHeaderNode(
                    date = date,
                    today = today,
                    contestCount = dayContests.size,
                    isFirstGroup = isFirstGroup,
                    isTodayGroup = isTodayGroup,
                    pulseAlpha = pulseAlpha,
                )
            }

            dayContests.forEachIndexed { indexInDay, contest ->
                val isLastOverall = isLastGroup && indexInDay == dayContests.lastIndex
                val isToday = contest.isHappeningToday(zoneId, nowEpochSec)
                item(key = contest.id) {
                    TimelineConnectedContestRow(
                        contest = contest,
                        isToday = isToday,
                        isBellActive = isContestAlertActive(contest),
                        isLastOverall = isLastOverall,
                        pulseAlpha = pulseAlpha,
                        nowEpochSec = nowEpochSec,
                        zoneId = zoneId,
                        onOpenContest = { openContestUrl(context, contest) },
                        onToggleBell = { onToggleContestBell(contest) },
                        onAddToCalendar = { openCalendarInsert(context, contest) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SevenDayActivityGraphCard(
    today: LocalDate,
    contestsByDate: Map<LocalDate, List<Contest>>,
    selectedDate: LocalDate?,
    pulseAlpha: Float,
    onSelectDate: (LocalDate) -> Unit,
    onClearFilter: () -> Unit,
) {
    val weekDays = remember(today) { (0L..6L).map { today.plusDays(it) } }
    val weekTotal = remember(weekDays, contestsByDate) {
        weekDays.sumOf { contestsByDate[it]?.size ?: 0 }
    }
    val maxDayCount = remember(weekDays, contestsByDate) {
        maxOf(1, weekDays.maxOf { contestsByDate[it]?.size ?: 0 })
    }
    val activePlatforms = remember(weekDays, contestsByDate) {
        val present = weekDays.flatMap { contestsByDate[it].orEmpty() }.map { it.platform }.toSet()
        Platform.entries.filter { it in present }
    }
    val dayOfWeekFmt = remember { DateTimeFormatter.ofPattern("EEE", Locale.getDefault()) }
    val selectedFmt = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth(),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "7-Day Contest Pulse",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val subtitle = if (selectedDate != null) {
                        val dayLabel = when (selectedDate) {
                            today -> "Today"
                            today.plusDays(1) -> "Tomorrow"
                            else -> selectedDate.format(selectedFmt)
                        }
                        val count = contestsByDate[selectedDate]?.size ?: 0
                        "$dayLabel · $count ${if (count == 1) "round" else "rounds"} shown"
                    } else if (weekTotal > 0) {
                        "$weekTotal ${if (weekTotal == 1) "contest" else "contests"} in next 7 days · Tap a point"
                    } else {
                        "No contests in next 7 days"
                    }
                    Text(
                        text = subtitle,
                        color = if (selectedDate != null) TodayAccent else TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }

                if (selectedDate != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ObsidianSurface,
                        border = BorderStroke(1.dp, ObsidianBorder),
                        modifier = Modifier.clickable(onClick = onClearFilter),
                    ) {
                        Text(
                            text = "Show all",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val dayCounts = remember(weekDays, contestsByDate) {
                weekDays.map { contestsByDate[it]?.size ?: 0 }
            }
            val textMeasurer = rememberTextMeasurer()
            val yTicks = remember(maxDayCount) {
                if (maxDayCount <= 4) {
                    (0..maxDayCount).toList()
                } else {
                    val mid = maxDayCount / 2
                    listOf(0, mid, maxDayCount).distinct()
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                // Visual layer: Y-axis + smooth Bezier area curve + platform peak badges + bottom dates
                Column(modifier = Modifier.fillMaxWidth()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp),
                    ) {
                        val yAxisWidth = 24.dp.toPx()
                        val plotLeft = yAxisWidth
                        val plotRight = size.width - 8.dp.toPx()
                        val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)
                        val slotWidth = plotWidth / weekDays.size.toFloat()
                        val topPad = 60.dp.toPx()
                        val bottomY = size.height - 10.dp.toPx()
                        val usableHeight = (bottomY - topPad).coerceAtLeast(1f)

                        // Explicit Y-axis gridlines and contest count labels
                        yTicks.forEach { tick ->
                            val ty = bottomY - (tick.toFloat() / maxDayCount.toFloat()) * usableHeight
                            drawLine(
                                color = ObsidianBorder.copy(alpha = if (tick == 0) 0.85f else 0.35f),
                                start = Offset(plotLeft, ty),
                                end = Offset(plotRight, ty),
                                strokeWidth = if (tick == 0) 1.2.dp.toPx() else 1.dp.toPx(),
                            )
                            val axisText = textMeasurer.measure(
                                text = tick.toString(),
                                style = TextStyle(
                                    color = TextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                            drawText(
                                textLayoutResult = axisText,
                                topLeft = Offset(
                                    x = (plotLeft - 6.dp.toPx() - axisText.size.width).coerceAtLeast(0f),
                                    y = (ty - axisText.size.height / 2f).coerceIn(0f, size.height - axisText.size.height),
                                ),
                            )
                        }

                        val points = weekDays.indices.map { i ->
                            val x = plotLeft + slotWidth * (i + 0.5f)
                            val y = bottomY - (dayCounts[i].toFloat() / maxDayCount.toFloat()) * usableHeight
                            Offset(x, y)
                        }

                        if (points.size >= 2) {
                            val curvePath = Path().apply {
                                moveTo(points.first().x, points.first().y)
                                for (i in 0 until points.lastIndex) {
                                    val p0 = points[i]
                                    val p1 = points[i + 1]
                                    val controlX = (p0.x + p1.x) / 2f
                                    cubicTo(
                                        controlX,
                                        p0.y,
                                        controlX,
                                        p1.y,
                                        p1.x,
                                        p1.y,
                                    )
                                }
                            }

                            val areaPath = Path().apply {
                                addPath(curvePath)
                                lineTo(points.last().x, bottomY)
                                lineTo(points.first().x, bottomY)
                                close()
                            }

                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        TodayAccent.copy(alpha = 0.28f),
                                        Color(0xFF38BDF8).copy(alpha = 0.08f),
                                        Color.Transparent,
                                    ),
                                    startY = topPad,
                                    endY = bottomY,
                                ),
                            )

                            // Soft outer glow behind the curve
                            drawPath(
                                path = curvePath,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        TodayAccent.copy(alpha = 0.20f),
                                        Color(0xFF38BDF8).copy(alpha = 0.20f),
                                    ),
                                ),
                                style = Stroke(
                                    width = 6.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )

                            // Crisp curved line
                            drawPath(
                                path = curvePath,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        TodayAccent,
                                        Color(0xFF38BDF8),
                                    ),
                                ),
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                            )
                        }

                        // Dashed vertical crosshair on selected day, data dots, and platform abbreviations at peaks
                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        points.forEachIndexed { index, pt ->
                            val date = weekDays[index]
                            val dayContests = contestsByDate[date].orEmpty()
                            val count = dayContests.size
                            val isToday = date == today
                            val isSelected = selectedDate == date
                            val pointColor = when {
                                isToday && count > 0 -> TodayAccent
                                count > 0 -> dayContests.first().platform.chartAccentColor()
                                else -> ObsidianBorder
                            }

                            if (isSelected) {
                                drawLine(
                                    color = TodayAccent.copy(alpha = 0.65f),
                                    start = Offset(pt.x, topPad - 6.dp.toPx()),
                                    end = Offset(pt.x, bottomY),
                                    strokeWidth = 1.4.dp.toPx(),
                                    pathEffect = dashEffect,
                                )
                            }

                            if (count > 0) {
                                if (isToday || isSelected) {
                                    drawCircle(
                                        color = pointColor.copy(alpha = if (isToday) pulseAlpha * 0.35f else 0.32f),
                                        radius = 8.5.dp.toPx(),
                                        center = pt,
                                    )
                                }
                                drawCircle(
                                    color = ObsidianCard,
                                    radius = 5.5.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = pointColor,
                                    radius = 4.dp.toPx(),
                                    center = pt,
                                )

                                // One unique code per active platform that day, stacked vertically in its platform color
                                val activeDayPlatforms = Platform.entries
                                    .filter { p -> dayContests.any { it.platform == p } }
                                var nextBottomY = pt.y - 7.dp.toPx()
                                for (platform in activeDayPlatforms.asReversed()) {
                                    val codeLayout = textMeasurer.measure(
                                        text = platform.shortCode,
                                        style = TextStyle(
                                            color = platform.chartAccentColor(),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    val drawY = (nextBottomY - codeLayout.size.height).coerceAtLeast(0f)
                                    val drawX = (pt.x - codeLayout.size.width / 2f)
                                        .coerceIn(plotLeft, (size.width - codeLayout.size.width).coerceAtLeast(plotLeft))
                                    drawText(
                                        textLayoutResult = codeLayout,
                                        topLeft = Offset(drawX, drawY),
                                    )
                                    nextBottomY = drawY - 1.dp.toPx()
                                }
                            } else {
                                drawCircle(
                                    color = ObsidianCard,
                                    radius = 3.5.dp.toPx(),
                                    center = pt,
                                )
                                drawCircle(
                                    color = ObsidianBorder,
                                    radius = 2.5.dp.toPx(),
                                    center = pt,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(modifier = Modifier.width(24.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            weekDays.forEach { date ->
                                val count = contestsByDate[date]?.size ?: 0
                                val isToday = date == today
                                val isSelected = selectedDate == date
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) ObsidianSurface else Color.Transparent)
                                        .padding(vertical = 3.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = if (isToday) "TOD" else date.format(dayOfWeekFmt).uppercase(Locale.getDefault()),
                                        color = when {
                                            isToday -> TodayAccent.copy(alpha = if (count > 0) pulseAlpha else 0.85f)
                                            isSelected -> TextPrimary
                                            else -> TextSecondary
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        text = date.dayOfMonth.toString(),
                                        color = if (isSelected || isToday) TextPrimary else TextSecondary.copy(alpha = 0.75f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }

                // Touch targets aligned pixel-for-pixel over each of the 7 day columns
                Row(modifier = Modifier.matchParentSize()) {
                    Spacer(modifier = Modifier.width(24.dp))
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        weekDays.forEachIndexed { index, date ->
                            val count = dayCounts[index]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (count > 0) {
                                            Modifier.clickable { onSelectDate(date) }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
            }

            if (activePlatforms.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    activePlatforms.forEach { platform ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(platform.chartAccentColor()),
                            )
                            Text(
                                text = platform.shortCode,
                                color = platform.chartAccentColor(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineDayHeaderNode(
    date: LocalDate,
    today: LocalDate,
    contestCount: Int,
    isFirstGroup: Boolean,
    isTodayGroup: Boolean,
    pulseAlpha: Float,
) {
    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }
    val heading = when (date) {
        today -> "Today · ${date.format(dateFormatter)}"
        today.plusDays(1) -> "Tomorrow · ${date.format(dateFormatter)}"
        else -> date.format(dateFormatter)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val railX = 11.dp.toPx()
                val topPad = if (isFirstGroup) 4.dp.toPx() else 12.dp.toPx()
                val bottomPad = 8.dp.toPx()
                val nodeY = topPad + (size.height - topPad - bottomPad) / 2f
                val strokePx = 2.dp.toPx()

                if (!isFirstGroup) {
                    drawLine(
                        color = ObsidianBorder,
                        start = Offset(railX, 0f),
                        end = Offset(railX, nodeY),
                        strokeWidth = strokePx,
                    )
                }
                drawLine(
                    color = ObsidianBorder,
                    start = Offset(railX, nodeY),
                    end = Offset(railX, size.height),
                    strokeWidth = strokePx,
                )

                val nodeColor = if (isTodayGroup) TodayAccent.copy(alpha = pulseAlpha) else ObsidianBorder
                drawCircle(
                    color = AmoledBlack,
                    radius = 7.dp.toPx(),
                    center = Offset(railX, nodeY),
                )
                drawCircle(
                    color = nodeColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(railX, nodeY),
                    style = Stroke(width = 2.dp.toPx()),
                )
                drawCircle(
                    color = if (isTodayGroup) TodayAccent.copy(alpha = pulseAlpha) else TextSecondary,
                    radius = 2.2.dp.toPx(),
                    center = Offset(railX, nodeY),
                )
            }
            .padding(
                start = 26.dp,
                top = if (isFirstGroup) 4.dp else 12.dp,
                bottom = 8.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = heading,
            color = if (isTodayGroup) TodayAccent else TextPrimary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = if (isTodayGroup) TodayCardBg else ObsidianCard,
            border = BorderStroke(
                1.dp,
                if (isTodayGroup) TodayAccent.copy(alpha = 0.55f) else ObsidianBorder,
            ),
        ) {
            Text(
                text = "$contestCount ${if (contestCount == 1) "round" else "rounds"}",
                color = if (isTodayGroup) TodayAccent else TextSecondary,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun TimelineConnectedContestRow(
    contest: Contest,
    isToday: Boolean,
    isBellActive: Boolean,
    isLastOverall: Boolean,
    pulseAlpha: Float,
    nowEpochSec: Long,
    zoneId: ZoneId,
    onOpenContest: () -> Unit,
    onToggleBell: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    val nodeAccent = contest.platform.chartAccentColor()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val railX = 11.dp.toPx()
                val bottomSpacing = 10.dp.toPx()
                val nodeY = (size.height - bottomSpacing) / 2f
                val strokePx = 2.dp.toPx()

                drawLine(
                    color = ObsidianBorder,
                    start = Offset(railX, 0f),
                    end = Offset(railX, nodeY),
                    strokeWidth = strokePx,
                )
                if (!isLastOverall) {
                    drawLine(
                        color = ObsidianBorder,
                        start = Offset(railX, nodeY),
                        end = Offset(railX, size.height),
                        strokeWidth = strokePx,
                    )
                }

                // Horizontal connector from vertical spine into the contest card
                drawLine(
                    color = if (isToday) TodayAccent.copy(alpha = pulseAlpha * 0.7f) else ObsidianBorder,
                    start = Offset(railX, nodeY),
                    end = Offset(26.dp.toPx(), nodeY),
                    strokeWidth = 1.5.dp.toPx(),
                )

                drawCircle(
                    color = AmoledBlack,
                    radius = 7.dp.toPx(),
                    center = Offset(railX, nodeY),
                )
                if (isToday) {
                    drawCircle(
                        color = TodayAccent.copy(alpha = pulseAlpha * 0.35f),
                        radius = 7.dp.toPx(),
                        center = Offset(railX, nodeY),
                    )
                }
                drawCircle(
                    color = nodeAccent,
                    radius = 4.5.dp.toPx(),
                    center = Offset(railX, nodeY),
                )
            }
            .padding(start = 26.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimelineContestCard(
            contest = contest,
            isToday = isToday,
            isBellActive = isBellActive,
            pulseAlpha = pulseAlpha,
            nowEpochSec = nowEpochSec,
            zoneId = zoneId,
            onOpenContest = onOpenContest,
            onToggleBell = onToggleBell,
            onAddToCalendar = onAddToCalendar,
        )
    }
}

@Composable
private fun HorizontalContestCard(
    contest: Contest,
    isToday: Boolean,
    isBellActive: Boolean,
    pulseAlpha: Float,
    nowEpochSec: Long,
    zoneId: ZoneId,
    showPlatformPill: Boolean,
    onOpenContest: () -> Unit,
    onToggleBell: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    val daysUntil = contest.daysUntilStart(zoneId, nowEpochSec)
    val isSoon = !isToday && daysUntil in 1L..2L
    val cardBg = when {
        isToday -> TodayCardBg
        isSoon -> SoonCardBg
        else -> ObsidianCard
    }
    val cardBorderColor = when {
        isToday -> TodayAccent.copy(alpha = pulseAlpha)
        isSoon -> SoonBorder.copy(alpha = 0.6f)
        else -> ObsidianBorder
    }

    Card(
        modifier = Modifier
            .width(264.dp)
            .clickable(onClick = onOpenContest),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = cardBorderColor,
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
                    modifier = Modifier.weight(1f),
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
                    when {
                        isToday -> {
                            Surface(
                                color = TodayAccent,
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.alpha(pulseAlpha),
                            ) {
                                Text(
                                    text = if (contest.isLive(nowEpochSec)) "LIVE" else "TODAY",
                                    color = TextPrimary,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = if (contest.isLive(nowEpochSec)) {
                                    "ends ${contest.formattedEndTime(zoneId)}"
                                } else {
                                    contest.formattedStartTime(zoneId)
                                },
                                color = Color(0xFFFFB3C1),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        isSoon -> {
                            Surface(
                                color = SoonBadgeBg,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, SoonBorder.copy(alpha = 0.75f)),
                            ) {
                                Text(
                                    text = if (daysUntil == 1L) "Tomorrow" else "2 days",
                                    color = SoonBadgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                            Text(
                                text = contest.formattedStartTime(zoneId),
                                color = SoonBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        else -> {
                            Text(
                                text = contest.formattedLocalStart(zoneId, nowEpochSec),
                                color = Color(0xFFCBD5E1),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = onToggleBell,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = if (isBellActive) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                            contentDescription = if (isBellActive) "Disable contest notification" else "Enable contest notification",
                            tint = if (isBellActive) TodayAccent else TextSecondary,
                            modifier = Modifier.size(17.dp),
                        )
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
                    text = contest.formattedDuration(),
                    color = when {
                        isToday -> Color(0xFFFFB3C1)
                        isSoon -> SoonBadgeText.copy(alpha = 0.85f)
                        else -> TextSecondary
                    },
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
    isBellActive: Boolean,
    pulseAlpha: Float,
    nowEpochSec: Long,
    zoneId: ZoneId,
    onOpenContest: () -> Unit,
    onToggleBell: () -> Unit,
    onAddToCalendar: () -> Unit,
) {
    val daysUntil = contest.daysUntilStart(zoneId, nowEpochSec)
    val isSoon = !isToday && daysUntil in 1L..2L
    val cardBg = when {
        isToday -> TodayCardBg
        isSoon -> SoonCardBg
        else -> ObsidianCard
    }
    val cardBorderColor = when {
        isToday -> TodayAccent.copy(alpha = pulseAlpha)
        isSoon -> SoonBorder.copy(alpha = 0.6f)
        else -> ObsidianBorder
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenContest),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(
            width = if (isToday) 1.5.dp else 1.dp,
            color = cardBorderColor,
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
                    } else if (isSoon) {
                        Surface(
                            color = SoonBadgeBg,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, SoonBorder.copy(alpha = 0.75f)),
                        ) {
                            Text(
                                text = if (daysUntil == 1L) "TOMORROW" else "2 DAYS",
                                color = SoonBadgeText,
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

            IconButton(onClick = onToggleBell) {
                Icon(
                    imageVector = if (isBellActive) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                    contentDescription = if (isBellActive) "Disable contest notification" else "Enable contest notification",
                    tint = if (isBellActive) TodayAccent else TextSecondary,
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
private fun TopBarActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    tint: Color,
    labelColor: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .alpha(if (enabled) 1f else 0.45f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.height(1.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = 9.5.sp,
            lineHeight = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlatformFilterBar(
    enabledPlatforms: Set<Platform>,
    selectedPlatform: Platform?,
    onSelectPlatform: (Platform?) -> Unit,
) {
    val visiblePlatforms = Platform.entries.filter { it in enabledPlatforms }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val allSelected = selectedPlatform == null
        FilterChip(
            selected = allSelected,
            onClick = { onSelectPlatform(null) },
            label = {
                Text(
                    text = "All",
                    fontWeight = if (allSelected) FontWeight.SemiBold else FontWeight.Normal,
                )
            },
            colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = ObsidianSurface,
                selectedLabelColor = TextPrimary,
                containerColor = ObsidianCard,
                labelColor = TextSecondary,
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = allSelected,
                borderColor = ObsidianBorder,
                selectedBorderColor = TextPrimary,
            ),
        )

        visiblePlatforms.forEach { platform ->
            val selected = selectedPlatform == platform
            val chipColor = platform.chartAccentColor()
            FilterChip(
                selected = selected,
                onClick = { onSelectPlatform(platform) },
                label = {
                    Text(
                        text = platform.displayName,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = chipColor.copy(alpha = 0.22f),
                    selectedLabelColor = TextPrimary,
                    containerColor = ObsidianCard,
                    labelColor = TextSecondary,
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = ObsidianBorder,
                    selectedBorderColor = chipColor,
                ),
            )
        }
    }
}

@Composable
private fun PreferencesPanel(
    currentLimit: Int,
    enabledPlatforms: Set<Platform>,
    notificationsEnabled: Boolean,
    leadMinutes: Int,
    subscribedPlatforms: Set<Platform>,
    permissionDeniedHint: Boolean,
    onTogglePlatform: (Platform) -> Unit,
    onChangeLimit: (Int) -> Unit,
    onToggleReminders: (Boolean) -> Unit,
    onSelectLeadMinutes: (Int) -> Unit,
    onTogglePlatformNotification: (Platform) -> Unit,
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
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Select platforms for contest",
                    color = Color(0xFFCBD5E1),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Platform.entries.forEach { platform ->
                        val enabled = platform in enabledPlatforms
                        val chipColor = platform.chartAccentColor()
                        FilterChip(
                            selected = enabled,
                            onClick = { onTogglePlatform(platform) },
                            label = { Text(platform.shortCode, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = chipColor.copy(alpha = 0.22f),
                                selectedLabelColor = TextPrimary,
                                containerColor = ObsidianSurface,
                                labelColor = TextSecondary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = enabled,
                                borderColor = ObsidianBorder,
                                selectedBorderColor = chipColor,
                            ),
                        )
                    }
                }
            }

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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = null,
                        tint = if (notificationsEnabled) TodayAccent else TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Push notifications",
                            color = Color(0xFFCBD5E1),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Tap the bell icon on any contest you want notifications for.",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "All rounds for:",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Platform.entries.filter { it in enabledPlatforms }.forEach { platform ->
                        val selected = platform in subscribedPlatforms
                        FilterChip(
                            selected = selected,
                            onClick = { onTogglePlatformNotification(platform) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = if (selected) TodayAccent else TextSecondary,
                                    modifier = Modifier.size(14.dp),
                                )
                            },
                            label = { Text(platform.shortCode, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TodayAccent.copy(alpha = 0.22f),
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
