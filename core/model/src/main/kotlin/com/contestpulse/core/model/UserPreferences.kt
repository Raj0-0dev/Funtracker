package com.contestpulse.core.model

data class UserPreferences(
    val enabledPlatforms: Set<Platform> = Platform.entries.toSet(),
    val maxUpcomingContests: Int = DEFAULT_MAX_CONTESTS,
    val lastSyncedEpochSec: Long = 0L,
    val notificationsEnabled: Boolean = false,
    val reminderLeadMinutes: Int = DEFAULT_REMINDER_MINUTES,
    val subscribedPlatforms: Set<Platform> = emptySet(),
    val subscribedContestIds: Set<String> = emptySet(),
    val mutedContestIds: Set<String> = emptySet(),
    val widgetSelectedPlatform: Platform? = null,
    val widgetPageOffsets: Map<Platform, Int> = emptyMap(),
) {
    fun isContestAlertEnabled(contest: Contest): Boolean {
        if (!notificationsEnabled) return false
        return if (contest.platform in subscribedPlatforms) {
            contest.id !in mutedContestIds
        } else {
            contest.id in subscribedContestIds
        }
    }
    val clampedMaxContests: Int
        get() = maxUpcomingContests.coerceIn(MIN_CONTESTS, MAX_CONTESTS_LIMIT)

    val clampedReminderMinutes: Int
        get() = reminderLeadMinutes.coerceIn(MIN_REMINDER_MINUTES, MAX_REMINDER_MINUTES)

    companion object {
        const val MIN_CONTESTS = 3
        const val DEFAULT_MAX_CONTESTS = 10
        const val MAX_CONTESTS_LIMIT = 20
        const val WIDGET_MAX_ROWS = 6

        const val MIN_REMINDER_MINUTES = 15
        const val DEFAULT_REMINDER_MINUTES = 30
        const val MAX_REMINDER_MINUTES = 60
        val REMINDER_LEAD_OPTIONS = listOf(15, 30, 60)
    }
}
