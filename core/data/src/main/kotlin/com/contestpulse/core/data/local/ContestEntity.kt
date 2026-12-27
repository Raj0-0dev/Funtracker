package com.contestpulse.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.TextSanitizer

@Entity(tableName = "contests")
data class ContestEntity(
    @PrimaryKey val id: String,
    val platform: String,
    val title: String,
    val url: String,
    val startTimeEpochSec: Long,
    val durationSeconds: Long,
) {
    fun toDomain(): Contest? {
        val parsedPlatform = Platform.fromWireName(platform) ?: return null
        if (!SafeUrlValidator.isAllowedContestUrl(url, parsedPlatform)) return null
        val safeTitle = TextSanitizer.sanitizeTitle(title)
        if (safeTitle.isEmpty()) return null
        return Contest(
            id = id,
            platform = parsedPlatform,
            title = safeTitle,
            url = url,
            startTimeEpochSec = startTimeEpochSec,
            durationSeconds = durationSeconds,
        )
    }

    companion object {
        fun fromDomain(contest: Contest): ContestEntity = ContestEntity(
            id = contest.id,
            platform = contest.platform.name,
            title = contest.title,
            url = contest.url,
            startTimeEpochSec = contest.startTimeEpochSec,
            durationSeconds = contest.durationSeconds,
        )
    }
}
