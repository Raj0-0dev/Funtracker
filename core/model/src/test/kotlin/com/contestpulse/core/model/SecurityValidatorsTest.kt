package com.contestpulse.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityValidatorsTest {

    @Test
    fun `rejects non-https, userinfo spoofing, and wrong hosts`() {
        assertTrue(SafeUrlValidator.isAllowedContestUrl("https://codeforces.com/contest/2055", Platform.CODEFORCES))
        assertTrue(SafeUrlValidator.isAllowedContestUrl("https://leetcode.com/contest/weekly-480", Platform.LEETCODE))
        assertTrue(SafeUrlValidator.isAllowedContestUrl("https://www.codechef.com/START200", Platform.CODECHEF))
        assertTrue(SafeUrlValidator.isAllowedContestUrl("https://atcoder.jp/contests/abc450", Platform.ATCODER))

        assertFalse(SafeUrlValidator.isAllowedContestUrl("http://codeforces.com/contest/2055", Platform.CODEFORCES))
        assertFalse(SafeUrlValidator.isAllowedContestUrl("javascript:alert(1)", Platform.CODEFORCES))
        assertFalse(SafeUrlValidator.isAllowedContestUrl("https://codeforces.com@evil.com/contest/1", Platform.CODEFORCES))
        assertFalse(SafeUrlValidator.isAllowedContestUrl("https://evil.com/codeforces.com", Platform.CODEFORCES))
        assertFalse(SafeUrlValidator.isAllowedContestUrl("https://atcoder.jp/contests/abc1", Platform.CODEFORCES))
        assertFalse(SafeUrlValidator.isAllowedContestUrl("https://codeforces.com:8443/contest/1", Platform.CODEFORCES))
    }

    @Test
    fun `rejects placeholder and local feed urls`() {
        assertFalse(SafeUrlValidator.isAllowedFeedUrl("https://YOUR_GITHUB_USERNAME.github.io/repo/contests.json"))
        assertFalse(SafeUrlValidator.isAllowedFeedUrl("http://example.github.io/contests.json"))
        assertFalse(SafeUrlValidator.isAllowedFeedUrl("https://127.0.0.1/contests.json"))
        assertTrue(SafeUrlValidator.isAllowedFeedUrl("https://myuser.github.io/contestpulse/contests.json"))
    }

    @Test
    fun `strips bidi overrides, control chars, and caps title length`() {
        val spoofed = "Round\u202E 999\u0007\n\t(Div. 2)"
        assertEquals("Round 999 (Div. 2)", TextSanitizer.sanitizeTitle(spoofed))

        val huge = "A".repeat(300)
        val sanitized = TextSanitizer.sanitizeTitle(huge)
        assertEquals(160, sanitized.length)
        assertTrue(sanitized.endsWith("…"))
    }
}
