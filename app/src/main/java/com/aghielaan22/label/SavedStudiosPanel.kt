package com.aghielaan22.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
internal fun SavedStudiosPanel(client: PrivateSpaceClient, account: String, activeCode: String? = null) {
    var opened by remember { mutableStateOf(false) }
    var saving by remember(activeCode) { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        if (activeCode != null) {
            OutlinedButton(onClick = { saving = true }) { Text("Save session") }
        }
        TextButton(onClick = { opened = true }) { Text("Saved sessions") }
    }
    if (saving && activeCode != null) {
        SaveStudioDialog(client, account, activeCode) { saved ->
            saving = false
            if (saved) opened = true
        }
    }
    if (opened) StudiosDialog(client, account) { opened = false }
}

@Composable
private fun SaveStudioDialog(client: PrivateSpaceClient, account: String, code: String, close: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("Studio · ${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date())}") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) close(false) },
        title = { Text("Save Studio session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Both partners can replay the tracks from this session in listening order.")
                OutlinedTextField(
                    value = title, onValueChange = { title = it.take(60) }, label = { Text("Session name") },
                    enabled = !busy, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
                OutlinedTextField(
                    value = note, onValueChange = { note = it.take(240) }, label = { Text("Note (optional)") },
                    enabled = !busy, maxLines = 3, modifier = Modifier.fillMaxWidth()
                )
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && title.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    try {
                        client.saveStudio(account, code, title.trim(), note.trim())
                        close(true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.message ?: "Couldn't save this session."
                    } finally {
                        busy = false
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { close(false) }) { Text("Cancel") } }
    )
}

@Composable
private fun StudiosDialog(client: PrivateSpaceClient, account: String, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<SavedStudio>>(emptyList()) }
    var selected by remember { mutableStateOf<SavedStudio?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }
    var selectedTracks by remember(selected?.id) { mutableStateOf(selected?.tracks?.map(Song::id)?.toSet().orEmpty()) }
    var playlistSaved by remember(selected?.id) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun update(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "Couldn't load saved sessions."
        } finally {
            busy = false
        }
    }

    LaunchedEffect(client, account) { update { entries = client.studios(account) } }
    val item = selected
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text(item?.title ?: "Saved sessions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (item == null) {
                    if (!busy && error == null && entries.isEmpty()) Text("Save a session while listening together.")
                    LazyColumn(Modifier.heightIn(max = 350.dp)) {
                        items(entries, key = { it.id }) { entry ->
                            TextButton(onClick = { selected = entry }, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    val art = entry.tracks.firstOrNull()?.thumbnailUrl
                                    Artwork(art, art, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(44.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${entry.tracks.size} tracks · ${DateFormat.getDateInstance().format(Date(entry.createdAt))}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (item.note.isNotBlank()) Text(item.note)
                    LazyColumn(Modifier.heightIn(max = 275.dp)) {
                        items(item.tracks.distinctBy(Song::id), key = Song::id) { track ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Checkbox(track.id in selectedTracks, onCheckedChange = { checked ->
                                    selectedTracks = if (checked) selectedTracks + track.id else selectedTracks - track.id
                                    playlistSaved = false
                                })
                                Column {
                                    Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    TextButton(enabled = selectedTracks.isNotEmpty() && !playlistSaved, onClick = {
                        PlaylistRepository.createWithSongs(item.title, item.tracks.filter { it.id in selectedTracks })
                        playlistSaved = true
                    }) { Text(if (playlistSaved) "Saved to Music playlists" else "Save selected tracks as a playlist") }
                    if (StudioController.isGuest) Text("The host controls this Studio. Leave it to play the saved session on your phone.")
                    if (confirmRemove) {
                        Text("Remove this saved session for both partners?")
                        TextButton(enabled = !busy, onClick = {
                            scope.launch {
                                update {
                                    entries = client.removeStudio(account, item.id)
                                    selected = null
                                    confirmRemove = false
                                }
                            }
                        }) { Text("Remove for both") }
                    } else {
                        TextButton(enabled = !busy, onClick = { confirmRemove = true }) { Text("Remove session") }
                    }
                }
            }
        },
        confirmButton = {
            if (item == null) {
                TextButton(enabled = !busy, onClick = { scope.launch { update { entries = client.studios(account) } } }) {
                    Text("Refresh")
                }
            } else {
                TextButton(enabled = !busy && !StudioController.isGuest && item.tracks.isNotEmpty(), onClick = {
                    PlayerController.playQueue(item.tracks, 0)
                    if (PlayerController.errorMessage == null) close() else error = PlayerController.errorMessage
                }) { Text("Play session") }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                if (item == null) close() else { selected = null; confirmRemove = false }
            }) { Text(if (item == null) "Close" else "Back") }
        }
    )
}
