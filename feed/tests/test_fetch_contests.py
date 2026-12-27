import json
import os
import tempfile
import unittest

from feed.fetch_contests import (
    is_safe_contest_url,
    load_previous_feed,
    parse_atcoder_html,
    parse_codechef_json,
    parse_codeforces_json,
    parse_leetcode_json,
    sanitize_title,
)


class FetchContestsParserTest(unittest.TestCase):
    NOW = 1_798_300_000  # Fixed reference timestamp

    def test_parse_codeforces_filters_finished_and_maps_fields(self) -> None:
        sample = json.dumps(
            {
                "status": "OK",
                "result": [
                    {
                        "id": 2055,
                        "name": "Codeforces Round 999 (Div. 2)",
                        "phase": "BEFORE",
                        "durationSeconds": 7200,
                        "startTimeSeconds": self.NOW + 3600,
                    },
                    {
                        "id": 2050,
                        "name": "Old Round",
                        "phase": "FINISHED",
                        "durationSeconds": 7200,
                        "startTimeSeconds": self.NOW - 10000,
                    },
                ],
            }
        )
        items = parse_codeforces_json(sample, now_sec=self.NOW)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0].id, "codeforces:2055")
        self.assertEqual(items[0].platform, "CODEFORCES")
        self.assertEqual(items[0].url, "https://codeforces.com/contest/2055")
        self.assertEqual(items[0].durationSeconds, 7200)

    def test_parse_leetcode_ignores_virtual_and_maps_slug(self) -> None:
        sample = json.dumps(
            {
                "data": {
                    "upcomingContests": [
                        {
                            "title": "Weekly Contest 480",
                            "titleSlug": "weekly-contest-480",
                            "startTime": self.NOW + 7200,
                            "duration": 5400,
                            "isVirtual": False,
                        },
                        {
                            "title": "Virtual Only",
                            "titleSlug": "virtual-only",
                            "startTime": self.NOW + 7200,
                            "duration": 5400,
                            "isVirtual": True,
                        },
                    ]
                }
            }
        )
        items = parse_leetcode_json(sample, now_sec=self.NOW)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0].id, "leetcode:weekly-contest-480")
        self.assertEqual(items[0].platform, "LEETCODE")
        self.assertEqual(items[0].url, "https://leetcode.com/contest/weekly-contest-480")

    def test_parse_codechef_combines_present_and_future(self) -> None:
        sample = json.dumps(
            {
                "status": "success",
                "present_contests": [
                    {
                        "contest_code": "START200",
                        "contest_name": "Starters 200",
                        "contest_start_date_iso": "2026-12-27T14:30:00+00:00",
                        "contest_duration": "120",
                    }
                ],
                "future_contests": [
                    {
                        "contest_code": "START201",
                        "contest_name": "Starters 201",
                        "contest_start_date_iso": "2027-01-03T14:30:00+00:00",
                        "contest_duration": "120",
                    }
                ],
            }
        )
        items = parse_codechef_json(sample, now_sec=1_798_000_000)
        self.assertEqual(len(items), 2)
        self.assertEqual(items[0].id, "codechef:START200")
        self.assertEqual(items[0].durationSeconds, 7200)
        self.assertEqual(items[1].url, "https://www.codechef.com/START201")

    def test_parse_atcoder_html_extracts_upcoming_rows(self) -> None:
        html = """
        <html><body>
        <div id="contest-table-upcoming">
          <table><tbody>
            <tr>
              <td><a href="#"><time class='fixtime fixtime-full'>2027-01-02 21:00:00+0900</time></a></td>
              <td><span>◉</span> <a href="/contests/abc450">AtCoder Beginner Contest 450</a></td>
              <td>01:40</td>
            </tr>
          </tbody></table>
        </div>
        </body></html>
        """
        items = parse_atcoder_html(html, now_sec=1_798_000_000)
        self.assertEqual(len(items), 1)
        self.assertEqual(items[0].id, "atcoder:abc450")
        self.assertEqual(items[0].platform, "ATCODER")
        self.assertEqual(items[0].title, "AtCoder Beginner Contest 450")
        self.assertEqual(items[0].durationSeconds, 6000)
        self.assertEqual(items[0].url, "https://atcoder.jp/contests/abc450")

    def test_load_previous_feed_drops_expired_contests(self) -> None:
        payload = {
            "version": 1,
            "contests": [
                {
                    "id": "codeforces:1",
                    "platform": "CODEFORCES",
                    "title": "Still Upcoming",
                    "url": "https://codeforces.com/contest/1",
                    "startTimeEpochSec": self.NOW + 1000,
                    "durationSeconds": 3600,
                },
                {
                    "id": "codeforces:2",
                    "platform": "CODEFORCES",
                    "title": "Ended",
                    "url": "https://codeforces.com/contest/2",
                    "startTimeEpochSec": self.NOW - 5000,
                    "durationSeconds": 1000,
                },
            ],
        }
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as tmp:
            json.dump(payload, tmp)
            tmp_path = tmp.name
        try:
            grouped = load_previous_feed(tmp_path, now_sec=self.NOW)
            self.assertEqual(len(grouped["CODEFORCES"]), 1)
            self.assertEqual(grouped["CODEFORCES"][0].id, "codeforces:1")
        finally:
            os.remove(tmp_path)

    def test_security_url_validation_and_title_sanitization(self) -> None:
        self.assertTrue(is_safe_contest_url("https://codeforces.com/contest/1", "CODEFORCES"))
        self.assertFalse(is_safe_contest_url("http://codeforces.com/contest/1", "CODEFORCES"))
        self.assertFalse(is_safe_contest_url("https://codeforces.com@evil.com/x", "CODEFORCES"))
        self.assertFalse(is_safe_contest_url("https://evil.com/contest/1", "CODEFORCES"))
        self.assertEqual(sanitize_title("Test\u202E Title\x07\nNow"), "Test Title Now")
        self.assertEqual(len(sanitize_title("X" * 300)), 160)

    def test_load_previous_feed_drops_spoofed_urls(self) -> None:
        payload = {
            "version": 1,
            "contests": [
                {
                    "id": "cf:evil",
                    "platform": "CODEFORCES",
                    "title": "Evil Redirect",
                    "url": "https://codeforces.com@evil.com/login",
                    "startTimeEpochSec": self.NOW + 1000,
                    "durationSeconds": 3600,
                }
            ],
        }
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as tmp:
            json.dump(payload, tmp)
            tmp_path = tmp.name
        try:
            grouped = load_previous_feed(tmp_path, now_sec=self.NOW)
            self.assertEqual(grouped, {})
        finally:
            os.remove(tmp_path)


if __name__ == "__main__":
    unittest.main()
