package com.aghielaan22.label

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.UUID

internal data class StudioSticker(val id: String, val emoji: String, val label: String)

internal val studioStickers = listOf(
    StudioSticker("love", "💖", "Love"),
    StudioSticker("fire", "🔥", "Fire"),
    StudioSticker("dance", "💃", "Dance"),
    StudioSticker("cry", "🥹", "Tearing up"),
    StudioSticker("star", "🌟", "Star"),
    StudioSticker("headphones", "🎧", "Headphones")
)

internal data class StudioChatMessage(
    val id: String,
    val sender: String,
    val name: String,
    val kind: String,
    val value: String
)

internal object StudioChat {
    const val TEXT_LIMIT = 240
    private const val HISTORY_LIMIT = 80
    private const val DAY_MS = 86_400_000L

    var messages by mutableStateOf(emptyList<StudioChatMessage>())
        private set
    var supported by mutableStateOf(false)
        private set
    var secondsLeft by mutableStateOf(0L)
        private set
    var pendingId by mutableStateOf<String?>(null)
        private set
    var deliveredId by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var banner by mutableStateOf<StudioChatMessage?>(null)
        private set
    var chatFocusRequested by mutableStateOf(false)
        private set
    var panelVisible by mutableStateOf(false)
    private var foreground = false
    private var chatSurfaceVisible = false
    @Volatile var readingChat = false
        private set

    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) dismissBanner()
        updateReadingState()
    }

    fun setChatSurfaceVisible(value: Boolean) {
        chatSurfaceVisible = value
        updateReadingState()
    }

    private fun updateReadingState() {
        val next = foreground && chatSurfaceVisible
        if (readingChat == next) return
        readingChat = next
        StudioController.sendChatPresence()
    }

    fun dismissBanner() { banner = null }

    fun requestChatFocus() { chatFocusRequested = true }

    fun consumeChatFocus() { chatFocusRequested = false }

    private var windowStart = -1L
    private var resetAtElapsed = 0L
    private var pendingSince = 0L

    fun clear() {
        dismissBanner()
        consumeChatFocus()
        messages = emptyList()
        supported = false
        secondsLeft = 0L
        windowStart = -1L
        resetAtElapsed = 0L
        pendingId = null
        deliveredId = null
        error = null
    }

    fun tick(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (pendingId != null && now - pendingSince >= 8_000L) {
            pendingId = null
            error = "Delivery wasn't confirmed. Check the chat before retrying."
        }
        val remaining = resetAtElapsed - now
        secondsLeft = ((remaining + 999L) / 1000L).coerceAtLeast(0L)
        if (supported && remaining <= 0L) messages = emptyList()
        return supported && remaining <= 0L
    }

    fun send(kind: String, value: String, transmit: (String) -> Boolean): String? {
        if (!supported || pendingId != null || tick()) return null
        val content = value.trim()
        val valid = when (kind) {
            "text" -> content.isNotEmpty() && content.length <= TEXT_LIMIT
            "sticker" -> studioStickers.any { it.id == content }
            else -> false
        }
        if (!valid) return null
        val id = UUID.randomUUID().toString()
        val json = JSONObject().put("t", "chat_send").put("kind", kind)
            .put("value", content).put("clientId", id)
        if (!transmit(json.toString())) {
            error = "Connection lost. Try again after reconnecting."
            return null
        }
        error = null
        pendingId = id
        pendingSince = SystemClock.elapsedRealtime()
        return id
    }

    fun receive(json: JSONObject) {
        if (json.optString("t") == "chat_error") {
            if (json.optString("clientId") == pendingId) {
                pendingId = null
                error = json.optString("message", "Couldn't send the message.").take(100)
            }
            return
        }

        val start = json.optLong("startsAt", -1L)
        val reset = json.optLong("resetsAt", -1L)
        val serverTime = json.optLong("s", -1L)
        if (start < 0L || start < windowStart || reset - start != DAY_MS ||
            serverTime < start || serverTime >= reset
        ) return
        if (start > windowStart) {
            messages = emptyList()
            dismissBanner()
        }
        windowStart = start
        resetAtElapsed = SystemClock.elapsedRealtime() + reset - serverTime
        supported = true
        tick()

        if (json.optString("t") == "chat_state") {
            val history = json.optJSONArray("messages") ?: return
            messages = (maxOf(0, history.length() - HISTORY_LIMIT) until history.length())
                .mapNotNull { history.optJSONObject(it)?.let(::parseMessage) }
            return
        }

        val entry = json.optJSONObject("message") ?: return
        val message = parseMessage(entry) ?: return
        if (messages.none { it.id == message.id }) {
            messages = (messages + message).takeLast(HISTORY_LIMIT)
            val ownId = StudioController.myMemberId
            if (foreground && AppSettings.chatBanners && ownId != null && message.sender != ownId) {
                banner = message
            }
        }
        if (entry.optString("clientId") == pendingId) {
            deliveredId = pendingId
            pendingId = null
        }
    }

    private fun parseMessage(json: JSONObject): StudioChatMessage? {
        val id = json.optString("id")
        val kind = json.optString("kind")
        val value = json.optString("value")
        val at = json.optLong("at", -1L)
        if (id.isBlank() || at < windowStart || at - windowStart >= DAY_MS) return null
        when (kind) {
            "text" -> if (value.isBlank() || value.length > TEXT_LIMIT) return null
            "sticker" -> if (studioStickers.none { it.id == value }) return null
            else -> return null
        }
        return StudioChatMessage(
            id, json.optString("sender"), json.optString("name", "Guest").take(24), kind, value
        )
    }
}
