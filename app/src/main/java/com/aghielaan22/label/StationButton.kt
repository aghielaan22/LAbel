package com.aghielaan22.label

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
internal fun StationButton(modifier: Modifier = Modifier) {
    val seed = PlayerController.currentSong ?: HistoryRepository.recentSongs.firstOrNull()
        ?: LibraryRepository.likedSongs.firstOrNull()
        ?: HomeRepository.sections.firstOrNull()?.songs?.firstOrNull()
    if (seed == null || StudioController.active) return
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf<Song?>(null) }
    var discovery by remember { mutableStateOf(0.45f) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.horizontalGradient(listOf(colors.primaryContainer, colors.surfaceContainerHigh)))
            .clickable { source = seed; message = null }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(colors.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Radio, contentDescription = null, tint = colors.onPrimary)
        }
        Column(Modifier.weight(1f)) {
            Text("Make a Station", style = MaterialTheme.typography.titleMedium, color = colors.onPrimaryContainer)
            Text("Start with ${seed.title}", style = MaterialTheme.typography.bodySmall,
                color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = colors.onPrimaryContainer)
    }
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
