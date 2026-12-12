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
    private const val KEY_THEME = "theme_mode"
    private const val KEY_APP_THEME = "app_theme"
    private const val KEY_QUALITY = "audio_quality"
    private const val KEY_ARTWORK_STYLE = "now_playing_artwork_style"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_mib"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_MUSIC_GLOW = "music_reactive_glow"
    private const val KEY_GLASS = "glass_enabled"
    private const val KEY_GLASS_TRANSPARENCY = "glass_transparency"
    private const val KEY_CHAT_BANNERS = "chat_banners"
    private const val KEY_BATTERY_SAVER = "battery_saver"

    private var prefs: SharedPreferences? = null

    var themeMode by mutableStateOf(ThemeMode.System)
        private set

    var appTheme by mutableStateOf(AppTheme.Dynamic)
        private set

    var themeArtwork by mutableStateOf<String?>(null)
        private set

    var fillArtworkBackdrop by mutableStateOf(false)
        private set

    var themeArtworkStrength by mutableStateOf(0.55f)
        private set

    var customThemeHue by mutableStateOf<Float?>(null)
        private set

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

    var glassEnabled by mutableStateOf(true)
        private set

    var batterySaver by mutableStateOf(false)
        private set

    val glassEffectsEnabled: Boolean
        get() = glassEnabled && !batterySaver

    internal var glassStyle by mutableStateOf(GlassPreset.Balanced.style)
        private set

    var chatBanners by mutableStateOf(true)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        themeMode = ThemeMode.entries.firstOrNull { it.name == p.getString(KEY_THEME, null) }
            ?: ThemeMode.System
        appTheme = AppTheme.entries.firstOrNull { it.name == p.getString(KEY_APP_THEME, null) }
            ?: AppTheme.Dynamic
        audioQuality = AudioQuality.entries.firstOrNull { it.name == p.getString(KEY_QUALITY, null) }
            ?: AudioQuality.High
        val artwork = p.getString(KEY_ARTWORK_STYLE, null)
        artworkStyle = ArtworkStyle.entries.firstOrNull { it.name == artwork } ?: ArtworkStyle.Cover
        audioCacheLimitMiB = p.getInt(KEY_CACHE_LIMIT, 256).takeIf { it in audioCacheLimitsMiB } ?: 256
        autoplay = p.getBoolean(KEY_AUTOPLAY, true)
        musicReactiveGlow = p.getBoolean(KEY_MUSIC_GLOW, false)
        glassEnabled = p.getBoolean(KEY_GLASS, true)
        val defaults = GlassPreset.Balanced.style
        fun setting(key: String, fallback: Float) =
            p.getFloat(key, fallback).takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: fallback
        themeArtwork = p.getString("theme_artwork", null)
        fillArtworkBackdrop = p.getBoolean("fill_artwork_backdrop", false)
        themeArtworkStrength = setting("theme_artwork_strength", 0.55f)
        customThemeHue = p.getFloat("custom_theme_hue", -1f).takeIf { it in 0f..359f }
        glassStyle = defaults.copy(
            transparency = setting(KEY_GLASS_TRANSPARENCY, defaults.transparency),
            blur = setting("glass_blur", defaults.blur),
            refraction = setting("glass_refraction", defaults.refraction),
            edgeIntensity = setting("glass_edge_intensity", defaults.edgeIntensity),
            edgeWidth = setting("glass_edge_width", defaults.edgeWidth),
            sheen = setting("glass_sheen", defaults.sheen),
            dispersion = setting("glass_dispersion", defaults.dispersion),
            enhanced = p.getBoolean("glass_enhanced", defaults.enhanced)
        )
        chatBanners = p.getBoolean(KEY_CHAT_BANNERS, true)
        batterySaver = p.getBoolean(KEY_BATTERY_SAVER, false)
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs?.edit()?.putString(KEY_THEME, mode.name)?.apply()
    }

    fun updateAppTheme(theme: AppTheme) {
        appTheme = theme
        prefs?.edit()?.putString(KEY_APP_THEME, theme.name)?.apply()
    }

    fun updateThemeArtwork(value: String?) {
        themeArtwork = value
        prefs?.edit()?.putString("theme_artwork", value)?.apply()
    }

    fun updateFillArtworkBackdrop(value: Boolean) {
        fillArtworkBackdrop = value
        prefs?.edit()?.putBoolean("fill_artwork_backdrop", value)?.apply()
    }

    fun updateThemeArtworkStrength(value: Float) {
        themeArtworkStrength = value.coerceIn(0f, 1f)
        prefs?.edit()?.putFloat("theme_artwork_strength", themeArtworkStrength)?.apply()
    }

    fun updateCustomThemeHue(value: Float?) {
        customThemeHue = value
        prefs?.edit()?.putFloat("custom_theme_hue", value ?: -1f)?.apply()
    }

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

    fun updateGlassEnabled(enabled: Boolean) {
        glassEnabled = enabled
        prefs?.edit()?.putBoolean(KEY_GLASS, enabled)?.apply()
    }

    fun updateBatterySaver(enabled: Boolean) {
        batterySaver = enabled
        prefs?.edit()?.putBoolean(KEY_BATTERY_SAVER, enabled)?.apply()
    }

    internal fun updateGlassStyle(style: GlassStyle) {
        glassStyle = style
    }

    internal fun saveGlassStyle() {
        val style = glassStyle
        prefs?.edit()
            ?.putFloat(KEY_GLASS_TRANSPARENCY, style.transparency)
            ?.putFloat("glass_blur", style.blur)
            ?.putFloat("glass_refraction", style.refraction)
            ?.putFloat("glass_edge_intensity", style.edgeIntensity)
            ?.putFloat("glass_edge_width", style.edgeWidth)
            ?.putFloat("glass_sheen", style.sheen)
            ?.putFloat("glass_dispersion", style.dispersion)
            ?.putBoolean("glass_enhanced", style.enhanced)
            ?.apply()
    }

    fun updateChatBanners(enabled: Boolean) {
        chatBanners = enabled
        prefs?.edit()?.putBoolean(KEY_CHAT_BANNERS, enabled)?.apply()
        if (!enabled) StudioChat.dismissBanner()
    }
}
