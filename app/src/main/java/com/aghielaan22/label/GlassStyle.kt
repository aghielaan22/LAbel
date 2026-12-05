package com.aghielaan22.label

internal data class GlassStyle(
    val transparency: Float,
    val blur: Float,
    val refraction: Float,
    val edgeIntensity: Float,
    val edgeWidth: Float,
    val sheen: Float,
    val dispersion: Float,
    val enhanced: Boolean = false
)

internal enum class GlassPreset(val label: String, val style: GlassStyle) {
    Minimal("Minimal", GlassStyle(0.72f, 0.20f, 0.17f, 0.25f, 0.22f, 0.16f, 0f)),
    Balanced("Balanced", GlassStyle(0.50f, 0.52f, 0.45f, 0.55f, 0.40f, 0.46f, 0f)),
    Frosted("Frosted", GlassStyle(0.28f, 0.86f, 0.29f, 0.48f, 0.43f, 0.56f, 0.04f)),
    Maximal("Maximal", GlassStyle(0.74f, 0.48f, 0.94f, 0.90f, 0.77f, 0.72f, 0.53f, enhanced = true))
}
