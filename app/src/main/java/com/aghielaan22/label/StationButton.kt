package com.aghielaan22.label

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun StationButton() {
    val seed = PlayerController.currentSong ?: HistoryRepository.recentSongs.firstOrNull()
        ?: LibraryRepository.likedSongs.firstOrNull()
        ?: HomeRepository.sections.firstOrNull()?.songs?.firstOrNull()
    if (seed == null || StudioController.active) return
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Song?>(null) }
    var discovery by remember { mutableStateOf(0.45f) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    OutlinedButton(
        onClick = { source = seed; message = null },
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
    ) { Text("Make a Station") }
    val selected = source ?: return
    AlertDialog(
        onDismissRequest = { if (!loading) source = null },
        title = { Text("Make a Station") },
        text = {
            Column {
                Text("Starting from ${selected.title}")
                Text("Familiar to adventurous")
                Slider(value = discovery, enabled = !loading, onValueChange = { discovery = it })
                if (PlayerController.stationActive) {
                    TextButton(enabled = !loading, onClick = {
                        loading = true
                        scope.launch {
                            try {
                                message = PlayerController.steerStation(discovery)
                                if (message == null) source = null
                            } finally {
                                loading = false
                            }
                        }
                    }) { Text("Replace upcoming station tracks") }
                }
                message?.let { Text(it) }
            }
        },
        dismissButton = {
            TextButton(enabled = !loading, onClick = { source = null }) { Text("Cancel") }
        },
        confirmButton = {
            TextButton(enabled = !loading, onClick = {
                loading = true
                message = null
                scope.launch {
                    try {
                        val songs = Recommendations.radio(selected, discovery, 30)
                        when {
                            StudioController.active -> message = "Leave Studio to start your station."
                            songs.isEmpty() -> message = "Couldn't find tracks for this station. Try again."
                            else -> {
                                PlayerController.playStation(songs, discovery)
                                if (PlayerController.errorMessage == null) source = null
                                else message = PlayerController.errorMessage
                            }
                        }
                    } finally {
                        loading = false
                    }
                }
            }) { Text(if (loading) "Finding tracks…" else "Play station") }
        }
    )
}
