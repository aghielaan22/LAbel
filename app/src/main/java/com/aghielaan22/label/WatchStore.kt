package com.aghielaan22.label

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

internal class WatchStore(context: Context) {
    private val prefs = context.getSharedPreferences("watch_library", Context.MODE_PRIVATE)

    var saved by mutableStateOf(prefs.read("saved", ::readWatchVideo))
        private set
    var follows by mutableStateOf(prefs.read("follows") {
        val url = (watchLink(it.getString("url")) as? WatchLink.Channel)?.url ?: return@read null
        WatchChannel(url, it.getString("name"), it.optional("image"))
    })
        private set
    var history by mutableStateOf(prefs.read("history") {
        val video = readWatchVideo(it.getJSONObject("video")) ?: return@read null
        WatchProgress(video, it.optInt("seconds").coerceAtLeast(0), it.optBoolean("finished"))
    })
        private set
    var playlists by mutableStateOf(prefs.read("playlists") {
        val id = it.getString("id")
        if (watchLink("https://www.youtube.com/playlist?list=$id") !is WatchLink.Playlist) return@read null
        WatchPlaylist(
            id, it.getString("title"), it.optString("creator"),
            it.getJSONArray("videos").objects(::readWatchVideo), it.optBoolean("incomplete")
        )
    })
        private set
    var hidden by mutableStateOf(prefs.read("hidden") { it.getString("id").takeIf(::isWatchVideoId) })
        private set

    fun toggleSaved(video: WatchVideo) {
        saved = if (saved.any { it.id == video.id }) saved.filterNot { it.id == video.id }
        else listOf(video) + saved
        prefs.write("saved", saved, ::videoJson)
    }

    fun toggleFollow(channel: WatchChannel) {
        follows = if (follows.any { it.url == channel.url }) follows.filterNot { it.url == channel.url }
        else listOf(channel) + follows
        prefs.write("follows", follows) {
            JSONObject().put("url", it.url).put("name", it.name).put("image", it.image)
        }
    }

    fun setProgress(video: WatchVideo, seconds: Int, finished: Boolean) {
        val entry = WatchProgress(video, seconds.coerceAtLeast(0), finished)
        if (history.firstOrNull() == entry) return
        history = (listOf(entry) + history.filterNot { it.video.id == video.id }).take(160)
        saveHistory()
    }

    fun removeProgress(id: String) {
        history = history.filterNot { it.video.id == id }
        saveHistory()
    }

    private fun saveHistory() {
        prefs.write("history", history) {
            JSONObject().put("video", videoJson(it.video)).put("seconds", it.seconds).put("finished", it.finished)
        }
    }

    fun hide(video: WatchVideo) {
        hidden = (listOf(video.id) + hidden.filterNot { it == video.id }).take(500)
        prefs.write("hidden", hidden) { JSONObject().put("id", it) }
    }

    fun savePlaylist(playlist: WatchPlaylist) {
        playlists = listOf(playlist) + playlists.filterNot { it.id == playlist.id }
        savePlaylists()
    }

    fun removePlaylist(id: String) {
        playlists = playlists.filterNot { it.id == id }
        savePlaylists()
    }

    private fun savePlaylists() {
        prefs.write("playlists", playlists) {
            JSONObject().put("id", it.id).put("title", it.title).put("creator", it.creator)
                .put("incomplete", it.incomplete)
                .put("videos", JSONArray(it.videos.map(::videoJson)))
        }
    }
}

private fun readWatchVideo(json: JSONObject): WatchVideo? {
    val id = json.getString("id")
    if (!isWatchVideoId(id)) return null
    return WatchVideo(
        id, json.getString("title"), json.optString("creator"), json.optional("channel"),
        json.optional("image"), json.optLong("duration"), json.optLong("published"), json.optBoolean("live")
    )
}

private fun videoJson(video: WatchVideo) = JSONObject()
    .put("id", video.id).put("title", video.title).put("creator", video.creator)
    .put("channel", video.channelUrl).put("image", video.image).put("duration", video.duration)
    .put("published", video.publishedAt).put("live", video.live)

private fun JSONObject.optional(key: String): String? = optString(key).takeIf(String::isNotBlank)

private fun <T> SharedPreferences.read(key: String, decode: (JSONObject) -> T?): List<T> =
    runCatching { JSONArray(getString(key, "[]")).objects(decode) }.getOrDefault(emptyList())

private fun <T> JSONArray.objects(decode: (JSONObject) -> T?): List<T> =
    (0 until length()).mapNotNull { index ->
        optJSONObject(index)?.let { runCatching { decode(it) }.getOrNull() }
    }

private fun <T> SharedPreferences.write(key: String, values: List<T>, encode: (T) -> JSONObject) {
    edit().putString(key, JSONArray(values.map(encode)).toString()).apply()
}
