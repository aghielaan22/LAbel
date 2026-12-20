package com.aghielaan22.label

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

internal class WatchStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("watch_library", Context.MODE_PRIVATE)

    var saved by mutableStateOf(prefs.read("saved", ::readWatchVideo))
        private set
    var liked by mutableStateOf(prefs.read("liked", ::readWatchVideo))
        private set
    var asmrFollows by mutableStateOf(prefs.read("asmrFollows", ::readWatchChannel))
        private set
    var follows by mutableStateOf(prefs.read("follows", ::readWatchChannel))
        private set
    var history by mutableStateOf(prefs.read("history", ::readWatchProgress))
        private set
    var playlists by mutableStateOf(prefs.read("playlists", ::readWatchPlaylist))
        private set
    var hidden by mutableStateOf(prefs.read("hidden", ::readWatchHidden))
        private set

    var hiddenCreators by mutableStateOf(prefs.read("hidden_creators", ::readHiddenCreator))
        private set

    var bookmarks by mutableStateOf(prefs.read("podcastBookmarks", ::readPodcastBookmark))
        private set
    var releaseInbox by mutableStateOf(prefs.read("releaseInbox", ::readWatchVideo))
        private set
    var notifyChannels by mutableStateOf(prefs.getStringSet("notifyChannels", emptySet()).orEmpty().toSet())
        private set

    fun addBookmark(video: WatchVideo, seconds: Int) {
        if (seconds <= 0) return
        val bookmark = PodcastBookmark(video, seconds)
        bookmarks = (listOf(bookmark) + bookmarks.filterNot {
            it.video.id == video.id && it.seconds == seconds
        }).take(150)
        prefs.write("podcastBookmarks", bookmarks, ::podcastBookmarkJson)
    }

    fun removeBookmark(bookmark: PodcastBookmark) {
        bookmarks = bookmarks - bookmark
        prefs.write("podcastBookmarks", bookmarks, ::podcastBookmarkJson)
    }

    fun toggleReleaseAlerts(url: String) {
        notifyChannels = if (url in notifyChannels) notifyChannels - url else notifyChannels + url
        prefs.edit().putStringSet("notifyChannels", notifyChannels).apply()
    }

    suspend fun recordChannelScan(channel: WatchChannel, videos: List<WatchVideo>) {
        val latest = videos.maxOfOrNull(WatchVideo::publishedAt) ?: return
        if (latest <= 0) return
        val key = "releaseCutoff:${channel.url}"
        val previous = prefs.getLong(key, 0)
        if (latest <= previous) return
        if (previous == 0L) {
            prefs.edit().putLong(key, latest).apply()
            return
        }
        val candidates = videos.filter { it.publishedAt > previous }
        val (songs, possibleWatch) = candidates.partition { musicInboxSong(it) != null }
        val new = sortWatchUploads(songs + eligibleWatchVideos(possibleWatch, WatchTopic.ForYou.kinds, probeLimit = 3))
            .filterNot { video -> releaseInbox.any { it.id == video.id } }
        if (channel.url !in follows.map(WatchChannel::url)) return
        releaseInbox = sortWatchUploads(new + releaseInbox).take(100)
        prefs.write("releaseInbox", releaseInbox, ::videoJson)
        prefs.edit().putLong(key, latest).apply()
        if (new.isNotEmpty() && channel.url in notifyChannels) notifyWatchRelease(context, channel.name, new.first(), new.size)
    }

    var recentSearches by mutableStateOf(prefs.read("searches") { it.getString("term") })
        private set

    init {
        moveLegacyAsmrFollows()
    }

    private fun moveLegacyAsmrFollows() {
        val asmr = follows.filter { watchKind("", it.name) == WatchKind.Asmr }
        if (asmr.isEmpty()) return
        asmrFollows = (asmrFollows + asmr).distinctBy(WatchChannel::url)
        follows = follows - asmr.toSet()
        prefs.edit()
            .putString("asmrFollows", JSONArray(asmrFollows.map(::channelJson)).toString())
            .putString("follows", JSONArray(follows.map(::channelJson)).toString())
            .apply()
    }

    fun recordSearch(term: String) {
        val cleaned = term.trim().take(200)
        if (cleaned.isBlank() || watchLink(cleaned) != null) return
        recentSearches = (listOf(cleaned) + recentSearches.filterNot { it.equals(cleaned, ignoreCase = true) }).take(12)
        prefs.write("searches", recentSearches) { JSONObject().put("term", it) }
    }

    fun clearSearches() {
        recentSearches = emptyList()
        prefs.edit().remove("searches").apply()
    }

    fun lastTab(): WatchTab = WatchTab.entries.firstOrNull { it.name == prefs.getString("tab", "") }
        ?: WatchTab.Discover

    fun saveTab(tab: WatchTab) { prefs.edit().putString("tab", tab.name).apply() }

    fun toggleLiked(video: WatchVideo) {
        liked = toggle(liked, video)
        prefs.write("liked", liked, ::videoJson)
    }

    private fun toggle(list: List<WatchVideo>, video: WatchVideo): List<WatchVideo> =
        if (list.any { it.id == video.id }) list.filterNot { it.id == video.id } else listOf(video) + list

    fun toggleAsmrFollow(channel: WatchChannel) {
        asmrFollows = if (asmrFollows.any { it.url == channel.url }) asmrFollows.filterNot { it.url == channel.url }
        else listOf(channel) + asmrFollows
        prefs.write("asmrFollows", asmrFollows, ::channelJson)
    }

    fun toggleFollow(channel: WatchChannel) {
        follows = if (follows.any { it.url == channel.url }) follows.filterNot { it.url == channel.url }
        else listOf(channel) + follows
        prefs.write("follows", follows, ::channelJson)
        if (follows.none { it.url == channel.url }) {
            if (channel.url in notifyChannels) toggleReleaseAlerts(channel.url)
            prefs.edit().remove("releaseCutoff:${channel.url}").apply()
        }
    }

    fun setProgress(video: WatchVideo, seconds: Int, finished: Boolean) {
        val entry = WatchProgress(video, seconds.coerceAtLeast(0), finished)
        if (history.firstOrNull() == entry) return
        history = (listOf(entry) + history.filterNot { it.video.id == video.id }).take(160)
        prefs.write("history", history, ::progressJson)
    }

    fun removeProgress(id: String) {
        history = history.filterNot { it.video.id == id }
        prefs.write("history", history, ::progressJson)
    }

    fun hide(video: WatchVideo) {
        hidden = (listOf(video.id) + hidden.filterNot { it == video.id }).take(500)
        prefs.write("hidden", hidden, ::hiddenJson)
    }

    fun hideCreator(video: WatchVideo) {
        val creator = video.creatorKey().take(300)
        if (creator.isBlank()) return
        hiddenCreators = (listOf(creator) + hiddenCreators.filterNot { it == creator }).take(500)
        prefs.write("hidden_creators", hiddenCreators, ::hiddenJson)
    }

    fun resetHidden() {
        hidden = emptyList()
        hiddenCreators = emptyList()
        prefs.edit().remove("hidden").remove("hidden_creators").apply()
    }

    fun savePlaylist(playlist: WatchPlaylist) {
        playlists = listOf(playlist) + playlists.filterNot { it.id == playlist.id }
        savePlaylists()
    }

    fun removeFromPlaylist(playlist: WatchPlaylist, video: WatchVideo) {
        val current = playlists.firstOrNull { it.id == playlist.id } ?: return
        savePlaylist(current.copy(videos = current.videos.filterNot { it.id == video.id }))
    }

    fun removePlaylist(id: String) {
        playlists = playlists.filterNot { it.id == id }
        savePlaylists()
    }

    private fun savePlaylists() = prefs.write("playlists", playlists, ::playlistJson)

    fun exportBackup(): String = JSONObject().put("format", "label-watch-1")
        .put("saved", JSONArray(saved.filter { it.deviceUri == null }.map(::videoJson)))
        .put("liked", JSONArray(liked.filter { it.deviceUri == null }.map(::videoJson)))
        .put("follows", JSONArray(follows.map(::channelJson)))
        .put("podcastBookmarks", JSONArray(bookmarks.map(::podcastBookmarkJson)))
        .put("asmrFollows", JSONArray(asmrFollows.map(::channelJson)))
        .put("history", JSONArray(history.filter { it.video.deviceUri == null }.map(::progressJson)))
        .put("hidden", JSONArray(hidden.map(::hiddenJson)))
        .put("hidden_creators", JSONArray(hiddenCreators.map(::hiddenJson)))
        .put("playlists", JSONArray(playlists.map { playlistJson(it.copy(videos = it.videos.filter { video -> video.deviceUri == null })) }))
        .toString()

    fun importBackup(text: String) {
        val data = JSONObject(text)
        require(data.optString("format") == "label-watch-1")
        fun <T> rows(key: String, decoder: (JSONObject) -> T?) =
            data.optJSONArray(key)?.objects(decoder).orEmpty()
        fun publicVideo(video: WatchVideo) = video.deviceUri == null
        saved = (saved + rows("saved", ::readWatchVideo).filter(::publicVideo)).distinctBy { it.id }
        liked = (liked + rows("liked", ::readWatchVideo).filter(::publicVideo)).distinctBy { it.id }
        bookmarks = (bookmarks + rows("podcastBookmarks", ::readPodcastBookmark))
            .distinctBy { it.video.id to it.seconds }.take(150)
        prefs.write("podcastBookmarks", bookmarks, ::podcastBookmarkJson)
        asmrFollows = (asmrFollows + rows("asmrFollows", ::readWatchChannel)).distinctBy { it.url }
        prefs.write("asmrFollows", asmrFollows, ::channelJson)
        follows = (follows + rows("follows", ::readWatchChannel)).distinctBy { it.url }
        history = (history + rows("history", ::readWatchProgress).filter { publicVideo(it.video) })
            .distinctBy { it.video.id }.take(160)
        playlists = (playlists + rows("playlists", ::readWatchPlaylist)
            .map { it.copy(videos = it.videos.filter(::publicVideo)) }).groupBy { it.id }.values.map { group ->
            group.first().copy(videos = group.flatMap { it.videos }.distinctBy { it.id }.take(WATCH_PLAYLIST_LIMIT))
        }
        hidden = (hidden + rows("hidden", ::readWatchHidden)).distinct().take(500)
        hiddenCreators = (hiddenCreators + rows("hidden_creators", ::readHiddenCreator)).distinct().take(500)
        prefs.write("saved", saved, ::videoJson)
        prefs.write("liked", liked, ::videoJson)
        prefs.write("follows", follows, ::channelJson)
        moveLegacyAsmrFollows()
        prefs.write("history", history, ::progressJson)
        savePlaylists()
        prefs.write("hidden", hidden, ::hiddenJson)
        prefs.write("hidden_creators", hiddenCreators, ::hiddenJson)
    }
}

private fun readHiddenCreator(json: JSONObject) = json.getString("id").takeIf { it.isNotBlank() && it.length <= 300 }

private fun readWatchChannel(json: JSONObject): WatchChannel? {
    val url = (watchLink(json.getString("url")) as? WatchLink.Channel)?.url ?: return null
    return WatchChannel(url, json.getString("name"), json.optional("image"))
}

private fun readWatchProgress(json: JSONObject): WatchProgress? =
    readWatchVideo(json.getJSONObject("video"))?.let {
        WatchProgress(it, json.optInt("seconds").coerceAtLeast(0), json.optBoolean("finished"))
    }

private fun readWatchPlaylist(json: JSONObject): WatchPlaylist? {
    val id = json.getString("id")
    if (watchLink("https://www.youtube.com/playlist?list=$id") !is WatchLink.Playlist) return null
    return WatchPlaylist(id, json.getString("title"), json.optString("creator"),
        json.getJSONArray("videos").objects(::readWatchVideo).take(WATCH_PLAYLIST_LIMIT), json.optBoolean("incomplete"))
}

private fun readWatchHidden(json: JSONObject) = json.getString("id").takeIf(::isWatchVideoId)

private fun readWatchVideo(json: JSONObject): WatchVideo? {
    val id = json.getString("id")
    if (!isWatchVideoId(id)) return null
    val uri = json.optional("device")
    if (uri != null && Uri.parse(uri).scheme != "content") return null
    return WatchVideo(id, json.getString("title"), json.optString("creator"), json.optional("channel"),
        json.optional("image"), json.optLong("duration"), json.optLong("published"), json.optBoolean("live"), uri,
        WatchKind.entries.firstOrNull { it.name == json.optional("kind") })
}

private fun videoJson(video: WatchVideo) = JSONObject().put("id", video.id).put("title", video.title)
    .put("creator", video.creator).put("channel", video.channelUrl).put("image", video.image)
    .put("duration", video.duration).put("published", video.publishedAt).put("live", video.live)
    .put("device", video.deviceUri).put("kind", video.kind?.name)

private fun channelJson(channel: WatchChannel) = JSONObject()
    .put("url", channel.url).put("name", channel.name).put("image", channel.image)

private fun progressJson(progress: WatchProgress) = JSONObject()
    .put("video", videoJson(progress.video)).put("seconds", progress.seconds).put("finished", progress.finished)

private fun playlistJson(playlist: WatchPlaylist) = JSONObject()
    .put("id", playlist.id).put("title", playlist.title).put("creator", playlist.creator)
    .put("incomplete", playlist.incomplete).put("videos", JSONArray(playlist.videos.map(::videoJson)))

private fun hiddenJson(id: String) = JSONObject().put("id", id)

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


private fun readPodcastBookmark(json: JSONObject): PodcastBookmark? {
    val video = readWatchVideo(json.getJSONObject("video")) ?: return null
    val seconds = json.optInt("seconds")
    return if (video.deviceUri == null && video.contentKind() == WatchKind.Podcast && seconds > 0) {
        PodcastBookmark(video, seconds)
    } else null
}

private fun podcastBookmarkJson(bookmark: PodcastBookmark) = JSONObject()
    .put("video", videoJson(bookmark.video)).put("seconds", bookmark.seconds)
