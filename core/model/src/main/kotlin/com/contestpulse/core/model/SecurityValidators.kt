package com.contestpulse.core.model

import java.net.URI

object SafeUrlValidator {

    private val platformAllowedHosts: Map<Platform, Set<String>> = mapOf(
        Platform.CODEFORCES to setOf("codeforces.com", "www.codeforces.com"),
        Platform.LEETCODE to setOf("leetcode.com", "www.leetcode.com"),
        Platform.CODECHEF to setOf("codechef.com", "www.codechef.com"),
        Platform.ATCODER to setOf("atcoder.jp", "www.atcoder.jp"),
    )

    fun isAllowedContestUrl(rawUrl: String, platform: Platform): Boolean {
        val uri = parseStrictHttpsUri(rawUrl) ?: return false
        val host = uri.host?.lowercase() ?: return false
        val allowed = platformAllowedHosts[platform] ?: return false
        return host in allowed
    }

    fun isAllowedFeedUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.contains("YOUR_GITHUB_USERNAME", ignoreCase = true)) return false
        val uri = parseStrictHttpsUri(trimmed) ?: return false
        val host = uri.host?.lowercase() ?: return false
        // Reject IP literals or localhost
        if (host == "localhost" || host.all { it.isDigit() || it == '.' || it == ':' }) return false
        return host.endsWith(".github.io") || host.contains('.')
    }

    private fun parseStrictHttpsUri(rawUrl: String): URI? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 512) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!"https".equals(uri.scheme, ignoreCase = true)) return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        if (uri.port != -1 && uri.port != 443) return null
        val host = uri.host ?: return null
        if (host.isBlank()) return null
        return uri
    }
}

object TextSanitizer {

    private const val MAX_TITLE_LENGTH = 160

    private val unsafeCharsRegex = Regex("[\\p{Cc}\\p{Cf}]")
    private val whitespaceRegex = Regex("\\s+")

    fun sanitizeTitle(raw: String): String {
        val cleaned = unsafeCharsRegex.replace(raw, " ")
        val collapsed = whitespaceRegex.replace(cleaned, " ").trim()
        return if (collapsed.length > MAX_TITLE_LENGTH) {
            collapsed.take(MAX_TITLE_LENGTH - 1).trimEnd() + "…"
        } else {
            collapsed
        }
    }

    fun isValidDuration(durationSeconds: Long): Boolean =
        durationSeconds in 60L..(30L * 24L * 3600L)
}
