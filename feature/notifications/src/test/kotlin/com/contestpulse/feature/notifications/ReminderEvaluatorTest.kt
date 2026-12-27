package com.contestpulse.feature.notifications

import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderEvaluatorTest {

    private val now = 1_800_000_000L

    @Test
    fun `triggers contest inside 30 min window and skips already notified`() {
        val due = Contest(
            id = "cf:1",
            platform = Platform.CODEFORCES,
            title = "Round 1000",
            url = "https://codeforces.com/contest/1",
            startTimeEpochSec = now + 25 * 60L,
            durationSeconds = 7200L,
        )
        val alreadyNotified = Contest(
            id = "lc:2",
            platform = Platform.LEETCODE,
            title = "Weekly",
            url = "https://leetcode.com/contest/weekly",
            startTimeEpochSec = now + 20 * 60L,
            durationSeconds = 5400L,
        )
        val later = Contest(
            id = "ac:3",
            platform = Platform.ATCODER,
            title = "ABC",
            url = "https://atcoder.jp/contests/abc",
            startTimeEpochSec = now + 3 * 3600L,
            durationSeconds = 6000L,
        )

        val plan = ReminderEvaluator.evaluate(
            contests = listOf(due, alreadyNotified, later),
            notifiedIds = setOf("lc:2"),
            leadMinutes = 30,
            nowEpochSec = now,
        )

        assertEquals(listOf("cf:1"), plan.contestsToNotifyNow.map { it.id })
        assertEquals(3 * 3600L - 30 * 60L, plan.nextCheckDelaySeconds)
    }

    @Test
    fun `returns null delay when no future contests remain`() {
        val plan = ReminderEvaluator.evaluate(
            contests = emptyList(),
            notifiedIds = emptySet(),
            leadMinutes = 30,
            nowEpochSec = now,
        )
        assertEquals(0, plan.contestsToNotifyNow.size)
        assertNull(plan.nextCheckDelaySeconds)
    }
}
