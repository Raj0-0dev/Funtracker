package com.contestpulse.feature.notifications

import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform

data class ReminderPlan(
    val contestsToNotifyNow: List<Contest>,
    val nextCheckDelaySeconds: Long?,
)

object ReminderEvaluator {

    private const val EARLY_WINDOW_SLACK_SEC = 5L * 60L
    private const val STARTED_GRACE_SEC = 10L * 60L

    fun evaluate(
        contests: List<Contest>,
        subscribedPlatforms: Set<Platform> = emptySet(),
        subscribedIds: Set<String> = emptySet(),
        mutedIds: Set<String> = emptySet(),
        notifiedIds: Set<String>,
        leadMinutes: Int,
        nowEpochSec: Long,
    ): ReminderPlan {
        val leadSeconds = leadMinutes * 60L
        val dueNow = ArrayList<Contest>()
        var nextReminderEpochSec: Long? = null

        for (contest in contests) {
            val isSubscribed = if (contest.platform in subscribedPlatforms) {
                contest.id !in mutedIds
            } else {
                contest.id in subscribedIds
            }
            if (!isSubscribed || contest.hasEnded(nowEpochSec) || contest.id in notifiedIds) continue

            val secondsUntilStart = contest.startTimeEpochSec - nowEpochSec
            val inReminderWindow = secondsUntilStart in -STARTED_GRACE_SEC..(leadSeconds + EARLY_WINDOW_SLACK_SEC)

            if (inReminderWindow) {
                dueNow.add(contest)
            } else if (secondsUntilStart > leadSeconds + EARLY_WINDOW_SLACK_SEC) {
                val targetEpochSec = contest.startTimeEpochSec - leadSeconds
                if (nextReminderEpochSec == null || targetEpochSec < nextReminderEpochSec) {
                    nextReminderEpochSec = targetEpochSec
                }
            }
        }

        val delaySeconds = nextReminderEpochSec?.let { target ->
            (target - nowEpochSec).coerceAtLeast(60L)
        }
        return ReminderPlan(
            contestsToNotifyNow = dueNow,
            nextCheckDelaySeconds = delaySeconds,
        )
    }
}
