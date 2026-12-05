package com.aghielaan22.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun StudioChatPanel(code: String) {
    var draft by rememberSaveable(code) { mutableStateOf("") }
    var submittedId by rememberSaveable(code) { mutableStateOf<String?>(null) }
    var submittedText by rememberSaveable(code) { mutableStateOf("") }
    var showStickers by rememberSaveable(code) { mutableStateOf(false) }
    val connected = StudioController.status == StudioStatus.Connected
    val canSend = connected && StudioChat.supported && StudioChat.secondsLeft > 0L &&
        StudioChat.pendingId == null

    LaunchedEffect(StudioChat.deliveredId) {
        if (submittedId != null && StudioChat.deliveredId == submittedId) {
            if (draft == submittedText) draft = ""
            submittedId = null
        }
    }

    val chatFocus = remember { BringIntoViewRequester() }
    LaunchedEffect(StudioChat.chatFocusRequested) {
        if (StudioChat.chatFocusRequested) {
            withFrameNanos { }
            chatFocus.bringIntoView(Rect(0f, 0f, 1f, 1f))
            StudioChat.consumeChatFocus()
        }
    }
    DisposableEffect(code) {
        onDispose { StudioChat.panelVisible = false }
    }

    SettingsGroup("Studio chat") {
        Column(
            Modifier.bringIntoViewRequester(chatFocus)
                .onVisibilityChanged(minFractionVisible = 0.25f) { visible ->
                    StudioChat.panelVisible = visible
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!StudioChat.supported) {
                Text(
                    if (connected) "Waiting for chat. This feature needs the chat-enabled Studio relay."
                    else "Connecting to Studio chat…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            val seconds = StudioChat.secondsLeft
            Text(
                if (seconds == 0L) "Refreshing chat…" else
                    "Resets in %02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioChatHistory(StudioChat.messages)

            if (showStickers) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(studioStickers, key = { it.id }) { sticker ->
                        TextButton(
                            onClick = { StudioController.sendChat("sticker", sticker.id) },
                            enabled = canSend,
                            modifier = Modifier.semantics { contentDescription = sticker.label }
                        ) {
                            Text(sticker.emoji, fontSize = 25.sp)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= StudioChat.TEXT_LIMIT) draft = it },
                label = { Text("Message") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showStickers,
                    onClick = { showStickers = !showStickers },
                    label = { Text("Stickers") }
                )
                Button(
                    enabled = canSend && draft.isNotBlank(),
                    onClick = {
                        StudioController.sendChat("text", draft)?.let {
                            submittedText = draft
                            submittedId = it
                        }
                    }
                ) {
                    Text("Send")
                }
            }
            StudioChat.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun StudioChatHistory(messages: List<StudioChatMessage>) {
    if (messages.isEmpty()) {
        Text("No messages yet.", style = MaterialTheme.typography.bodyMedium)
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.last().id) {
        listState.scrollToItem(messages.lastIndex)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().height(225.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(messages, key = { it.id }) { message ->
            val mine = message.sender == StudioController.myMemberId
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = if (mine) Alignment.End else Alignment.Start
            ) {
                Text(
                    if (mine) "You" else message.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val sticker = studioStickers.firstOrNull {
                    message.kind == "sticker" && it.id == message.value
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (mine) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    if (sticker == null) {
                        Text(message.value, Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    } else {
                        Text(
                            sticker.emoji,
                            Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                .semantics { contentDescription = sticker.label },
                            fontSize = 30.sp
                        )
                    }
                }
            }
        }
    }
}
