package com.aghielaan22.label

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val MixtapeNoteLimit = 160

@Composable
internal fun SpaceMixtapePanel(client: PrivateSpaceClient, account: String) {
    var opened by remember(client, account) { mutableStateOf(false) }
    SettingsGroup("Our Mixtape") {
        OutlinedButton(
            onClick = { opened = true },
            modifier = Modifier.padding(horizontal = 16.dp)
        ) { Text("Open mixtape") }
    }
    if (opened) SpaceMixtapeDialog(client, account, onClose = { opened = false })
}

@Composable
private fun SpaceMixtapeDialog(client: PrivateSpaceClient, account: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var tracks by remember { mutableStateOf<List<SpaceMixtapeTrack>?>(null) }
    var busy by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var songToSave by remember { mutableStateOf<Song?>(null) }
    var note by remember { mutableStateOf("") }
    var trackToRemove by remember { mutableStateOf<SpaceMixtapeTrack?>(null) }

    suspend fun update(action: suspend () -> List<SpaceMixtapeTrack>): Boolean {
        error = null
        try {
            tracks = action()
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Couldn't open Our Mixtape."
            return false
        } finally {
            busy = false
        }
    }

    fun launchAction(action: suspend () -> List<SpaceMixtapeTrack>, onSuccess: () -> Unit = {}) {
        if (busy) return
        busy = true
        scope.launch { if (update(action)) onSuccess() }
    }

    LaunchedEffect(client, account) { update { client.mixtape(account) } }

    val draft = songToSave
    if (draft != null) {
        fun closeDraft() {
            if (busy) return
            songToSave = null
            note = ""
            error = null
        }
        AlertDialog(
            onDismissRequest = ::closeDraft,
            title = { Text("Save to Our Mixtape") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(draft.title)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { if (it.length <= MixtapeNoteLimit) note = it },
                        label = { Text("Note for your partner (optional)") },
                        supportingText = { Text("${note.length}/$MixtapeNoteLimit") },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    MixtapeError(error)
                }
            },
            dismissButton = { TextButton(onClick = ::closeDraft, enabled = !busy) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { launchAction({ client.saveMixtapeTrack(account, draft, note) }, ::closeDraft) }
                ) { Text("Save song") }
            }
        )
        return
    }

    val removal = trackToRemove
    if (removal != null) {
        fun closeRemoval() {
            if (busy) return
            trackToRemove = null
            error = null
        }
        AlertDialog(
            onDismissRequest = ::closeRemoval,
            title = { Text("Remove this song?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("“${removal.song.title}” and its note will be removed for both of you.")
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    MixtapeError(error)
                }
            },
            dismissButton = { TextButton(onClick = ::closeRemoval, enabled = !busy) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { launchAction({ client.removeMixtapeTrack(account, removal.id) }, ::closeRemoval) }
                ) { Text("Remove") }
            }
        )
        return
    }

    val saved = tracks.orEmpty()
    val currentSong = PlayerController.currentSong
    val currentVideo = currentSong?.let { YouTubeArtworkKey.fromUrl(it.id) }
    val alreadySaved = currentVideo != null && saved.any { it.videoId == currentVideo }
    val isGuest = PlayerController.controlsLocked
    val listHeight = (LocalConfiguration.current.screenHeightDp * 0.35f).dp

    fun play(from: Int) {
        PlayerController.playQueue(saved.map { it.song }, from)
        val playbackError = PlayerController.errorMessage
        if (playbackError == null) onClose() else error = playbackError
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Our Mixtape") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { songToSave = currentSong },
                    enabled = !busy && tracks != null && currentVideo != null && !alreadySaved
                ) { Text(if (alreadySaved) "Current song saved" else "Save current song") }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                MixtapeError(error)
                if (tracks != null && saved.isEmpty()) {
                    Text("Play a song, then save it here with a note for your partner.")
                }
                if (saved.isNotEmpty()) {
                    if (isGuest) Text("The Studio host controls playback.")
                    else OutlinedButton(enabled = !busy, onClick = { play(0) }) { Text("Play mixtape") }
                    LazyColumn(Modifier.heightIn(max = listHeight)) {
                        itemsIndexed(saved, key = { _, track -> track.id }) { index, track ->
                            ListItem(
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                modifier = Modifier.clickable(
                                    enabled = !busy && !isGuest,
                                    onClickLabel = "Play ${track.song.title}",
                                    onClick = { play(index) }
                                ),
                                headlineContent = {
                                    Text(track.song.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                },
                                supportingContent = {
                                    Column {
                                        if (track.song.artist.isNotBlank()) Text(track.song.artist)
                                        if (track.note.isNotBlank()) Text(track.note)
                                    }
                                },
                                leadingContent = {
                                    Artwork(
                                        url = track.song.thumbnailUrl,
                                        fallbackUrl = null,
                                        modifier = Modifier.size(44.dp)
                                    )
                                },
                                trailingContent = {
                                    IconButton(
                                        onClick = { trackToRemove = track },
                                        enabled = !busy
                                    ) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Remove ${track.song.title}")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { launchAction({ client.mixtape(account) }) }) {
                Text("Refresh")
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } }
    )
}

@Composable
private fun MixtapeError(error: String?) {
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
}
