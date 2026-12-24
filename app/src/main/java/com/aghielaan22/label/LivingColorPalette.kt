package com.aghielaan22.label

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin color palette math for LAbel's Living Color system.
 * Kept free of Android framework classes so it is directly testable on the JVM.
 */
data class LivingColorScheme(
    val dominantArgb: Int,
    val backgroundArgb: Int,
    val surfaceTintArgb: Int,
    val accentArgb: Int,
    val secondaryGlowArgb: Int,
    val shadowTintArgb: Int,
    val onBackgroundArgb: Int,
    val isGraphite: Boolean = false
)

object LivingColorMath {

    private const val MAX_DARK_BG_SAT = 0.36f
    private const val MAX_DARK_BG_LIGHTNESS = 0.16f
    private const val MIN_DARK_BG_LIGHTNESS = 0.06f

    private const val MAX_ACCENT_SAT = 0.68f
    private const val MIN_ACCENT_LIGHTNESS_DARK = 0.62f
    private const val MAX_ACCENT_LIGHTNESS_DARK = 0.80f

    private const val GRAPHITE_BG_DARK = 0xFF0A0A0C.toInt()
    private const val GRAPHITE_SURFACE_DARK = 0xFF161619.toInt()
    private const val GRAPHITE_ACCENT_DARK = 0xFFE6E6EA.toInt()
    private const val GRAPHITE_GLOW_DARK = 0xFF2C2C32.toInt()
    private const val GRAPHITE_ON_DARK = 0xFFF5F5F7.toInt()

    private const val GRAPHITE_BG_LIGHT = 0xFFF5F5F7.toInt()
    private const val GRAPHITE_SURFACE_LIGHT = 0xFFEAEAEF.toInt()
    private const val GRAPHITE_ACCENT_LIGHT = 0xFF1C1C1F.toInt()
    private const val GRAPHITE_GLOW_LIGHT = 0xFFDADAE0.toInt()
    private const val GRAPHITE_ON_LIGHT = 0xFF111114.toInt()

    fun graphite(dark: Boolean = true): LivingColorScheme = if (dark) {
        LivingColorScheme(
            dominantArgb = GRAPHITE_SURFACE_DARK,
            backgroundArgb = GRAPHITE_BG_DARK,
            surfaceTintArgb = GRAPHITE_SURFACE_DARK,
            accentArgb = GRAPHITE_ACCENT_DARK,
            secondaryGlowArgb = GRAPHITE_GLOW_DARK,
            shadowTintArgb = 0xFF000000.toInt(),
            onBackgroundArgb = GRAPHITE_ON_DARK,
            isGraphite = true
        )
    } else {
        LivingColorScheme(
            dominantArgb = GRAPHITE_SURFACE_LIGHT,
            backgroundArgb = GRAPHITE_BG_LIGHT,
            surfaceTintArgb = GRAPHITE_SURFACE_LIGHT,
            accentArgb = GRAPHITE_ACCENT_LIGHT,
            secondaryGlowArgb = GRAPHITE_GLOW_LIGHT,
            shadowTintArgb = 0xFF1C1C1F.toInt(),
            onBackgroundArgb = GRAPHITE_ON_LIGHT,
            isGraphite = true
        )
    }

    /**
     * Derives a restrained, high-contrast Living Color scheme from an album's dominant and
     * optional accent colors. Saturation and lightness are capped so surfaces stay calm (80/20 rule).
     */
    fun build(
        dominantArgb: Int,
        accentArgb: Int? = null,
        dark: Boolean = true,
        graphite: Boolean = false
    ): LivingColorScheme {
        if (graphite) return graphite(dark)

        val domHsl = rgbToHsl(dominantArgb)
        val rawAccentHsl = rgbToHsl(accentArgb ?: dominantArgb)

        val bgSat = domHsl[1].coerceIn(0.06f, MAX_DARK_BG_SAT)
        val bgLight = if (dark) {
            (domHsl[2] * 0.42f).coerceIn(MIN_DARK_BG_LIGHTNESS, MAX_DARK_BG_LIGHTNESS)
        } else {
            0.96f
        }
        val background = hslToRgb(domHsl[0], if (dark) bgSat else bgSat * 0.25f, bgLight)

        val surfaceLight = if (dark) (bgLight + 0.06f).coerceAtMost(0.24f) else 0.91f
        val surfaceTint = hslToRgb(domHsl[0], if (dark) bgSat * 0.85f else bgSat * 0.30f, surfaceLight)

        val accentSat = rawAccentHsl[1].coerceIn(0.18f, MAX_ACCENT_SAT)
        val accentLight = if (dark) {
            rawAccentHsl[2].coerceIn(MIN_ACCENT_LIGHTNESS_DARK, MAX_ACCENT_LIGHTNESS_DARK)
        } else {
            rawAccentHsl[2].coerceIn(0.28f, 0.46f)
        }
        val accent = hslToRgb(rawAccentHsl[0], accentSat, accentLight)

        // Analogous hue shift (+28 deg) gives soft atmospheric depth without clashing.
        val glowHue = (domHsl[0] + 28f) % 360f
        val glow = hslToRgb(
            hue = glowHue,
            sat = (domHsl[1] * 0.65f).coerceIn(0.12f, 0.52f),
            light = if (dark) 0.34f else 0.82f
        )

        val shadow = hslToRgb(
            hue = domHsl[0],
            sat = (domHsl[1] * 0.7f).coerceIn(0.08f, 0.55f),
            light = if (dark) 0.22f else 0.32f
        )

        val onBackground = if (relativeLuminance(background) < 0.38f) {
            0xFFF5F5F7.toInt()
        } else {
            0xFF141418.toInt()
        }

        return LivingColorScheme(
            dominantArgb = dominantArgb or 0xFF000000.toInt(),
            backgroundArgb = background,
            surfaceTintArgb = surfaceTint,
            accentArgb = accent,
            secondaryGlowArgb = glow,
            shadowTintArgb = shadow,
            onBackgroundArgb = onBackground,
            isGraphite = false
        )
    }

    /** Relative luminance per WCAG 2.1 (0.0 = black, 1.0 = white). */
    fun relativeLuminance(argb: Int): Float {
        fun channel(v: Int): Float {
            val s = v / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    fun contrastRatio(fgArgb: Int, bgArgb: Int): Float {
        val l1 = relativeLuminance(fgArgb)
        val l2 = relativeLuminance(bgArgb)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    fun rgbToHsl(argb: Int): FloatArray {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return floatArrayOf(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToRgb(hue: Float, sat: Float, light: Float): Int {
        val h = ((hue % 360f) + 360f) % 360f
        val s = sat.coerceIn(0f, 1f)
        val l = light.coerceIn(0f, 1f)
        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - c / 2f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val r = ((r1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val g = ((g1 + m) * 255f).roundToInt().coerceIn(0, 255)
        val b = ((b1 + m) * 255f).roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
