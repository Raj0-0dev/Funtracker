package com.contestpulse.core.network

import com.contestpulse.core.model.Platform
import org.junit.Assert.assertEquals
import org.junit.Test

class ContestParsersTest {

    private val now = 1_798_300_000L

    @Test
    fun `parses static feed json and filters ended contests`() {
        val raw = """
            {
              "version": 1,
              "generatedAtEpochSec": $now,
              "contests": [
                {
                  "id": "codeforces:2055",
                  "platform": "CODEFORCES",
                  "title": "Round 999",
                  "url": "https://codeforces.com/contest/2055",
                  "startTimeEpochSec": ${now + 3600},
                  "durationSeconds": 7200
                },
                {
                  "id": "leetcode:old",
                  "platform": "LEETCODE",
                  "title": "Old",
                  "url": "https://leetcode.com/contest/old",
                  "startTimeEpochSec": ${now - 10000},
                  "durationSeconds": 5400
                }
              ]
            }
        """.trimIndent()

        val items = StaticFeedFetcher.parseStaticFeedJson(raw, now)
        assertEquals(1, items.size)
        assertEquals(Platform.CODEFORCES, items.first().platform)
    }

    @Test
    fun `static feed rejects spoofed hosts, non-https urls, and strips bidi control chars`() {
        val raw = """
            {
              "version": 1,
              "generatedAtEpochSec": $now,
              "contests": [
                {
                  "id": "evil:1",
                  "platform": "CODEFORCES",
                  "title": "Fake Phishing",
                  "url": "https://codeforces.com@evil.com/phish",
                  "startTimeEpochSec": ${now + 3600},
                  "durationSeconds": 7200
                },
                {
                  "id": "evil:2",
                  "platform": "LEETCODE",
                  "title": "Plain HTTP",
                  "url": "http://leetcode.com/contest/weekly",
                  "startTimeEpochSec": ${now + 3600},
                  "durationSeconds": 5400
                },
                {
                  "id": "cf:valid",
                  "platform": "CODEFORCES",
                  "title": "Safe\u202E Contest\u0007 Name",
                  "url": "https://codeforces.com/contest/2056",
                  "startTimeEpochSec": ${now + 3600},
                  "durationSeconds": 7200
                }
              ]
            }
        """.trimIndent()

        val items = StaticFeedFetcher.parseStaticFeedJson(raw, now)
        assertEquals(1, items.size)
        assertEquals("Safe Contest Name", items.first().title)
    }

    @Test(expected = java.io.IOException::class)
    fun `static feed rejects stale feed older than 36 hours`() {
        val staleTimestamp = now - (40L * 3600L)
        val raw = """
            {
              "version": 1,
              "generatedAtEpochSec": $staleTimestamp,
              "contests": [
                {
                  "id": "cf:future",
                  "platform": "CODEFORCES",
                  "title": "Future Round",
                  "url": "https://codeforces.com/contest/2060",
                  "startTimeEpochSec": ${now + 86400},
                  "durationSeconds": 7200
                }
              ]
            }
        """.trimIndent()
        StaticFeedFetcher.parseStaticFeedJson(raw, now)
    }

    @Test
    fun `parses direct codeforces and atcoder payloads`() {
        val cfRaw = """
            {"status":"OK","result":[{"id":2055,"name":"CF Round","phase":"BEFORE","durationSeconds":7200,"startTimeSeconds":${now + 5000}}]}
        """.trimIndent()
        val cfItems = DirectPlatformFetcher.parseCodeforcesJson(cfRaw, now)
        assertEquals(1, cfItems.size)
        assertEquals("https://codeforces.com/contest/2055", cfItems[0].url)

        val acHtml = """
            <div id="contest-table-upcoming"><table><tbody>
              <tr>
                <td><time>2027-01-02 21:00:00+0900</time></td>
                <td><a href="/contests/abc450">AtCoder Beginner Contest 450</a></td>
                <td>01:40</td>
              </tr>
            </tbody></table></div>
        """.trimIndent()
        val acItems = DirectPlatformFetcher.parseAtCoderHtml(acHtml, 1_798_000_000L)
        assertEquals(1, acItems.size)
        assertEquals(6000L, acItems[0].durationSeconds)
    }
}
