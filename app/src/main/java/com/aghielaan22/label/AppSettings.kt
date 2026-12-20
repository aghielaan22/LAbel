package com.aghielaan22.label

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark")
}

enum class AudioQuality(val label: String) {
    High("High"),
    Standard("Standard"),
    DataSaver("Data saver")
}

object AppSettings {

    private const val PREFS_NAME = "label_settings"
    private const val KEY_QUALITY = "audio_quality"
    private const val KEY_ARTWORK_STYLE = "now_playing_artwork_style"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_mib"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_MUSIC_GLOW = "music_reactive_glow"
    private const val KEY_CHAT_BANNERS = "chat_banners"

    private var prefs: SharedPreferences? = null
    internal val appearance = AppearanceSettings()

    val themeMode get() = appearance.themeMode
    val appTheme get() = appearance.appTheme
    val batterySaver get() = appearance.batterySaver

    var audioQuality by mutableStateOf(AudioQuality.High)
        private set

    var artworkStyle by mutableStateOf(ArtworkStyle.Cover)
        private set

    var audioCacheLimitMiB by mutableStateOf(256)
        private set

    var autoplay by mutableStateOf(true)
        private set

    var musicReactiveGlow by mutableStateOf(false)
        private set

    var chatBanners by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        appearance.init(p)
        audioQuality = AudioQuality.entries.firstOrNull { it.name == p.getString(KEY_QUALITY, null) }
            ?: AudioQuality.High
        val artwork = p.getString(KEY_ARTWORK_STYLE, null)
        artworkStyle = ArtworkStyle.entries.firstOrNull { it.name == artwork } ?: ArtworkStyle.Cover
        audioCacheLimitMiB = p.getInt(KEY_CACHE_LIMIT, 256).takeIf { it in audioCacheLimitsMiB } ?: 256
        autoplay = p.getBoolean(KEY_AUTOPLAY, true)
        musicReactiveGlow = p.getBoolean(KEY_MUSIC_GLOW, false)
        chatBanners = p.getBoolean(KEY_CHAT_BANNERS, true)
    }

    fun updateThemeMode(mode: ThemeMode) = appearance.updateThemeMode(mode)

    fun updateAudioQuality(quality: AudioQuality) {
        audioQuality = quality
        prefs?.edit()?.putString(KEY_QUALITY, quality.name)?.apply()
    }

    fun updateArtworkStyle(style: ArtworkStyle) {
        artworkStyle = style
        prefs?.edit()?.putString(KEY_ARTWORK_STYLE, style.name)?.apply()
    }

    fun updateAudioCacheLimit(limitMiB: Int) {
        require(limitMiB in audioCacheLimitsMiB)
        audioCacheLimitMiB = limitMiB
        prefs?.edit()?.putInt(KEY_CACHE_LIMIT, limitMiB)?.apply()
    }

    fun updateAutoplay(enabled: Boolean) {
        autoplay = enabled
        prefs?.edit()?.putBoolean(KEY_AUTOPLAY, enabled)?.apply()
    }

    fun updateMusicReactiveGlow(enabled: Boolean) {
        musicReactiveGlow = enabled
        prefs?.edit()?.putBoolean(KEY_MUSIC_GLOW, enabled)?.apply()
    }

    fun updateBatterySaver(enabled: Boolean) = appearance.updateBatterySaver(enabled)

    fun updateChatBanners(enabled: Boolean) {
        chatBanners = enabled
        prefs?.edit()?.putBoolean(KEY_CHAT_BANNERS, enabled)?.apply()
        if (!enabled) StudioChat.dismissBanner()
    }
}
