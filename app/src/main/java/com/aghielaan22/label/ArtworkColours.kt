package com.aghielaan22.label

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import android.util.LruCache

data class PlayerColors(val background: Color, val accent: Color)

object ArtworkColors {

    private val cache = LruCache<String, PlayerColors>(96)

    /** Downloads the cover at [url] and works out its colors. Call from a background thread. */
    suspend fun extract(context: Context, url: String): PlayerColors? {
        cache.get(url)?.let { return it }

        val request = ImageRequest.Builder(context).data(url).size(128, 128).allowHardware(false).build()
        val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
        return fromBitmap(url, result.image.toBitmap())
    }

    /** Samples a small frame for local videos added through the Android document picker. */
    internal fun extractVideo(context: Context, uri: Uri): PlayerColors? {
        val key = "video:$uri"
        cache.get(key)?.let { return it }
        val thumbnail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(128, 128), null) }.getOrNull()
        } else null
        if (thumbnail != null) return fromBitmap(key, thumbnail)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 128, 128)
            } else {
                val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toLongOrNull()
                val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toLongOrNull()
                if (width == null || height == null || width * height > 8_294_400L) return null
                retriever.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            return frame?.let { fromBitmap(key, it) }
        } finally {
            retriever.release()
        }
    }

    private fun fromBitmap(key: String, bitmap: Bitmap): PlayerColors? {
        val palette = Palette.from(bitmap).generate()

        val base = palette.darkVibrantSwatch
            ?: palette.darkMutedSwatch
            ?: palette.dominantSwatch
            ?: return null

        // Keep the background dark enough for white text, even on bright covers
        var background = lerp(Color(base.rgb), Color.Black, 0.3f)
        if (background.luminance() > 0.3f) {
            background = lerp(background, Color.Black, 0.5f)
        }

        val accentSwatch = palette.lightVibrantSwatch
            ?: palette.vibrantSwatch
            ?: palette.lightMutedSwatch

        val colors = PlayerColors(
            background = background,
            accent = accentSwatch?.let { Color(it.rgb) } ?: Color(base.rgb)
        )
        cache.put(key, colors)
        return colors
    }
}