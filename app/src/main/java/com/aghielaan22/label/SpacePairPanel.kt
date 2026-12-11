package com.aghielaan22.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class PairActivity(val label: String) {
    Dj("Take Turns DJ"),
    Blend("Blend for Two"),
    Duet("Duet Takes")
}

@Composable
internal fun SpacePairPanel(client: PrivateSpaceClient, account: String) {
    var selected by remember { mutableStateOf<PairActivity?>(null) }
    SettingsGroup("Music for two") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            PairActivity.entries.forEach { activity ->
                OutlinedButton(onClick = { selected = activity }) { Text(activity.label) }
            }
        }
    }
    selected?.let { activity ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(activity.label) },
            text = {
                Column(
                    Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (activity) {
                        PairActivity.Dj -> DjSet(client, account)
                        PairActivity.Blend -> WeeklyBlend(client, account)
                        PairActivity.Duet -> DuetTakes(client, account)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Done") } }
        )
    }
}

internal class PairActions {
    var busy by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun run(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Couldn't complete that action."
        } finally {
            busy = false
        }
    }

    @Composable
    fun Status() {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DjSet(client: PrivateSpaceClient, account: String) {
    val scope = rememberCoroutineScope()
    val actions = remember { PairActions() }
    var set by remember { mutableStateOf<PairDj?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>>(emptyList()) }
    LaunchedEffect(client, account) { actions.run { set = client.pairDj(account) } }
    val current = PlayerController.currentSong

    fun pick(song: Song) {
        scope.launch {
            actions.run {
                set = client.pairDj(account, pick = song)
                results = emptyList()
                query = ""
            }
        }
    }

    Text("Take turns adding songs, then play the set in pick order.")
    set?.let { value ->
        Text(if (value.yourTurn) "Your turn" else "Your partner's turn")
        if (value.yourTurn) {
            if (current != null && value.tracks.none { it.videoId == current.playbackKey }) {
                TextButton(enabled = !actions.busy, onClick = { pick(current) }) { Text("Pick ${current.title}") }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(100); results = emptyList() },
                enabled = !actions.busy,
                singleLine = true,
                label = { Text("Find a song to pick") }
            )
            TextButton(enabled = !actions.busy && query.isNotBlank(), onClick = {
                scope.launch {
                    actions.run {
                        val found = withContext(Dispatchers.IO) { MusicRepository.searchSongs(query.trim()) }
                        results = uniqueSuggestions(found, alreadyQueued = value.tracks.map { it.song }).take(5)
                        check(results.isNotEmpty()) { "No new songs found. Try another search." }
                    }
                }
            }) { Text("Search") }
            results.forEach { song ->
                TextButton(enabled = !actions.busy, onClick = { pick(song) }) {
                    Text("${song.title} · ${song.artist}")
                }
            }
        }
        if (value.tracks.isNotEmpty()) {
            TextButton(enabled = !actions.busy && !PlayerController.controlsLocked, onClick = {
                PlayerController.playQueue(value.tracks.map { it.song }, 0)
            }) { Text("Play DJ set") }
            value.tracks.forEachIndexed { index, entry ->
                Text("${index + 1}. ${entry.song.title} · ${entry.song.artist}")
            }
            if (confirmReset) {
                Text("Clear the set for both partners?")
                TextButton(enabled = !actions.busy, onClick = {
                    scope.launch {
                        actions.run {
                            set = client.pairDj(account, clearAfter = value.tracks.last().id)
                            confirmReset = false
                        }
                    }
                }) { Text("Clear picks") }
                TextButton(onClick = { confirmReset = false }) { Text("Keep set") }
            } else TextButton(enabled = !actions.busy, onClick = { confirmReset = true }) { Text("Start a new set") }
        }
    }
    TextButton(enabled = !actions.busy, onClick = {
        scope.launch { actions.run { set = client.pairDj(account) } }
    }) { Text("Refresh picks") }
    actions.Status()
}

private data class BlendPick(val song: Song, val reason: String)

private suspend fun buildBlend(blend: PairBlend): List<BlendPick> = coroutineScope {
    val sources = (blend.mine.zip(blend.partner).flatMap { listOf(it.first, it.second) } +
        blend.mine + blend.partner).distinctBy { it.lowercase() }
    val pools = sources.map { artist ->
        async(Dispatchers.IO) {
            try {
                val songs = MusicRepository.searchSongs(artist).filter {
                    primaryArtistName(it.artist).equals(artist, ignoreCase = true)
                }
                val sharedByMe = blend.mine.any { it.equals(artist, ignoreCase = true) }
                val sharedByPartner = blend.partner.any { it.equals(artist, ignoreCase = true) }
                val reason = when {
                    sharedByMe && sharedByPartner -> "You both shared $artist"
                    sharedByMe -> "You shared $artist"
                    else -> "Your partner shared $artist"
                }
                songs.take(5).map { BlendPick(it, reason) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }.awaitAll()
    (0 until 5).flatMap { index -> pools.mapNotNull { it.getOrNull(index) } }
        .filterNot { StatsRepository.isDisliked(it.song.id) }
        .distinctBy { it.song.playbackKey }
        .take(24)
}

@Composable
private fun WeeklyBlend(client: PrivateSpaceClient, account: String) {
    val scope = rememberCoroutineScope()
    val actions = remember { PairActions() }
    var mix by remember { mutableStateOf<PairBlend?>(null) }
    var picks by remember { mutableStateOf<List<BlendPick>>(emptyList()) }
    val artists = (StatsRepository.topArtists(3).map { it.name } +
        LibraryRepository.likedSongs.map { primaryArtistName(it.artist) })
        .filter { it.isNotBlank() && it.length <= 100 }.distinctBy { it.lowercase() }.take(3)
    LaunchedEffect(client, account) { actions.run { mix = client.pairBlend(account) } }

    Text("Share up to three suggested artists for this week's mix. Your listening history stays on this device.")
    if (artists.isNotEmpty()) Text("Artists to share: ${artists.joinToString()}")
    TextButton(enabled = !actions.busy && artists.isNotEmpty(), onClick = {
        scope.launch { actions.run { mix = client.pairBlend(account, artists); picks = emptyList() } }
    }) { Text("Share these artists") }

    mix?.let { value ->
        if (value.mine.isNotEmpty()) {
            TextButton(enabled = !actions.busy, onClick = {
                scope.launch { actions.run { mix = client.pairBlend(account, emptyList()); picks = emptyList() } }
            }) { Text("Stop sharing") }
            if (value.partner.isEmpty()) Text("Waiting for your partner to share artists.")
            else TextButton(enabled = !actions.busy, onClick = {
                scope.launch {
                    actions.run {
                        val fresh = client.pairBlend(account)
                        mix = fresh
                        picks = emptyList()
                        if (fresh.partner.isNotEmpty()) {
                            picks = buildBlend(fresh)
                            check(picks.isNotEmpty()) { "Couldn't find tracks for the shared artists. Try again." }
                        }
                    }
                }
            }) { Text("Build this week's blend") }
        }
    }
    if (picks.isNotEmpty()) {
        TextButton(enabled = !actions.busy && !PlayerController.controlsLocked, onClick = {
            PlayerController.playDiscoveryQueue(picks.map { it.song }, 0)
        }) { Text("Play blend") }
        picks.forEach { pick ->
            Text(pick.song.title, style = MaterialTheme.typography.titleSmall)
            Text(pick.reason, style = MaterialTheme.typography.bodySmall)
        }
    }
    TextButton(enabled = !actions.busy, onClick = {
        scope.launch { actions.run { mix = client.pairBlend(account); picks = emptyList() } }
    }) { Text("Refresh blend") }
    actions.Status()
}
