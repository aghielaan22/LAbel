package com.aghielaan22.label

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import coil3.compose.AsyncImage
import kotlin.math.abs

@Composable
fun MiniPlayer(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val song = PlayerController.currentSong ?: return

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val swipeX = with(density) { 64.dp.toPx() }
    val swipeY = with(density) { 28.dp.toPx() }
    val visibleState = remember { MutableTransitionState(false).apply { targetState = true } }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = slideInVertically(tween(320)) { it } + fadeIn(tween(320))
    ) {
        var drag by remember { mutableStateOf(Offset.Zero) }

        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .glassPanel(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { drag = Offset.Zero },
                        onDrag = { change, amount ->
                            change.consume()
                            drag += amount
                        },
                        onDragEnd = {
                            val horizontal = abs(drag.x) > abs(drag.y)
                            when {
                                !horizontal && drag.y < -swipeY -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClick()
                                }

                                horizontal && drag.x > swipeX -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    PlayerController.previous()
                                }

                                horizontal && drag.x < -swipeX -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    PlayerController.next()
                                }
                            }
                        }
                    )
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Artwork(
                    url = song.artworkUrl(192),
                    fallbackUrl = song.thumbnailUrl,
                    fallbackKey = song.id,
                    fallbackTitle = song.title,
                    fallbackArtist = song.artist,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(48.dp)
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { PlayerController.togglePlayPause() }) {
                    PlayPauseIcon(
                        isPlaying = PlayerController.isPlaying,
                        modifier = Modifier.size(28.dp)
                    )
                }
                IconButton(onClick = { PlayerController.next() }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Next")
                }
            }

            // Hairline album-colored progress bar along the bottom edge of the floating capsule
            val playing = PlayerController.isPlaying
            var progress by remember(song.id) {
                val dur = PlayerController.duration()
                mutableFloatStateOf(if (dur > 0) (PlayerController.position().toFloat() / dur).coerceIn(0f, 1f) else 0f)
            }
            LaunchedEffect(song.id, playing, PlayerController.positionRevision) {
                val dur = PlayerController.duration()
                if (dur > 0) progress = (PlayerController.position().toFloat() / dur).coerceIn(0f, 1f)
                while (playing) {
                    delay(500)
                    val d = PlayerController.duration()
                    if (d > 0) progress = (PlayerController.position().toFloat() / d).coerceIn(0f, 1f)
                }
            }
            val barAccent = LocalSongColors.current?.accent ?: MaterialTheme.colorScheme.primary
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(barAccent.copy(alpha = 0.85f))
                )
            }
        }
    }
}