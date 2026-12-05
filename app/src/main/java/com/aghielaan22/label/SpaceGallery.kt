package com.aghielaan22.label

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal data class SpaceGalleryPage(
    val client: PrivateSpaceClient,
    val account: String,
    val photos: List<SpaceMediaItem>,
    val initialIndex: Int
)

internal object SpaceGallery {
    var page by mutableStateOf<SpaceGalleryPage?>(null)
        private set

    fun open(client: PrivateSpaceClient, account: String, photos: List<SpaceMediaItem>, id: String) {
        val start = photos.indexOfFirst { it.id == id }
        if (start >= 0) page = SpaceGalleryPage(client, account, photos, start)
    }

    fun close() { page = null }
}

@Composable
internal fun SpaceGalleryView(gallery: SpaceGalleryPage) {
    BackHandler(onBack = SpaceGallery::close)
    val pager = rememberPagerState(initialPage = gallery.initialIndex) { gallery.photos.size }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0D13))
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }
            .semantics { paneTitle = "Photo gallery" }
            .statusBarsPadding().navigationBarsPadding()
    ) {
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().padding(top = 60.dp),
            key = { gallery.photos[it].id }
        ) { index ->
            SpacePhoto(
                gallery.client, gallery.account, gallery.photos[index],
                description = "Photo ${index + 1} of ${gallery.photos.size}",
                modifier = Modifier.fillMaxSize(),
                scale = ContentScale.Fit,
                clipped = false,
                placeholderColor = Color.White
            )
        }
        Row(
            modifier = Modifier.align(Alignment.TopCenter)
                .fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .glassPanel(RoundedCornerShape(24.dp))
                .background(Color.Black.copy(alpha = 0.58f), RoundedCornerShape(24.dp))
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${pager.currentPage + 1} / ${gallery.photos.size}",
                modifier = Modifier.weight(1f),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall
            )
            IconButton(onClick = SpaceGallery::close) {
                Icon(Icons.Default.Close, contentDescription = "Close gallery", tint = Color.White)
            }
        }
    }
}
