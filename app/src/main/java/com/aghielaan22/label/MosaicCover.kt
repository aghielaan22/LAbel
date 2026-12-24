package com.aghielaan22.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Editorial 2x2 mosaic cover for playlists, Recently Played, and Mixtapes.
 * Automatically fills missing artwork slots with deterministic [GenerativeCoverArt].
 */
@Composable
fun MosaicCover(
    songs: List<Song>,
    playlistTitle: String,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp)
) {
    val slots = remember(songs) {
        val withArt = songs.filter { !it.thumbnailUrl.isNullOrBlank() }.distinctBy { it.thumbnailUrl }
        when {
            withArt.size >= 4 -> withArt.take(4)
            withArt.isNotEmpty() -> {
                val extras = songs.filter { s -> withArt.none { it.id == s.id } }
                (withArt + extras).take(4)
            }
            else -> songs.take(4)
        }
    }

    when {
        slots.isEmpty() -> GenerativeCoverArt(
            key = "playlist:$playlistTitle",
            title = playlistTitle,
            modifier = modifier,
            shape = shape
        )

        slots.size == 1 -> {
            val only = slots.first()
            Artwork(
                url = only.artworkUrl(512),
                fallbackUrl = only.thumbnailUrl,
                fallbackKey = only.id,
                fallbackTitle = only.title,
                fallbackArtist = only.artist,
                shape = shape,
                modifier = modifier
            )
        }

        else -> {
            val padded = List(4) { idx -> slots.getOrNull(idx) }
            Column(
                modifier = modifier.clip(shape),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    MosaicTile(padded[0], "$playlistTitle:0", playlistTitle, Modifier.weight(1f).fillMaxHeight())
                    MosaicTile(padded[1], "$playlistTitle:1", playlistTitle, Modifier.weight(1f).fillMaxHeight())
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    MosaicTile(padded[2], "$playlistTitle:2", playlistTitle, Modifier.weight(1f).fillMaxHeight())
                    MosaicTile(padded[3], "$playlistTitle:3", playlistTitle, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun MosaicTile(
    song: Song?,
    fallbackKey: String,
    fallbackTitle: String,
    modifier: Modifier
) {
    if (song == null) {
        GenerativeCoverArt(
            key = fallbackKey,
            title = fallbackTitle,
            modifier = modifier,
            shape = RectangleShape,
            showMonogram = false
        )
    } else {
        Artwork(
            url = song.artworkUrl(256),
            fallbackUrl = song.thumbnailUrl,
            fallbackKey = song.id,
            fallbackTitle = song.title,
            fallbackArtist = song.artist,
            shape = RectangleShape,
            modifier = modifier
        )
    }
}
