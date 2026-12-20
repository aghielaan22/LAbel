package com.aghielaan22.label

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

internal data class ArtistWatchSection(val title: String, val videos: List<WatchVideo>)

internal data class PodcastBookmark(val video: WatchVideo, val seconds: Int)

internal fun trackTitleForMatch(title: String): String = title
    .replace(Regex("""\s*(?:\(|\[)(?:official (?:music )?video|official audio|lyrics? video|visuali[sz]er|hd)(?:\)|\])\s*$""",
        RegexOption.IGNORE_CASE), "")
    .trim()

private val officialAudio = Regex("""\s*[\[(]official audio[\])]\s*$""", RegexOption.IGNORE_CASE)

internal fun musicInboxSong(video: WatchVideo): Song? {
    val topic = video.creator.endsWith(" - Topic", ignoreCase = true)
    if (!topic && !officialAudio.containsMatchIn(video.title)) return null
    val clean = video.title.replace(officialAudio, "").trim()
    val title = if (topic) clean else clean.substringAfter(" - ", clean).trim()
    val artist = if (topic) video.creator.dropLast(" - Topic".length).trim()
        else if (" - " in clean) clean.substringBefore(" - ").trim() else video.creator.trim()
    if (artist.isBlank() || title.isBlank() || video.deviceUri != null) return null
    return Song(video.url, title, artist, thumbnailUrl = video.thumbnail)
}

internal fun sameWatchRecording(expected: Song, candidate: Song): Boolean =
    artistKey(expected.artist) == artistKey(candidate.artist) &&
        trackTitleForMatch(expected.title).equals(trackTitleForMatch(candidate.title), ignoreCase = true)

@Composable
internal fun WatchTrackTools(
    route: WatchRoute.Player, details: WatchVideoDetails?, state: WatchState, onMusic: (Song) -> Unit
) {
    when (details?.kind) {
        WatchKind.Podcast -> {
            val marks = state.store.bookmarks.filter { it.video.id == route.video.id }
            TextButton(onClick = {
                state.store.addBookmark(route.video.copy(kind = WatchKind.Podcast), state.positionSeconds)
            }, enabled = state.positionSeconds > 0 && marks.none { it.seconds == state.positionSeconds }) {
                Text("Save podcast timestamp")
            }
            marks.take(6).forEach { bookmark ->
                TextButton(onClick = {
                    state.play(bookmark.video, route.queue, start = bookmark.seconds,
                        sourcePlaylistId = route.sourcePlaylistId)
                }) { Text("Jump to ${bookmarkTime(bookmark.seconds)}") }
            }
        }
        WatchKind.Music -> {
            val recording = details.musicTrack?.song ?: return
            var matching by remember(recording) { mutableStateOf<Song?>(null) }
            var requested by remember(recording) { mutableStateOf(false) }
            var loading by remember(recording) { mutableStateOf(false) }
            LaunchedEffect(recording, requested) {
                if (!requested) return@LaunchedEffect
                loading = true
                try {
                    matching = withTimeoutOrNull(12_000L) {
                        watchRequest {
                            runInterruptible(Dispatchers.IO) {
                                MusicRepository.searchSongs("${recording.artist} ${trackTitleForMatch(recording.title)}")
                            }.firstOrNull { sameWatchRecording(recording, it) }
                        }.getOrNull()
                    }
                } finally {
                    loading = false
                }
            }
            val match = matching
            TextButton(onClick = { if (match != null) onMusic(match) else requested = true },
                enabled = !loading && (match != null || !requested)) {
                Text(when {
                    loading -> "Finding recording…"
                    match != null -> "Play in Music"
                    requested -> "No confirmed Music match"
                    else -> "Find recording in Music"
                })
            }
        }
        else -> Unit
    }
}

@Composable
internal fun WatchReleaseDialog(
    videos: List<WatchVideo>, state: WatchState, onMusic: (Song) -> Unit, onClose: () -> Unit
) {
    AlertDialog(onDismissRequest = onClose, title = { Text("Artist release inbox") }, text = {
        if (videos.isEmpty()) {
            Text("New songs, music videos and podcasts appear after Following checks your channels.")
        } else {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(videos, key = WatchVideo::id) { video ->
                    val song = musicInboxSong(video)
                    TextButton(onClick = {
                        onClose()
                        if (song != null) onMusic(song) else state.play(video)
                    }) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(video.title)
                            Text(if (song == null) video.creator else "${video.creator} · Music", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

@Composable
internal fun WatchBookmarksDialog(state: WatchState, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose, title = { Text("Podcast bookmarks") }, text = {
        val bookmarks = state.store.bookmarks
        if (bookmarks.isEmpty()) Text("Save a timestamp from a podcast’s playback page.")
        else LazyColumn(Modifier.heightIn(max = 360.dp)) {
            items(bookmarks, key = { "${it.video.id}:${it.seconds}" }) { bookmark ->
                TextButton(onClick = { onClose(); state.play(bookmark.video, start = bookmark.seconds) }) {
                    Text("${bookmark.video.title} · ${bookmarkTime(bookmark.seconds)}")
                }
                TextButton(onClick = { state.store.removeBookmark(bookmark) }) { Text("Remove bookmark") }
            }
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Done") } })
}

private fun bookmarkTime(seconds: Int) = "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)

internal fun notifyWatchRelease(context: Context, channel: String, video: WatchVideo, count: Int) {
    if (Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (!manager.areNotificationsEnabled()) return
    val id = "watch_releases"
    manager.createNotificationChannel(NotificationChannel(id, "Artist releases", NotificationManager.IMPORTANCE_DEFAULT))
    val intent = android.content.Intent(context, MainActivity::class.java)
    if (musicInboxSong(video) == null) {
        intent.setAction(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, video.url)
    } else {
        intent.action = android.content.Intent.ACTION_MAIN
    }
    val pending = android.app.PendingIntent.getActivity(context, video.id.hashCode(), intent,
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
    val message = if (count == 1) video.title else "$count new uploads in the release inbox"
    manager.notify("watch-releases", channel.hashCode(), NotificationCompat.Builder(context, id)
        .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(channel).setContentText(message)
        .setContentIntent(pending).setAutoCancel(true).build())
}
