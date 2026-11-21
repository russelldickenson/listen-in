package com.listenin.podcast.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class PodcastFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val parser = RssFeedParser()

    suspend fun fetchFeed(url: String): Result<ParsedPodcast> = withContext(Dispatchers.IO) {
        val trimmedUrl = url.trim()
        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext Result.failure(IllegalArgumentException("URL must start with http:// or https://"))
        }

        try {
            val request = Request.Builder()
                .url(trimmedUrl)
                .header("User-Agent", "ListenIn-PodcastApp/1.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Server returned error code ${response.code}"))
                }

                val body = response.body ?: return@withContext Result.failure(IOException("Empty response body"))
                val parsed = parser.parse(body.byteStream())
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
