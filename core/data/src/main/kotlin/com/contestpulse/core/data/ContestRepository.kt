package com.contestpulse.core.data

import com.contestpulse.core.data.local.ContestDao
import com.contestpulse.core.data.local.ContestEntity
import com.contestpulse.core.data.preferences.UserPreferencesRepository
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.UserPreferences
import com.contestpulse.core.network.ContestNetworkSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ContestSnapshot(
    val contests: List<Contest>,
    val contestsByPlatform: Map<Platform, List<Contest>> = emptyMap(),
    val preferences: UserPreferences,
    val sourceLabel: String,
)

class ContestRepository(
    private val contestDao: ContestDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val networkSource: ContestNetworkSource,
    private val onContestsSynced: (suspend () -> Unit)? = null,
) {
    private val syncMutex = Mutex()

    fun observeContestsSnapshot(): Flow<ContestSnapshot> = combine(
        contestDao.observeAll(),
        preferencesRepository.preferencesFlow,
        preferencesRepository.lastSourceLabelFlow,
    ) { entities, prefs, sourceLabel ->
        val nowSec = System.currentTimeMillis() / 1000L
        val allValid = entities.asSequence()
            .mapNotNull { it.toDomain() }
            .filter { it.platform in prefs.enabledPlatforms }
            .filter { !it.hasEnded(nowSec) }
            .sortedBy { it.startTimeEpochSec }
            .toList()
        val filtered = allValid.take(prefs.clampedMaxContests)
        val grouped = allValid
            .groupBy { it.platform }
            .mapValues { (_, list) -> list.take(prefs.clampedMaxContests) }
        ContestSnapshot(
            contests = filtered,
            contestsByPlatform = grouped,
            preferences = prefs,
            sourceLabel = sourceLabel,
        )
    }

    suspend fun getWidgetSnapshot(
        widgetRowCap: Int = UserPreferences.WIDGET_MAX_ROWS,
    ): ContestSnapshot {
        val prefs = preferencesRepository.getPreferencesOnce()
        val entities = contestDao.getAllOnce()
        val nowSec = System.currentTimeMillis() / 1000L
        val effectiveLimit = minOf(prefs.clampedMaxContests, widgetRowCap)
        return ContestSnapshot(
            contests = filterAndLimit(entities, prefs, nowSec, effectiveLimit),
            preferences = prefs,
            sourceLabel = "",
        )
    }

    suspend fun getFilteredContestsOnce(): ContestSnapshot {
        val prefs = preferencesRepository.getPreferencesOnce()
        val entities = contestDao.getAllOnce()
        val nowSec = System.currentTimeMillis() / 1000L
        return ContestSnapshot(
            contests = filterAndLimit(entities, prefs, nowSec, prefs.clampedMaxContests),
            preferences = prefs,
            sourceLabel = "",
        )
    }

    suspend fun getAllEnabledUpcomingContestsOnce(): ContestSnapshot {
        val prefs = preferencesRepository.getPreferencesOnce()
        val entities = contestDao.getAllOnce()
        val nowSec = System.currentTimeMillis() / 1000L
        val upcoming = entities.asSequence()
            .mapNotNull { it.toDomain() }
            .filter { it.platform in prefs.enabledPlatforms }
            .filter { !it.hasEnded(nowSec) }
            .sortedBy { it.startTimeEpochSec }
            .toList()
        return ContestSnapshot(
            contests = upcoming,
            preferences = prefs,
            sourceLabel = "",
        )
    }

    suspend fun getAllEnabledContestsForWidget(): ContestSnapshot {
        val prefs = preferencesRepository.getPreferencesOnce()
        val entities = contestDao.getAllOnce()
        val nowSec = System.currentTimeMillis() / 1000L
        val byPlatform = entities.asSequence()
            .mapNotNull { it.toDomain() }
            .filter { it.platform in prefs.enabledPlatforms }
            .filter { !it.hasEnded(nowSec) }
            .sortedBy { it.startTimeEpochSec }
            .groupBy { it.platform }
            .values
            .flatMap { it.take(prefs.clampedMaxContests) }
            .sortedBy { it.startTimeEpochSec }
        return ContestSnapshot(
            contests = byPlatform,
            preferences = prefs,
            sourceLabel = "",
        )
    }

    suspend fun refreshContests(force: Boolean = false): Result<String> = syncMutex.withLock {
        val nowSec = System.currentTimeMillis() / 1000L
        if (!force) {
            val prefs = preferencesRepository.getPreferencesOnce()
            if (nowSec - prefs.lastSyncedEpochSec < MIN_AUTO_SYNC_COOLDOWN_SEC) {
                return@withLock Result.success("Cached")
            }
        }
        return@withLock runCatching {
            val result = networkSource.fetchUpcomingContests(nowSec)
            val entities = result.contests.take(MAX_STORED_CONTESTS).map { ContestEntity.fromDomain(it) }
            contestDao.replaceAll(entities)
            preferencesRepository.recordSyncMetadata(nowSec, result.sourceLabel)
            onContestsSynced?.invoke()
            result.sourceLabel
        }
    }

    private fun filterAndLimit(
        entities: List<ContestEntity>,
        prefs: UserPreferences,
        nowEpochSec: Long,
        limit: Int,
    ): List<Contest> = entities.asSequence()
        .mapNotNull { it.toDomain() }
        .filter { it.platform in prefs.enabledPlatforms }
        .filter { !it.hasEnded(nowEpochSec) }
        .sortedBy { it.startTimeEpochSec }
        .take(limit)
        .toList()

    companion object {
        private const val MIN_AUTO_SYNC_COOLDOWN_SEC = 15L
        private const val MAX_STORED_CONTESTS = 200
    }
}
