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

    @Test
    fun `formattedCornerBadge shows TODAY, TOMORROW, IN 2 DAYS, and date`() {
        val now = ZonedDateTime.of(2026, 12, 27, 12, 0, 0, 0, istZone).toEpochSecond()
        val in1Day = ZonedDateTime.of(2026, 12, 28, 20, 5, 0, 0, istZone).toEpochSecond()
        val in2Days = ZonedDateTime.of(2026, 12, 29, 20, 5, 0, 0, istZone).toEpochSecond()
        val in5Days = ZonedDateTime.of(2027, 1, 1, 20, 5, 0, 0, istZone).toEpochSecond()

        val tomorrowContest = Contest("cf:1", Platform.CODEFORCES, "Tmrw", "https://codeforces.com/contest/1", in1Day, 7200)
        val twoDaysContest = Contest("cf:2", Platform.CODEFORCES, "Good Bye 2026", "https://codeforces.com/contest/2", in2Days, 10800)
        val laterContest = Contest("cf:3", Platform.CODEFORCES, "Jan", "https://codeforces.com/contest/3", in5Days, 7200)

        assertEquals("Tomorrow", tomorrowContest.formattedCornerBadge(istZone, now))
        assertEquals("28 Dec • 20:05", tomorrowContest.formattedShortDayAndTime(istZone, now))
        assertEquals("2 days", twoDaysContest.formattedCornerBadge(istZone, now))
        assertEquals("29 Dec • 20:05", twoDaysContest.formattedShortDayAndTime(istZone, now))
        assertEquals("1 Jan", laterContest.formattedCornerBadge(istZone, now))
        assertEquals("Fri • 20:05", laterContest.formattedShortDayAndTime(istZone, now))
    }
}
