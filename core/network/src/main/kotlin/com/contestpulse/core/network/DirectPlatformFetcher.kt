package com.contestpulse.core.network

import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.TextSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class DirectPlatformFetcher(
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun fetchAll(nowEpochSec: Long): List<Contest> = coroutineScope {
        val jobs = listOf(
            async { runCatching { fetchCodeforces(nowEpochSec) } },
            async { runCatching { fetchLeetCode(nowEpochSec) } },
            async { runCatching { fetchCodeChef(nowEpochSec) } },
            async { runCatching { fetchAtCoder(nowEpochSec) } },
        )
        val results = jobs.awaitAll()
        val combined = results.flatMap { it.getOrDefault(emptyList()) }
        if (combined.isEmpty() && results.all { it.isFailure }) {
            val firstError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            throw IOException("All direct platform fetches failed", firstError)
        }
        combined.sortedWith(compareBy<Contest> { it.startTimeEpochSec }.thenBy { it.platform.name })
    }

    private suspend fun fetchCodeforces(nowEpochSec: Long): List<Contest> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://codeforces.com/api/contest.list?gym=false")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Codeforces HTTP ${resp.code}")
            val body = SecureHttpClientFactory.readBoundedBody(resp)
            parseCodeforcesJson(body, nowEpochSec, json)
        }
    }

    private suspend fun fetchLeetCode(nowEpochSec: Long): List<Contest> = withContext(Dispatchers.IO) {
        val queryPayload = """{"query":"query upcomingContests { upcomingContests { title titleSlug startTime duration isVirtual } }"}"""
        val req = Request.Builder()
            .url("https://leetcode.com/graphql")
            .header("User-Agent", USER_AGENT)
            .header("Referer", "https://leetcode.com/contest/")
            .post(queryPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("LeetCode HTTP ${resp.code}")
            val body = SecureHttpClientFactory.readBoundedBody(resp)
            parseLeetCodeJson(body, nowEpochSec, json)
        }
    }

    private suspend fun fetchCodeChef(nowEpochSec: Long): List<Contest> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://www.codechef.com/api/list/contests/all?sort_by=START&sorting_order=asc&offset=0&mode=all")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("CodeChef HTTP ${resp.code}")
            val body = SecureHttpClientFactory.readBoundedBody(resp)
            parseCodeChefJson(body, nowEpochSec, json)
        }
    }

    private suspend fun fetchAtCoder(nowEpochSec: Long): List<Contest> = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://atcoder.jp/contests/")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("AtCoder HTTP ${resp.code}")
            val body = SecureHttpClientFactory.readBoundedBody(resp)
            parseAtCoderHtml(body, nowEpochSec)
        }
    }

    companion object {
        private const val USER_AGENT = "ContestPulseAndroid/1.0"
        private val ATCODER_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssZ")

        fun parseCodeforcesJson(
            raw: String,
            nowEpochSec: Long,
            json: Json = Json { ignoreUnknownKeys = true },
        ): List<Contest> {
            val dto = json.decodeFromString<CfResponseDto>(raw)
            if (dto.status != "OK") throw IOException("Codeforces status=${dto.status}")
            return dto.result.mapNotNull { row ->
                if (row.phase != "BEFORE" && row.phase != "CODING") return@mapNotNull null
                val start = row.startTimeSeconds ?: return@mapNotNull null
                val title = TextSanitizer.sanitizeTitle(row.name)
                val url = "https://codeforces.com/contest/${row.id}"
                if (title.isEmpty() || !TextSanitizer.isValidDuration(row.durationSeconds)) return@mapNotNull null
                if (!SafeUrlValidator.isAllowedContestUrl(url, Platform.CODEFORCES)) return@mapNotNull null
                val contest = Contest(
                    id = "codeforces:${row.id}",
                    platform = Platform.CODEFORCES,
                    title = title,
                    url = url,
                    startTimeEpochSec = start,
                    durationSeconds = row.durationSeconds,
                )
                if (contest.hasEnded(nowEpochSec)) null else contest
            }
        }

        fun parseLeetCodeJson(
            raw: String,
            nowEpochSec: Long,
            json: Json = Json { ignoreUnknownKeys = true },
        ): List<Contest> {
            val dto = json.decodeFromString<LcGraphQlResponseDto>(raw)
            return dto.data?.upcomingContests.orEmpty().mapNotNull { row ->
                if (row.isVirtual) return@mapNotNull null
                val slug = row.titleSlug.trim()
                val title = TextSanitizer.sanitizeTitle(row.title)
                val url = "https://leetcode.com/contest/$slug"
                if (title.isEmpty() || !TextSanitizer.isValidDuration(row.duration)) return@mapNotNull null
                if (!SafeUrlValidator.isAllowedContestUrl(url, Platform.LEETCODE)) return@mapNotNull null
                val contest = Contest(
                    id = "leetcode:$slug",
                    platform = Platform.LEETCODE,
                    title = title,
                    url = url,
                    startTimeEpochSec = row.startTime,
                    durationSeconds = row.duration,
                )
                if (contest.hasEnded(nowEpochSec)) null else contest
            }
        }

        fun parseCodeChefJson(
            raw: String,
            nowEpochSec: Long,
            json: Json = Json { ignoreUnknownKeys = true },
        ): List<Contest> {
            val dto = json.decodeFromString<CcResponseDto>(raw)
            val rows = (dto.presentContests + dto.futureContests).distinctBy { it.contestCode }
            return rows.mapNotNull { row ->
                val iso = row.contestStartDateIso ?: return@mapNotNull null
                val startSec = runCatching { OffsetDateTime.parse(iso).toEpochSecond() }
                    .getOrElse { return@mapNotNull null }
                val durationMin = row.contestDuration?.toLongOrNull() ?: 120L
                val durationSec = durationMin * 60L
                val title = TextSanitizer.sanitizeTitle(row.contestName)
                val url = "https://www.codechef.com/${row.contestCode.trim()}"
                if (title.isEmpty() || !TextSanitizer.isValidDuration(durationSec)) return@mapNotNull null
                if (!SafeUrlValidator.isAllowedContestUrl(url, Platform.CODECHEF)) return@mapNotNull null
                val contest = Contest(
                    id = "codechef:${row.contestCode.trim()}",
                    platform = Platform.CODECHEF,
                    title = title,
                    url = url,
                    startTimeEpochSec = startSec,
                    durationSeconds = durationSec,
                )
                if (contest.hasEnded(nowEpochSec)) null else contest
            }
        }

        fun parseAtCoderHtml(raw: String, nowEpochSec: Long): List<Contest> {
            val doc = Jsoup.parse(raw)
            val tables = listOfNotNull(
                doc.getElementById("contest-table-action"),
                doc.getElementById("contest-table-upcoming"),
            )
            val seen = HashSet<String>()
            val contests = ArrayList<Contest>()
            for (table in tables) {
                for (tr in table.select("tbody tr")) {
                    val tds = tr.select("td")
                    if (tds.size < 3) continue
                    val link = tds[1].selectFirst("a[href^=/contests/]") ?: continue
                    val href = link.attr("href").trim()
                    val slug = href.trimEnd('/').substringAfterLast('/')
                    if (slug.isEmpty() || !seen.add(slug)) continue

                    val timeText = tds[0].text().trim()
                    val startSec = runCatching {
                        ZonedDateTime.parse(timeText, ATCODER_TIME_FMT).toEpochSecond()
                    }.getOrNull()
                        ?: runCatching { Instant.parse(timeText).epochSecond }.getOrNull()
                        ?: continue
                    val durationParts = tds[2].text().trim().split(":")
                    val durationSec = if (durationParts.size == 2) {
                        val h = durationParts[0].toLongOrNull() ?: 1L
                        val m = durationParts[1].toLongOrNull() ?: 40L
                        (h * 3600L) + (m * 60L)
                    } else {
                        6000L
                    }
                    val title = TextSanitizer.sanitizeTitle(link.text())
                    val url = "https://atcoder.jp$href"
                    if (title.isEmpty() || !TextSanitizer.isValidDuration(durationSec)) continue
                    if (!SafeUrlValidator.isAllowedContestUrl(url, Platform.ATCODER)) continue
                    val contest = Contest(
                        id = "atcoder:$slug",
                        platform = Platform.ATCODER,
                        title = title,
                        url = url,
                        startTimeEpochSec = startSec,
                        durationSeconds = durationSec,
                    )
                    if (!contest.hasEnded(nowEpochSec)) {
                        contests.add(contest)
                    }
                }
            }
            return contests
        }
    }
}

@Serializable
private data class CfResponseDto(
    val status: String,
    val result: List<CfContestDto> = emptyList(),
)

@Serializable
private data class CfContestDto(
    val id: Long,
    val name: String,
    val phase: String,
    val durationSeconds: Long,
    val startTimeSeconds: Long? = null,
)

@Serializable
private data class LcGraphQlResponseDto(
    val data: LcDataDto? = null,
)

@Serializable
private data class LcDataDto(
    val upcomingContests: List<LcContestDto> = emptyList(),
)

@Serializable
private data class LcContestDto(
    val title: String,
    val titleSlug: String,
    val startTime: Long,
    val duration: Long,
    val isVirtual: Boolean = false,
)

@Serializable
private data class CcResponseDto(
    @SerialName("present_contests") val presentContests: List<CcContestDto> = emptyList(),
    @SerialName("future_contests") val futureContests: List<CcContestDto> = emptyList(),
)

@Serializable
private data class CcContestDto(
    @SerialName("contest_code") val contestCode: String,
    @SerialName("contest_name") val contestName: String,
    @SerialName("contest_start_date_iso") val contestStartDateIso: String? = null,
    @SerialName("contest_duration") val contestDuration: String? = null,
)
