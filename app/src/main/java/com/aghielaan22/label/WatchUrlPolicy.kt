package com.aghielaan22.label

import java.net.URI

/**
 * Pure URL and host allowlist policy for the embedded Watch WebView player.
 * Keeping this pure makes navigation restrictions directly unit-testable on the JVM.
 */
object WatchUrlPolicy {
    const val APP_ASSETS_HOST = "appassets.androidplatform.net"

    private val allowedPlayerHosts = setOf(
        APP_ASSETS_HOST,
        "www.youtube.com",
        "youtube.com",
        "m.youtube.com",
        "www.youtube-nocookie.com",
        "youtube-nocookie.com"
    )

    private val allowedExternalSchemes = setOf("https", "http")

    fun isAllowedPlayerUrl(rawUrl: String?): Boolean {
        val uri = parseSafe(rawUrl) ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "about") return rawUrl.equals("about:blank", ignoreCase = true)
        if (scheme != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host in allowedPlayerHosts
    }

    fun isAllowedExternalUrl(rawUrl: String?): Boolean {
        val uri = parseSafe(rawUrl) ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme !in allowedExternalSchemes) return false
        val host = uri.host?.lowercase() ?: return false
        return host.isNotBlank() && !host.contains(" ")
    }

    fun isSafeYouTubeWatchUrl(rawUrl: String?): Boolean {
        val uri = parseSafe(rawUrl) ?: return false
        if (uri.scheme?.lowercase() != "https") return false
        val host = uri.host?.lowercase() ?: return false
        return host == "www.youtube.com" || host == "youtube.com" ||
            host == "m.youtube.com" || host == "music.youtube.com" ||
            host == "youtu.be"
    }

    private fun parseSafe(raw: String?): URI? {
        if (raw.isNullOrBlank()) return null
        return try {
            URI(raw.trim())
        } catch (_: Exception) {
            null
        }
    }
}
