package com.aghielaan22.label

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.delay

@Composable
internal fun StudioChatBannerHost(
    chatVisible: Boolean,
    modifier: Modifier = Modifier,
    onOpenChat: () -> Unit
) {
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    DisposableEffect(lifecycle) {
        fun refresh() {
            StudioChat.setForeground(lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true)
        }
        val observer = LifecycleEventObserver { _, _ -> refresh() }
        lifecycle?.addObserver(observer)
        refresh()
        onDispose {
            lifecycle?.removeObserver(observer)
            StudioChat.setForeground(false)
        }
    }

    val banner = StudioChat.banner
    LaunchedEffect(banner?.id, chatVisible) {
        if (banner != null) {
            if (!chatVisible) delay(5_500)
            if (StudioChat.banner?.id == banner.id) StudioChat.dismissBanner()
        }
    }

    AnimatedContent(
        targetState = banner.takeUnless { chatVisible },
        modifier = modifier,
        transitionSpec = {
            (slideInVertically { -it } + fadeIn()) togetherWith
                (slideOutVertically { -it } + fadeOut())
        },
        contentKey = { it != null },
        label = "Studio chat banner"
    ) { message ->
        if (message == null) {
            Box(Modifier)
        } else {
            val sticker = studioStickers.firstOrNull { message.kind == "sticker" && it.id == message.value }
            val scheme = MaterialTheme.colorScheme
            val shape = RoundedCornerShape(24.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassPanel(shape)
                    .background(scheme.surface.copy(alpha = 0.68f), shape)
                    .clickable(onClickLabel = "Open Studio chat") {
                        StudioChat.dismissBanner()
                        onOpenChat()
                    }
                    .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Forum, contentDescription = null, tint = scheme.primary)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        message.name,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        if (sticker == null) message.value else "Sent a sticker ${sticker.emoji}",
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                IconButton(onClick = StudioChat::dismissBanner) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss message", tint = scheme.onSurface)
                }
            }
        }
    }
}
