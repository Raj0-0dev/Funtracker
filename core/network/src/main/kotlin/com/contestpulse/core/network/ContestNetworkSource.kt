package com.contestpulse.core.network

import com.contestpulse.core.model.Contest
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.Buffer
import java.io.IOException
import java.util.concurrent.TimeUnit

data class FetchResult(
    val contests: List<Contest>,
    val sourceLabel: String,
    val usedDirectFallback: Boolean,
)

interface ContestNetworkSource {
    suspend fun fetchUpcomingContests(
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
    ): FetchResult
}

object SecureHttpClientFactory {
    private const val MAX_RESPONSE_BYTES = 4L * 1024L * 1024L // 4 MB hard ceiling

    fun create(): OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.RESTRICTED_TLS))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    fun readBoundedBody(response: Response, maxBytes: Long = MAX_RESPONSE_BYTES): String {
        val body = response.body ?: throw IOException("Empty HTTP response body")
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            throw IOException("HTTP response exceeds maximum allowed size ($contentLength bytes)")
        }
        val source = body.source()
        val buffer = Buffer()
        var totalRead = 0L
        while (true) {
            val read = source.read(buffer, 8192L)
            if (read == -1L) break
            totalRead += read
            if (totalRead > maxBytes) {
                throw IOException("HTTP response stream exceeded maximum allowed size ($maxBytes bytes)")
            }
        }
        return buffer.readUtf8()
    }
}
