package com.aghielaan22.label

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalAppearance = staticCompositionLocalOf { AppSettings.appearance }

internal class AppearanceSettings {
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

    var glassEnabled by mutableStateOf(true)
        private set

    var batterySaver by mutableStateOf(false)
        private set

    internal var glassStyle by mutableStateOf(GlassPreset.Balanced.style)
        private set

    val glassEffectsEnabled: Boolean
        get() = glassEnabled && !batterySaver

    fun init(p: SharedPreferences, previous: AppearanceSettings? = null) {
        if (prefs != null) return
        if (previous != null && !p.getBoolean("watch_appearance_migrated", false)) {
            val style = previous.glassStyle
            p.edit()
                .putString(KEY_THEME, previous.themeMode.name)
                .putString(KEY_APP_THEME, previous.appTheme.name)
                .putString("theme_artwork", previous.themeArtwork)
                .putBoolean("fill_artwork_backdrop", previous.fillArtworkBackdrop)
                .putFloat("theme_artwork_strength", previous.themeArtworkStrength)
                .putFloat("custom_theme_hue", previous.customThemeHue ?: -1f)
                .putBoolean(KEY_GLASS, previous.glassEnabled)
                .putBoolean(KEY_BATTERY_SAVER, previous.batterySaver)
                .putGlassStyle(style)
                .putBoolean("watch_appearance_migrated", true)
                .apply()
        }
        prefs = p
        themeMode = ThemeMode.entries.firstOrNull { it.name == p.getString(KEY_THEME, null) }
            ?: ThemeMode.System
        appTheme = AppTheme.entries.firstOrNull { it.name == p.getString(KEY_APP_THEME, null) }
            ?: AppTheme.Dynamic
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

    fun updateGlassEnabled(enabled: Boolean) {
        glassEnabled = enabled
        prefs?.edit()?.putBoolean(KEY_GLASS, enabled)?.apply()
    }

    fun updateBatterySaver(enabled: Boolean) {
        batterySaver = enabled
        prefs?.edit()?.putBoolean(KEY_BATTERY_SAVER, enabled)?.apply()
    }

    fun updateGlassStyle(style: GlassStyle) {
        glassStyle = style
    }

    fun saveGlassStyle() {
        prefs?.edit()?.putGlassStyle(glassStyle)?.apply()
    }

    private fun SharedPreferences.Editor.putGlassStyle(style: GlassStyle): SharedPreferences.Editor =
        putFloat(KEY_GLASS_TRANSPARENCY, style.transparency)
            .putFloat("glass_blur", style.blur)
            .putFloat("glass_refraction", style.refraction)
            .putFloat("glass_edge_intensity", style.edgeIntensity)
            .putFloat("glass_edge_width", style.edgeWidth)
            .putFloat("glass_sheen", style.sheen)
            .putFloat("glass_dispersion", style.dispersion)
            .putBoolean("glass_enhanced", style.enhanced)

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_APP_THEME = "app_theme"
        const val KEY_GLASS = "glass_enabled"
        const val KEY_GLASS_TRANSPARENCY = "glass_transparency"
        const val KEY_BATTERY_SAVER = "battery_saver"
    }
}
