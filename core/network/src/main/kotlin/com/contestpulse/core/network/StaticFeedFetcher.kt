package com.contestpulse.core.network

import com.contestpulse.core.model.Contest
import com.contestpulse.core.model.Platform
import com.contestpulse.core.model.SafeUrlValidator
import com.contestpulse.core.model.TextSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

@Serializable
data class StaticFeedResponseDto(
    val version: Int = 1,
    val generatedAtEpochSec: Long = 0L,
    val contests: List<StaticFeedContestDto> = emptyList(),
)

@Serializable
data class StaticFeedContestDto(
    val id: String,
    val platform: String,
    val title: String,
    val url: String,
    val startTimeEpochSec: Long,
    val durationSeconds: Long,
)

class StaticFeedFetcher(
    private val feedUrl: String,
    private val client: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun isConfigured(): Boolean = SafeUrlValidator.isAllowedFeedUrl(feedUrl)

    suspend fun fetch(nowEpochSec: Long): List<Contest> = withContext(Dispatchers.IO) {
        require(isConfigured()) { "Static feed URL must be a valid configured HTTPS URL." }

        val request = Request.Builder()
            .url(feedUrl.trim())
            .header("Accept", "application/json")
            .header("User-Agent", "ContestPulseAndroid/1.0")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Static feed HTTP ${response.code}")
            }
            val body = SecureHttpClientFactory.readBoundedBody(response)
            parseStaticFeedJson(body, nowEpochSec, json)
        }
    }

    companion object {
        private const val MAX_PARSED_CONTESTS = 200
        private const val MAX_FEED_AGE_SECONDS = 36L * 3600L

        fun parseStaticFeedJson(
            raw: String,
            nowEpochSec: Long,
            json: Json = Json { ignoreUnknownKeys = true },
        ): List<Contest> {
            val parsed = json.decodeFromString<StaticFeedResponseDto>(raw)
            if (parsed.generatedAtEpochSec > 0L && nowEpochSec - parsed.generatedAtEpochSec > MAX_FEED_AGE_SECONDS) {
                throw IOException("Static feed is older than 36 hours; falling back to direct fetch")
            }
            return parsed.contests.asSequence().mapNotNull { dto ->
                val platform = Platform.fromWireName(dto.platform) ?: return@mapNotNull null
                if (!SafeUrlValidator.isAllowedContestUrl(dto.url, platform)) return@mapNotNull null
                if (!TextSanitizer.isValidDuration(dto.durationSeconds)) return@mapNotNull null
                val title = TextSanitizer.sanitizeTitle(dto.title)
                if (title.isEmpty()) return@mapNotNull null
                val contest = Contest(
                    id = dto.id.take(100),
                    platform = platform,
                    title = title,
                    url = dto.url.trim(),
                    startTimeEpochSec = dto.startTimeEpochSec,
                    durationSeconds = dto.durationSeconds,
                )
                if (contest.hasEnded(nowEpochSec)) null else contest
            }
                .sortedBy { it.startTimeEpochSec }
                .take(MAX_PARSED_CONTESTS)
                .toList()
        }
    }
}
