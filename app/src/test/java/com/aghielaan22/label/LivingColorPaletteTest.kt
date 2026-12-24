package com.aghielaan22.label

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingColorPaletteTest {

    @Test
    fun capsSaturationAndBrightnessForBrightCoversInDarkMode() {
        // Pure neon yellow would blow out text contrast without caps.
        val neonYellow = 0xFFFFFF00.toInt()
        val scheme = LivingColorMath.build(dominantArgb = neonYellow, accentArgb = neonYellow, dark = true)
        val bgHsl = LivingColorMath.rgbToHsl(scheme.backgroundArgb)
        assertTrue("Expected restrained dark saturation, got ${bgHsl[1]}", bgHsl[1] <= 0.37f)
        assertTrue("Expected dark background lightness, got ${bgHsl[2]}", bgHsl[2] <= 0.17f)
        assertTrue(
            "Expected high contrast on background, got ${LivingColorMath.contrastRatio(scheme.onBackgroundArgb, scheme.backgroundArgb)}",
            LivingColorMath.contrastRatio(scheme.onBackgroundArgb, scheme.backgroundArgb) >= 10f
        )
        assertFalse(scheme.isGraphite)
    }

    @Test
    fun graphiteModeReturnsNeutralMonochromePalette() {
        val scheme = LivingColorMath.build(dominantArgb = 0xFFFF2244.toInt(), dark = true, graphite = true)
        assertTrue(scheme.isGraphite)
        val bgHsl = LivingColorMath.rgbToHsl(scheme.backgroundArgb)
        assertTrue("Graphite background should be near-achromatic, got ${bgHsl[1]}", bgHsl[1] <= 0.12f)
        assertTrue(LivingColorMath.contrastRatio(scheme.onBackgroundArgb, scheme.backgroundArgb) >= 12f)
    }

    @Test
    fun rgbHslRoundTripIsAccurate() {
        val colors = listOf(0xFF265A94.toInt(), 0xFFE91E63.toInt(), 0xFF00A86B.toInt(), 0xFF808080.toInt())
        for (c in colors) {
            val hsl = LivingColorMath.rgbToHsl(c)
            val back = LivingColorMath.hslToRgb(hsl[0], hsl[1], hsl[2])
            assertEquals("Round-trip mismatch for #${Integer.toHexString(c)}", c, back)
        }
    }

    @Test
    fun lightModeProducesBrightCalmBackgroundWithDarkText() {
        val scheme = LivingColorMath.build(dominantArgb = 0xFF1A237E.toInt(), dark = false)
        assertTrue(LivingColorMath.relativeLuminance(scheme.backgroundArgb) > 0.85f)
        assertTrue(LivingColorMath.relativeLuminance(scheme.onBackgroundArgb) < 0.05f)
        assertTrue(LivingColorMath.contrastRatio(scheme.onBackgroundArgb, scheme.backgroundArgb) >= 12f)
    }
}
