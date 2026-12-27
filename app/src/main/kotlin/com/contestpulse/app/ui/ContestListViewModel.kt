package com.contestpulse.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.contestpulse.core.data.DataModuleContainer
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.UserPreferences
import com.contestpulse.feature.notifications.ContestReminderScheduler
import com.contestpulse.feature.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContestUiState(
    val contests: List<Contest> = emptyList(),
    val contestsByPlatform: Map<Platform, List<Contest>> = emptyMap(),
    val enabledPlatforms: Set<Platform> = Platform.entries.toSet(),
    val maxUpcomingContests: Int = UserPreferences.DEFAULT_MAX_CONTESTS,
    val lastSyncedEpochSec: Long = 0L,
    val sourceLabel: String = "",
    val notificationsEnabled: Boolean = false,
    val reminderLeadMinutes: Int = UserPreferences.DEFAULT_REMINDER_MINUTES,
    val subscribedPlatforms: Set<Platform> = emptySet(),
    val subscribedContestIds: Set<String> = emptySet(),
    val mutedContestIds: Set<String> = emptySet(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

class ContestListViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DataModuleContainer.repository(application)
    private val preferencesRepository = DataModuleContainer.preferencesRepository(application)

    private val refreshingFlow = MutableStateFlow(false)
    private val errorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ContestUiState> = combine(
        repository.observeContestsSnapshot(),
        refreshingFlow,
        errorFlow,
    ) { snapshot, isRefreshing, error ->
        ContestUiState(
            contests = snapshot.contests,
            contestsByPlatform = snapshot.contestsByPlatform,
            enabledPlatforms = snapshot.preferences.enabledPlatforms,
            maxUpcomingContests = snapshot.preferences.clampedMaxContests,
            lastSyncedEpochSec = snapshot.preferences.lastSyncedEpochSec,
            sourceLabel = snapshot.sourceLabel,
            notificationsEnabled = snapshot.preferences.notificationsEnabled,
            reminderLeadMinutes = snapshot.preferences.clampedReminderMinutes,
            subscribedPlatforms = snapshot.preferences.subscribedPlatforms,
            subscribedContestIds = snapshot.preferences.subscribedContestIds,
            mutedContestIds = snapshot.preferences.mutedContestIds,
            isRefreshing = isRefreshing,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ContestUiState(isRefreshing = true),
    )

    init {
        refresh(force = false)
    }

    fun refresh(force: Boolean = true) {
        if (refreshingFlow.value) return
        viewModelScope.launch {
            refreshingFlow.value = true
            errorFlow.value = null
            val result = repository.refreshContests(force = force)
            result.onFailure {
                errorFlow.value = "Could not sync latest contests. Showing cached schedule."
            }
            WidgetUpdater.renderAllWidgets(getApplication())
            ContestReminderScheduler.reschedule(getApplication())
            refreshingFlow.value = false
        }
    }

    fun togglePlatform(platform: Platform) {
        viewModelScope.launch {
            preferencesRepository.togglePlatform(platform)
            WidgetUpdater.renderAllWidgets(getApplication())
            ContestReminderScheduler.reschedule(getApplication())
        }
    }

    fun updateMaxContests(limit: Int) {
        viewModelScope.launch {
            preferencesRepository.setMaxUpcomingContests(limit)
            WidgetUpdater.renderAllWidgets(getApplication())
            ContestReminderScheduler.reschedule(getApplication())
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRemindersEnabled(enabled)
            ContestReminderScheduler.reschedule(getApplication())
        }
    }

    fun setReminderLeadMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesRepository.setReminderLeadMinutes(minutes)
            ContestReminderScheduler.reschedule(getApplication())
        }
    }

    fun toggleContestNotification(contest: Contest) {
        viewModelScope.launch {
            preferencesRepository.toggleContestNotification(contest)
            ContestReminderScheduler.reschedule(getApplication())
        }
    }

    fun togglePlatformNotification(platform: Platform) {
        viewModelScope.launch {
            val platformContestIds = repository.getAllEnabledUpcomingContestsOnce()
                .contests
                .asSequence()
                .filter { it.platform == platform }
                .map { it.id }
                .toSet()
            preferencesRepository.togglePlatformNotification(platform, platformContestIds)
            ContestReminderScheduler.reschedule(getApplication())
        }
    }
}
