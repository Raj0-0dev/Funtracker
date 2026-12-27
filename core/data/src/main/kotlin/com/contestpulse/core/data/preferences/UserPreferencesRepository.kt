package com.contestpulse.core.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "contest_pulse_prefs",
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ENABLED_PLATFORMS = stringSetPreferencesKey("enabled_platforms")
        val MAX_UPCOMING_CONTESTS = intPreferencesKey("max_upcoming_contests")
        val LAST_SYNCED_EPOCH_SEC = longPreferencesKey("last_synced_epoch_sec")
        val LAST_SOURCE_LABEL = stringPreferencesKey("last_source_label")
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val REMINDER_LEAD_MINUTES = intPreferencesKey("reminder_lead_minutes")
        val NOTIFIED_CONTEST_IDS = stringSetPreferencesKey("notified_contest_ids")
        val WIDGET_SELECTED_PLATFORM = stringPreferencesKey("widget_selected_platform")
        val WIDGET_PAGE_OFFSETS = stringPreferencesKey("widget_page_offsets")
    }

    val preferencesFlow: Flow<UserPreferences> = context.userPreferencesDataStore.data.map { prefs ->
        val platformNames = prefs[Keys.ENABLED_PLATFORMS]
        val platforms = if (platformNames == null) {
            Platform.entries.toSet()
        } else {
            platformNames.mapNotNull { Platform.fromWireName(it) }.toSet()
        }
        val maxCount = (prefs[Keys.MAX_UPCOMING_CONTESTS] ?: UserPreferences.DEFAULT_MAX_CONTESTS)
            .coerceIn(UserPreferences.MIN_CONTESTS, UserPreferences.MAX_CONTESTS_LIMIT)
        val lastSynced = prefs[Keys.LAST_SYNCED_EPOCH_SEC] ?: 0L
        val remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: false
        val leadMinutes = (prefs[Keys.REMINDER_LEAD_MINUTES] ?: UserPreferences.DEFAULT_REMINDER_MINUTES)
            .coerceIn(UserPreferences.MIN_REMINDER_MINUTES, UserPreferences.MAX_REMINDER_MINUTES)
        val widgetSelected = prefs[Keys.WIDGET_SELECTED_PLATFORM]?.let { Platform.fromWireName(it) }
        val widgetPages = decodePageOffsets(prefs[Keys.WIDGET_PAGE_OFFSETS])
        UserPreferences(
            enabledPlatforms = platforms,
            maxUpcomingContests = maxCount,
            lastSyncedEpochSec = lastSynced,
            notificationsEnabled = remindersEnabled,
            reminderLeadMinutes = leadMinutes,
            widgetSelectedPlatform = widgetSelected,
            widgetPageOffsets = widgetPages,
        )
    }

    val lastSourceLabelFlow: Flow<String> = context.userPreferencesDataStore.data.map { prefs ->
        prefs[Keys.LAST_SOURCE_LABEL] ?: ""
    }

    suspend fun getPreferencesOnce(): UserPreferences = preferencesFlow.first()

    suspend fun togglePlatform(platform: Platform) {
        context.userPreferencesDataStore.edit { prefs ->
            val current = prefs[Keys.ENABLED_PLATFORMS]
                ?.mapNotNull { Platform.fromWireName(it) }
                ?.toMutableSet()
                ?: Platform.entries.toMutableSet()

            if (platform in current) {
                // Keep at least one platform enabled so the feed isn't permanently blanked by mistake
                if (current.size > 1) {
                    current.remove(platform)
                }
            } else {
                current.add(platform)
            }
            prefs[Keys.ENABLED_PLATFORMS] = current.map { it.name }.toSet()
        }
    }

    suspend fun setMaxUpcomingContests(limit: Int) {
        val clamped = limit.coerceIn(UserPreferences.MIN_CONTESTS, UserPreferences.MAX_CONTESTS_LIMIT)
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.MAX_UPCOMING_CONTESTS] = clamped
        }
    }

    suspend fun recordSyncMetadata(epochSec: Long, sourceLabel: String) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNCED_EPOCH_SEC] = epochSec
            prefs[Keys.LAST_SOURCE_LABEL] = sourceLabel
        }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.REMINDERS_ENABLED] = enabled
        }
    }

    suspend fun setReminderLeadMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(UserPreferences.MIN_REMINDER_MINUTES, UserPreferences.MAX_REMINDER_MINUTES)
        context.userPreferencesDataStore.edit { prefs ->
            prefs[Keys.REMINDER_LEAD_MINUTES] = clamped
        }
    }

    suspend fun getNotifiedContestIdsOnce(): Set<String> =
        context.userPreferencesDataStore.data.first()[Keys.NOTIFIED_CONTEST_IDS] ?: emptySet()

    suspend fun markContestsNotified(ids: Set<String>) {
        if (ids.isEmpty()) return
        context.userPreferencesDataStore.edit { prefs ->
            val updated = (prefs[Keys.NOTIFIED_CONTEST_IDS].orEmpty() + ids).toList()
            // Keep bounded to the most recent 60 IDs
            prefs[Keys.NOTIFIED_CONTEST_IDS] = updated.takeLast(60).toSet()
        }
    }

    suspend fun setWidgetSelectedPlatform(platform: Platform?) {
        context.userPreferencesDataStore.edit { prefs ->
            if (platform == null) {
                prefs.remove(Keys.WIDGET_SELECTED_PLATFORM)
            } else {
                prefs[Keys.WIDGET_SELECTED_PLATFORM] = platform.name
            }
        }
    }

    suspend fun shiftWidgetPlatformPage(platform: Platform, delta: Int, totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(1)
        context.userPreferencesDataStore.edit { prefs ->
            val map = decodePageOffsets(prefs[Keys.WIDGET_PAGE_OFFSETS]).toMutableMap()
            val current = (map[platform] ?: 0).coerceIn(0, safeTotal - 1)
            val next = ((current + delta) % safeTotal + safeTotal) % safeTotal
            map[platform] = next
            prefs[Keys.WIDGET_PAGE_OFFSETS] = encodePageOffsets(map)
        }
    }

    private fun decodePageOffsets(raw: String?): Map<Platform, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return raw.split(",").mapNotNull { entry ->
            val parts = entry.split(":")
            if (parts.size != 2) return@mapNotNull null
            val platform = Platform.fromWireName(parts[0]) ?: return@mapNotNull null
            val page = parts[1].toIntOrNull()?.coerceAtLeast(0) ?: return@mapNotNull null
            platform to page
        }.toMap()
    }

    private fun encodePageOffsets(map: Map<Platform, Int>): String =
        map.entries.joinToString(",") { "${it.key.name}:${it.value}" }
}
