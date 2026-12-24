package com.aghielaan22.label

import java.net.URI

/**
 * Pure URL and redirect validation policy for GitHub APK updates.
 */
object UpdateUrlPolicy {
    private val allowedHosts = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "codeload.github.com"
    )

    fun isAllowedUpdateUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        val uri = try {
            URI(rawUrl.trim())
        } catch (_: Exception) {
            return false
        }
        if (uri.scheme?.lowercase() != "https") return false
        val host = uri.host?.lowercase() ?: return false
        if (host !in allowedHosts) return false
        return uri.userInfo == null
    }
}
