package com.aghielaan22.label

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalSongColors = staticCompositionLocalOf<PlayerColors?> { null }

@Composable
fun rememberSongColors(song: Song?): PlayerColors? = rememberArtworkColors(song?.thumbnailUrl)

@Composable
internal fun rememberArtworkColors(url: String?, videoUri: String? = null): PlayerColors? = key(url, videoUri) {
    val context = LocalContext.current.applicationContext
    produceState<PlayerColors?>(null, url, videoUri) {
        if (url != null || videoUri != null) {
            value = try {
                withContext(Dispatchers.IO) {
                    if (videoUri != null) ArtworkColors.extractVideo(context, Uri.parse(videoUri))
                    else url?.let { ArtworkColors.extract(context, it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }.value
}