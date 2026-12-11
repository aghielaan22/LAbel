package com.aghielaan22.label

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private data class SavedMoment(val timeMs: Long, val note: String)

@Composable
internal fun SongMoments(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("song_moments", Context.MODE_PRIVATE) }
    val key = song.playbackKey
    var moments by remember(key) {
        mutableStateOf(
            runCatching {
                val saved = JSONArray(prefs.getString(key, "[]") ?: "[]")
                List(saved.length()) { index ->
                    val moment = saved.getJSONObject(index)
                    SavedMoment(moment.getLong("ms"), moment.getString("note"))
                }
            }.getOrDefault(emptyList())
        )
    }
    val capture = remember(key) {
        PlayerController.position().takeIf { PlayerController.currentSong?.playbackKey == key }
    }
    var note by remember(key) { mutableStateOf("") }
    val locked = PlayerController.controlsLocked

    fun save(updated: List<SavedMoment>) {
        moments = updated.sortedBy { it.timeMs }
        val array = JSONArray()
        moments.forEach { array.put(JSONObject().put("ms", it.timeMs).put("note", it.note)) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Song Moments") },
        text = {
            Column {
                Text(song.title)
                if (capture != null) {
                    OutlinedTextField(
                        value = note, onValueChange = { note = it.take(160) },
                        label = { Text("Note or lyric") }, modifier = Modifier.fillMaxWidth()
                    )
                }
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(moments, key = { it.timeMs }) { moment ->
                        TextButton(enabled = !locked, onClick = {
                            if (PlayerController.currentSong?.playbackKey == key) {
                                PlayerController.seekTo(moment.timeMs)
                            } else {
                                PlayerController.playQueue(listOf(song), 0, moment.timeMs)
                            }
                            onDismiss()
                        }) {
                            Text("${momentTime(moment.timeMs)}  ${moment.note}")
                        }
                        TextButton(onClick = { save(moments - moment) }) { Text("Remove moment") }
                    }
                }
                if (moments.isEmpty()) Text("Save a timestamp to jump back to it later.")
            }
        },
        confirmButton = {
            if (capture != null) TextButton(onClick = {
                save((moments.filterNot { it.timeMs == capture } + SavedMoment(capture, note.trim())).takeLast(50))
                note = ""
            }) { Text("Save ${momentTime(capture)}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

private fun momentTime(timeMs: Long): String {
    val seconds = timeMs / 1_000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
