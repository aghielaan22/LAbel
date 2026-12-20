package com.aghielaan22.label

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.concurrent.TimeUnit

internal data class WatchSkip(val id: String, val category: String, val startMs: Long, val endMs: Long)

internal object WatchSponsor {
    private val client = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()

    suspend fun segments(videoId: String, categories: Set<WatchSegment>): List<WatchSkip> =
        runInterruptible(Dispatchers.IO) {
            if (!isWatchVideoId(videoId) || categories.isEmpty()) return@runInterruptible emptyList()
            val url = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
                .addQueryParameter("videoID", videoId)
                .addQueryParameter("categories", JSONArray(categories.map { it.id }).toString()).build()
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val result = JSONArray(response.body.string())
                (0 until result.length()).mapNotNull { index ->
                    val entry = result.optJSONObject(index) ?: return@mapNotNull null
                    if (entry.optString("actionType", "skip") != "skip") return@mapNotNull null
                    val range = entry.optJSONArray("segment") ?: return@mapNotNull null
                    val start = range.optDouble(0)
                    val end = range.optDouble(1)
                    if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start) return@mapNotNull null
                    WatchSkip(entry.getString("UUID"), entry.getString("category"),
                        (start * 1000).toLong(), (end * 1000).toLong())
                }.sortedBy { it.startMs }
            }
        }
}
