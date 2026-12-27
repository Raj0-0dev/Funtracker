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

        val unsubscribedDue = Contest(
            id = "cc:4",
            platform = Platform.CODECHEF,
            title = "Starters",
            url = "https://www.codechef.com/START1",
            startTimeEpochSec = now + 15 * 60L,
            durationSeconds = 7200L,
        )

        val plan = ReminderEvaluator.evaluate(
            contests = listOf(due, alreadyNotified, later, unsubscribedDue),
            subscribedIds = setOf("cf:1", "lc:2", "ac:3"),
            notifiedIds = setOf("lc:2"),
            leadMinutes = 30,
            nowEpochSec = now,
        )

        assertEquals(listOf("cf:1"), plan.contestsToNotifyNow.map { it.id })
        assertEquals(3 * 3600L - 30 * 60L, plan.nextCheckDelaySeconds)
    }

    @Test
    fun `returns null delay when no subscribed future contests remain`() {
        val unsubscribed = Contest(
            id = "cf:9",
            platform = Platform.CODEFORCES,
            title = "Round 1009",
            url = "https://codeforces.com/contest/9",
            startTimeEpochSec = now + 3600L,
            durationSeconds = 7200L,
        )
        val plan = ReminderEvaluator.evaluate(
            contests = listOf(unsubscribed),
            subscribedIds = emptySet(),
            notifiedIds = emptySet(),
            leadMinutes = 30,
            nowEpochSec = now,
        )
        assertEquals(0, plan.contestsToNotifyNow.size)
        assertNull(plan.nextCheckDelaySeconds)
    }

    @Test
    fun `platform subscription notifies all except muted contests`() {
        val cf1 = Contest(
            id = "cf:101",
            platform = Platform.CODEFORCES,
            title = "CF 101",
            url = "https://codeforces.com/contest/101",
            startTimeEpochSec = now + 20 * 60L,
            durationSeconds = 7200L,
        )
        val cfMuted = Contest(
            id = "cf:102",
            platform = Platform.CODEFORCES,
            title = "CF 102",
            url = "https://codeforces.com/contest/102",
            startTimeEpochSec = now + 15 * 60L,
            durationSeconds = 7200L,
        )
        val lcOther = Contest(
            id = "lc:201",
            platform = Platform.LEETCODE,
            title = "Weekly 201",
            url = "https://leetcode.com/contest/weekly-201",
            startTimeEpochSec = now + 10 * 60L,
            durationSeconds = 5400L,
        )

        val plan = ReminderEvaluator.evaluate(
            contests = listOf(cf1, cfMuted, lcOther),
            subscribedPlatforms = setOf(Platform.CODEFORCES),
            mutedIds = setOf("cf:102"),
            notifiedIds = emptySet(),
            leadMinutes = 30,
            nowEpochSec = now,
        )

        assertEquals(listOf("cf:101"), plan.contestsToNotifyNow.map { it.id })
    }
}
