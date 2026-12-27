package com.contestpulse.core.network

class HybridContestRemoteSource(
    private val staticFeedFetcher: StaticFeedFetcher,
    private val directPlatformFetcher: DirectPlatformFetcher,
) : ContestNetworkSource {

    override suspend fun fetchUpcomingContests(nowEpochSec: Long): FetchResult {
        if (staticFeedFetcher.isConfigured()) {
            val staticResult = runCatching { staticFeedFetcher.fetch(nowEpochSec) }
            val contests = staticResult.getOrNull()
            if (!contests.isNullOrEmpty()) {
                return FetchResult(
                    contests = contests,
                    sourceLabel = "SF",
                    usedDirectFallback = false,
                )
            }
        }

        val directContests = directPlatformFetcher.fetchAll(nowEpochSec)
        return FetchResult(
            contests = directContests,
            sourceLabel = "DF",
            usedDirectFallback = true,
        )
    }

    companion object {
        fun createDefault(staticFeedUrl: String): ContestNetworkSource {
            val okHttp = SecureHttpClientFactory.create()
            return HybridContestRemoteSource(
                staticFeedFetcher = StaticFeedFetcher(staticFeedUrl, okHttp),
                directPlatformFetcher = DirectPlatformFetcher(okHttp),
            )
        }
    }
}
