package com.aghielaan22.label

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

@Composable
internal fun DuetTakes(client: PrivateSpaceClient, account: String) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val firstVoice = rememberSpaceVoicePlayback()
    val secondVoice = rememberSpaceVoicePlayback()
    val actions = remember { PairActions() }
    var takes by remember { mutableStateOf<List<DuetTake>>(emptyList()) }
    var draft by remember { mutableStateOf<DuetDraft?>(null) }
    var capture by remember { mutableStateOf<Long?>(null) }
    var remove by remember { mutableStateOf<String?>(null) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(client, account) { actions.run { takes = client.duetTakes(account) } }

    fun stopPreview() {
        previewJob?.cancel()
        previewJob = null
        firstVoice.stop()
        secondVoice.stop()
    }

    fun preview(entries: List<DuetTake>) {
        stopPreview()
        previewJob = scope.launch {
            actions.run {
                val ordered = entries.sortedBy { it.cueMs }
                val offset = ordered.last().cueMs - ordered.first().cueMs
                if (offset > 90_000L) throw IOException("These cues are too far apart to preview together.")
                val files = coroutineScope {
                    ordered.map { take -> async { client.readDuet(account, take.id) } }.map { it.await() }
                }
                // Wait until both clips are decoded before scheduling them against their saved song cues.
                val starts = ordered.indices.map { CompletableDeferred<() -> Unit>() }
                val voices = listOf(firstVoice, secondVoice)
                ordered.forEachIndexed { index, take ->
                    voices[index].play(
                        context, take.id, files[index],
                        onReady = { starts[index].complete(it) },
                        onError = { starts[index].completeExceptionally(IOException("Couldn't play this take.")) }
                    )
                }
                val prepared = try {
                    withTimeoutOrNull(8_000L) { starts.map { it.await() } }
                        ?: throw IOException("Preparing the take timed out.")
                } catch (e: Exception) {
                    firstVoice.stop()
                    secondVoice.stop()
                    throw e
                }
                if (PlayerController.isPlaying && !StudioController.active) PlayerController.togglePlayPause()
                prepared.first()()
                if (ordered.size == 2) {
                    delay(offset)
                    prepared[1]()
                }
            }
        }
    }

    val song = PlayerController.currentSong
    val activeDraft = draft
    if (activeDraft != null) {
        Text("Record against ${activeDraft.song.title}. Headphones keep the backing track out of your vocal take.")
        if (activeDraft.reply != null && !PlayerController.controlsLocked) {
            TextButton(onClick = { playCue(activeDraft.reply) }) { Text("Play the original cue") }
        }
        SpaceVoiceControls(
            canSave = true,
            canStart = !StudioController.active && PlayerController.isPlaying &&
                song?.playbackKey == activeDraft.song.playbackKey,
            title = activeDraft.song.title,
            onRecord = { capture = PlayerController.position() }
        ) { name, bytes ->
            val cue = capture ?: throw IOException("Play the song before recording.")
            takes = client.uploadDuet(account, activeDraft.song, cue, activeDraft.reply?.id, name, bytes)
            draft = null
        }
        TextButton(onClick = { draft = null }) { Text("Close recorder") }
        return
    }

    Text("Record a take against a song and invite your partner to reply at the same part.")
    if (song != null && YouTubeArtworkKey.fromUrl(song.id) != null) {
        TextButton(enabled = !actions.busy && !StudioController.active, onClick = {
            stopPreview()
            capture = null
            draft = DuetDraft(song, null)
        }) { Text("Record a new take") }
    }
    if (StudioController.active) Text("Leave Studio to record a take.")
    val previewActive = firstVoice.playing != null || secondVoice.playing != null
    if (previewActive) {
        TextButton(onClick = ::stopPreview) { Text("Stop preview") }
    }

    takes.forEach { take ->
        val reply = takes.firstOrNull { it.replyTo == take.id }
        val cue = take.cueMs / 1000
        Text(take.name, style = MaterialTheme.typography.titleSmall)
        Text("${take.song.title} · ${cue / 60}:${(cue % 60).toString().padStart(2, '0')}" +
            if (take.replyTo != null) " · Reply" else "")
        TextButton(enabled = !actions.busy, onClick = { preview(listOf(take)) }) { Text("Hear take") }
        if (reply != null) {
            TextButton(enabled = !actions.busy, onClick = { preview(listOf(take, reply)) }) {
                Text("Hear both takes aligned")
            }
        }
        if (!take.mine && take.replyTo == null && reply == null) {
            TextButton(enabled = !actions.busy && !StudioController.active, onClick = {
                stopPreview()
                playCue(take)
                capture = null
                draft = DuetDraft(take.song, take)
            }) { Text("Record a reply") }
        }
        if (take.mine && remove == take.id) {
            TextButton(enabled = !actions.busy, onClick = {
                stopPreview()
                scope.launch { actions.run { takes = client.deleteDuet(account, take.id); remove = null } }
            }) { Text("Confirm removal") }
            TextButton(onClick = { remove = null }) { Text("Keep take") }
        } else if (take.mine) {
            TextButton(enabled = !actions.busy, onClick = { remove = take.id }) { Text("Remove take") }
        }
    }
    TextButton(enabled = !actions.busy, onClick = {
        scope.launch { actions.run { takes = client.duetTakes(account) } }
    }) { Text("Refresh takes") }
    actions.Status()
}

private data class DuetDraft(val song: Song, val reply: DuetTake?)

private fun playCue(take: DuetTake) {
    if (StudioController.active) return
    if (PlayerController.currentSong?.playbackKey == take.song.playbackKey && PlayerController.isPlaying) {
        PlayerController.seekTo(take.cueMs)
    } else {
        PlayerController.playQueue(listOf(take.song), 0, take.cueMs)
    }
}
