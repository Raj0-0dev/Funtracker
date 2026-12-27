"""Automated competitive programming contest feed generator.

Uses only the Python standard library so GitHub Actions needs no third-party
packages. Fetches upcoming and live contests from Codeforces, LeetCode,
CodeChef, and AtCoder, with per-platform fallback to a previous feed file.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass, asdict
from datetime import datetime, timezone
from html.parser import HTMLParser
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from typing import Any

USER_AGENT = "ContestPulseFeedBot/1.0 (+https://github.com)"
TIMEOUT_SECONDS = 20
MAX_RESPONSE_BYTES = 4 * 1024 * 1024
MAX_TITLE_LENGTH = 160
MAX_CONTESTS_OUTPUT = 200

ALLOWED_PLATFORM_HOSTS = {
    "CODEFORCES": {"codeforces.com", "www.codeforces.com"},
    "LEETCODE": {"leetcode.com", "www.leetcode.com"},
    "CODECHEF": {"codechef.com", "www.codechef.com"},
    "ATCODER": {"atcoder.jp", "www.atcoder.jp"},
}

BIDI_AND_CONTROL_RE = re.compile(r"[\x00-\x1f\x7f\u202a-\u202e\u2066-\u2069]")


def sanitize_title(raw: str) -> str:
    cleaned = BIDI_AND_CONTROL_RE.sub(" ", raw)
    collapsed = re.sub(r"\s+", " ", cleaned).strip()
    if len(collapsed) > MAX_TITLE_LENGTH:
        return collapsed[: MAX_TITLE_LENGTH - 1].rstrip() + "…"
    return collapsed


def is_safe_contest_url(url: str, platform: str) -> bool:
    if not url or len(url) > 512:
        return False
    parsed = urllib.parse.urlparse(url.strip())
    if parsed.scheme.lower() != "https" or parsed.username or parsed.password:
        return False
    if parsed.port not in (None, 443):
        return False
    host = (parsed.hostname or "").lower()
    return host in ALLOWED_PLATFORM_HOSTS.get(platform, set())


@dataclass(frozen=True)
class ContestItem:
    id: str
    platform: str
    title: str
    url: str
    startTimeEpochSec: int
    durationSeconds: int

    @property
    def end_time_epoch_sec(self) -> int:
        return self.startTimeEpochSec + self.durationSeconds


def _http_get(url: str, headers: dict[str, str] | None = None) -> str:
    req_headers = {"User-Agent": USER_AGENT, "Accept": "application/json,text/html"}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, headers=req_headers, method="GET")
    with urllib.request.urlopen(req, timeout=TIMEOUT_SECONDS) as resp:
        raw_bytes = resp.read(MAX_RESPONSE_BYTES + 1)
        if len(raw_bytes) > MAX_RESPONSE_BYTES:
            raise ValueError(f"HTTP response exceeded {MAX_RESPONSE_BYTES} bytes limit")
        return raw_bytes.decode("utf-8", errors="replace")


def _http_post_json(url: str, payload: dict[str, Any]) -> str:
    body = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=body,
        headers={
            "User-Agent": USER_AGENT,
            "Content-Type": "application/json",
            "Accept": "application/json",
            "Referer": "https://leetcode.com/contest/",
        },
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=TIMEOUT_SECONDS) as resp:
        raw_bytes = resp.read(MAX_RESPONSE_BYTES + 1)
        if len(raw_bytes) > MAX_RESPONSE_BYTES:
            raise ValueError(f"HTTP response exceeded {MAX_RESPONSE_BYTES} bytes limit")
        return raw_bytes.decode("utf-8", errors="replace")


def parse_codeforces_json(raw: str, now_sec: int | None = None) -> list[ContestItem]:
    now = int(time.time()) if now_sec is None else now_sec
    data = json.loads(raw)
    if data.get("status") != "OK":
        raise ValueError(f"Codeforces returned non-OK status: {data.get('status')}")

    contests: list[ContestItem] = []
    for row in data.get("result", []):
        phase = row.get("phase")
        if phase not in ("BEFORE", "CODING"):
            continue
        start_sec = int(row["startTimeSeconds"])
        duration_sec = int(row["durationSeconds"])
        if start_sec + duration_sec <= now:
            continue
        cid = str(row["id"])
        title = sanitize_title(str(row["name"]))
        url = f"https://codeforces.com/contest/{cid}"
        if not title or not is_safe_contest_url(url, "CODEFORCES") or duration_sec < 60:
            continue
        contests.append(
            ContestItem(
                id=f"codeforces:{cid}",
                platform="CODEFORCES",
                title=title,
                url=url,
                startTimeEpochSec=start_sec,
                durationSeconds=duration_sec,
            )
        )
    return contests


def parse_leetcode_json(raw: str, now_sec: int | None = None) -> list[ContestItem]:
    now = int(time.time()) if now_sec is None else now_sec
    data = json.loads(raw)
    rows = data.get("data", {}).get("upcomingContests")
    if rows is None:
        raise ValueError("LeetCode response missing data.upcomingContests")

    contests: list[ContestItem] = []
    for row in rows:
        if row.get("isVirtual"):
            continue
        slug = str(row["titleSlug"]).strip()
        start_sec = int(row["startTime"])
        duration_sec = int(row["duration"])
        if start_sec + duration_sec <= now:
            continue
        title = sanitize_title(str(row["title"]))
        url = f"https://leetcode.com/contest/{slug}"
        if not title or not is_safe_contest_url(url, "LEETCODE") or duration_sec < 60:
            continue
        contests.append(
            ContestItem(
                id=f"leetcode:{slug}",
                platform="LEETCODE",
                title=title,
                url=url,
                startTimeEpochSec=start_sec,
                durationSeconds=duration_sec,
            )
        )
    return contests


def _parse_iso_to_epoch(iso_str: str) -> int:
    normalized = iso_str.strip()
    if normalized.endswith("Z"):
        normalized = normalized[:-1] + "+00:00"
    dt = datetime.fromisoformat(normalized)
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return int(dt.timestamp())


def parse_codechef_json(raw: str, now_sec: int | None = None) -> list[ContestItem]:
    now = int(time.time()) if now_sec is None else now_sec
    data = json.loads(raw)
    if data.get("status") not in ("success", None):
        raise ValueError(f"CodeChef status error: {data.get('status')}")

    raw_rows = list(data.get("present_contests", [])) + list(data.get("future_contests", []))
    contests: list[ContestItem] = []
    seen_codes: set[str] = set()
    for row in raw_rows:
        code = str(row["contest_code"]).strip()
        if not code or code in seen_codes:
            continue
        seen_codes.add(code)

        start_iso = row.get("contest_start_date_iso")
        if not start_iso:
            continue
        start_sec = _parse_iso_to_epoch(str(start_iso))

        duration_raw = row.get("contest_duration")
        end_iso = row.get("contest_end_date_iso")
        if duration_raw is not None and str(duration_raw).isdigit():
            duration_sec = int(duration_raw) * 60
        elif end_iso:
            duration_sec = max(0, _parse_iso_to_epoch(str(end_iso)) - start_sec)
        else:
            duration_sec = 7200

        if start_sec + duration_sec <= now:
            continue

        title = sanitize_title(str(row["contest_name"]))
        url = f"https://www.codechef.com/{code}"
        if not title or not is_safe_contest_url(url, "CODECHEF") or duration_sec < 60:
            continue

        contests.append(
            ContestItem(
                id=f"codechef:{code}",
                platform="CODECHEF",
                title=title,
                url=url,
                startTimeEpochSec=start_sec,
                durationSeconds=duration_sec,
            )
        )
    return contests


class _AtCoderTableParser(HTMLParser):
    """Extracts rows from #contest-table-action and #contest-table-upcoming."""

    TARGET_TABLES = {"contest-table-action", "contest-table-upcoming"}

    def __init__(self) -> None:
        super().__init__()
        self._table_depth = 0
        self._in_target_table = False
        self._in_tbody = False
        self._in_tr = False
        self._in_td = False
        self._in_link = False
        self._current_cells: list[str] = []
        self._current_cell_parts: list[str] = []
        self._current_href: str | None = None
        self.rows: list[tuple[str, str, str, str]] = []  # (time_text, title, href, duration)

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attr_map = dict(attrs)
        if tag == "div":
            div_id = attr_map.get("id")
            if div_id in self.TARGET_TABLES:
                self._in_target_table = True
                self._table_depth = 1
            elif self._in_target_table:
                self._table_depth += 1
        elif self._in_target_table and tag == "tbody":
            self._in_tbody = True
        elif self._in_tbody and tag == "tr":
            self._in_tr = True
            self._current_cells = []
            self._current_href = None
        elif self._in_tr and tag == "td":
            self._in_td = True
            self._current_cell_parts = []
        elif self._in_td and tag == "a":
            href = attr_map.get("href") or ""
            if href.startswith("/contests/") and self._current_href is None:
                self._current_href = href
            self._in_link = True

    def handle_endtag(self, tag: str) -> None:
        if tag == "div" and self._in_target_table:
            self._table_depth -= 1
            if self._table_depth <= 0:
                self._in_target_table = False
                self._in_tbody = False
        elif tag == "tbody" and self._in_target_table:
            self._in_tbody = False
        elif tag == "tr" and self._in_tr:
            self._in_tr = False
            if len(self._current_cells) >= 3 and self._current_href:
                self.rows.append(
                    (
                        self._current_cells[0].strip(),
                        self._current_cells[1].strip(),
                        self._current_href.strip(),
                        self._current_cells[2].strip(),
                    )
                )
        elif tag == "td" and self._in_td:
            self._in_td = False
            self._current_cells.append("".join(self._current_cell_parts))
        elif tag == "a":
            self._in_link = False

    def handle_data(self, data: str) -> None:
        if self._in_td:
            self._current_cell_parts.append(data)


def _parse_atcoder_duration(duration_text: str) -> int:
    match = re.match(r"^\s*(\d+):(\d{2})\s*$", duration_text)
    if not match:
        return 6000
    hours, minutes = int(match.group(1)), int(match.group(2))
    return (hours * 3600) + (minutes * 60)


def _parse_atcoder_time(time_text: str) -> int:
    # AtCoder renders e.g. "2026-12-27 21:00:00+0900"
    cleaned = re.sub(r"\s+", " ", time_text).strip()
    match = re.search(r"(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}[+-]\d{4})", cleaned)
    if not match:
        raise ValueError(f"Unrecognized AtCoder timestamp: {time_text}")
    dt = datetime.strptime(match.group(1), "%Y-%m-%d %H:%M:%S%z")
    return int(dt.timestamp())


def parse_atcoder_html(raw: str, now_sec: int | None = None) -> list[ContestItem]:
    now = int(time.time()) if now_sec is None else now_sec
    parser = _AtCoderTableParser()
    parser.feed(raw)

    contests: list[ContestItem] = []
    seen_ids: set[str] = set()
    for time_text, title_raw, href, duration_text in parser.rows:
        slug = href.rstrip("/").split("/")[-1]
        if not slug or slug in seen_ids:
            continue
        seen_ids.add(slug)

        start_sec = _parse_atcoder_time(time_text)
        duration_sec = _parse_atcoder_duration(duration_text)
        if start_sec + duration_sec <= now:
            continue

        # Strip AtCoder rating prefix symbols like "◉ " or "Ⓐ " if present
        title = sanitize_title(title_raw.lstrip("◉ⒶⒽ "))
        url = f"https://atcoder.jp{href}"
        if not title or not is_safe_contest_url(url, "ATCODER") or duration_sec < 60:
            continue
        contests.append(
            ContestItem(
                id=f"atcoder:{slug}",
                platform="ATCODER",
                title=title,
                url=url,
                startTimeEpochSec=start_sec,
                durationSeconds=duration_sec,
            )
        )
    return contests


def fetch_codeforces(now_sec: int) -> list[ContestItem]:
    raw = _http_get("https://codeforces.com/api/contest.list?gym=false")
    return parse_codeforces_json(raw, now_sec)


def fetch_leetcode(now_sec: int) -> list[ContestItem]:
    query = (
        "query upcomingContests { "
        "upcomingContests { title titleSlug startTime duration isVirtual } "
        "}"
    )
    raw = _http_post_json("https://leetcode.com/graphql", {"query": query})
    return parse_leetcode_json(raw, now_sec)


def fetch_codechef(now_sec: int) -> list[ContestItem]:
    raw = _http_get(
        "https://www.codechef.com/api/list/contests/all"
        "?sort_by=START&sorting_order=asc&offset=0&mode=all"
    )
    return parse_codechef_json(raw, now_sec)


def fetch_atcoder(now_sec: int) -> list[ContestItem]:
    raw = _http_get("https://atcoder.jp/contests/")
    return parse_atcoder_html(raw, now_sec)


def load_previous_feed(source: str | None, now_sec: int) -> dict[str, list[ContestItem]]:
    grouped: dict[str, list[ContestItem]] = {}
    if not source:
        return grouped
    try:
        if source.startswith("https://"):
            raw = _http_get(source)
        elif source.startswith("http://"):
            raise ValueError("Insecure http:// previous feed URL rejected")
        else:
            with open(source, "r", encoding="utf-8") as f:
                raw = f.read(MAX_RESPONSE_BYTES)
        data = json.loads(raw)
        for item in data.get("contests", []):
            platform = str(item["platform"])
            url = str(item["url"])
            title = sanitize_title(str(item["title"]))
            if not title or not is_safe_contest_url(url, platform):
                continue
            contest = ContestItem(
                id=str(item["id"])[:100],
                platform=platform,
                title=title,
                url=url,
                startTimeEpochSec=int(item["startTimeEpochSec"]),
                durationSeconds=int(item["durationSeconds"]),
            )
            if contest.end_time_epoch_sec > now_sec:
                grouped.setdefault(contest.platform, []).append(contest)
    except Exception as exc:
        print(f"Warning: could not load previous feed ({exc})", file=sys.stderr)
    return grouped


def build_feed(previous_source: str | None = None, now_sec: int | None = None) -> dict[str, Any]:
    now = int(time.time()) if now_sec is None else now_sec
    previous_by_platform = load_previous_feed(previous_source, now)

    fetchers = {
        "CODEFORCES": fetch_codeforces,
        "LEETCODE": fetch_leetcode,
        "CODECHEF": fetch_codechef,
        "ATCODER": fetch_atcoder,
    }

    all_contests: list[ContestItem] = []
    sources_status: dict[str, str] = {}
    ok_count = 0

    for platform, fn in fetchers.items():
        try:
            items = fn(now)
            all_contests.extend(items)
            sources_status[platform.lower()] = "ok"
            ok_count += 1
        except Exception as exc:
            print(f"Error fetching {platform}: {exc}", file=sys.stderr)
            fallback_items = previous_by_platform.get(platform, [])
            all_contests.extend(fallback_items)
            sources_status[platform.lower()] = "fallback" if fallback_items else "error"

    if ok_count == 0 and not all_contests:
        raise RuntimeError("All contest platform fetchers failed and no fallback data exists.")

    all_contests.sort(key=lambda c: (c.startTimeEpochSec, c.platform, c.title))
    all_contests = all_contests[:MAX_CONTESTS_OUTPUT]

    return {
        "version": 1,
        "generatedAtEpochSec": now,
        "sources": sources_status,
        "contests": [asdict(c) for c in all_contests],
    }


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate ContestPulse static JSON feed.")
    parser.add_argument("--output", required=True, help="Path to write contests.json")
    parser.add_argument(
        "--previous-feed",
        default=None,
        help="Optional file path or URL to previous contests.json for per-platform fallback",
    )
    args = parser.parse_args()

    feed = build_feed(previous_source=args.previous_feed)
    with open(args.output, "w", encoding="utf-8") as f:
        json.dump(feed, f, indent=2, ensure_ascii=False)

    print(
        f"Wrote {len(feed['contests'])} contests to {args.output} "
        f"(sources={feed['sources']})"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
