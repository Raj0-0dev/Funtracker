package com.contestpulse.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ContestTest {

    private val istZone = ZoneId.of("Asia/Kolkata")

    @Test
    fun `isHappeningToday returns true for contest later same local day`() {
        val now = ZonedDateTime.of(2026, 12, 27, 9, 0, 0, 0, istZone).toEpochSecond()
        val tonight = ZonedDateTime.of(2026, 12, 27, 20, 5, 0, 0, istZone).toEpochSecond()

        val contest = Contest(
            id = "cf:1",
            platform = Platform.CODEFORCES,
            title = "Round 999",
            url = "https://codeforces.com/contest/1",
            startTimeEpochSec = tonight,
            durationSeconds = 7200,
        )

        assertTrue(contest.isHappeningToday(istZone, now))
        assertFalse(contest.isLive(now))
        assertTrue(contest.formattedLocalStart(istZone, now).startsWith("Today"))
    }

    @Test
    fun `isHappeningToday returns false once contest has ended`() {
        val start = ZonedDateTime.of(2026, 12, 27, 8, 0, 0, 0, istZone).toEpochSecond()
        val nowAfterEnd = ZonedDateTime.of(2026, 12, 27, 11, 0, 0, 0, istZone).toEpochSecond()

        val contest = Contest(
            id = "lc:1",
            platform = Platform.LEETCODE,
            title = "Weekly",
            url = "https://leetcode.com/contest/weekly",
            startTimeEpochSec = start,
            durationSeconds = 5400,
        )

        assertFalse(contest.isHappeningToday(istZone, nowAfterEnd))
        assertTrue(contest.hasEnded(nowAfterEnd))
    }

    @Test
    fun `formattedDuration formats hours and minutes`() {
        val contest = Contest(
            id = "ac:1",
            platform = Platform.ATCODER,
            title = "ABC",
            url = "https://atcoder.jp/contests/abc",
            startTimeEpochSec = 1_800_000_000,
            durationSeconds = 6000,
        )
        assertEquals("1h 40m", contest.formattedDuration())
    }
}
