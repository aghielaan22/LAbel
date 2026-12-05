package com.aghielaan22.label

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun GlassSettings() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val style = AppSettings.glassStyle
    val supportsShader = Build.VERSION.SDK_INT >= 33 && LocalView.current.isHardwareAccelerated
    val chosen = GlassPreset.entries.firstOrNull { it.style == style }
    fun select(preset: GlassPreset) {
        AppSettings.updateGlassStyle(preset.style)
        AppSettings.saveGlassStyle()
    }
    DisposableEffect(Unit) {
        onDispose { AppSettings.saveGlassStyle() }
    }

    SettingsGroup("Liquid Glass") {
        SwitchRow(
            title = "Liquid Glass",
            description = "Glass panels across LAbel.",
            checked = AppSettings.glassEnabled,
            onCheckedChange = AppSettings::updateGlassEnabled
        )
        if (AppSettings.glassEnabled) {
            ChoiceSetting(
                title = "Glass preset",
                description = when {
                    AppSettings.batterySaver -> "Battery Saver is pausing glass effects."
                    !supportsShader -> "This device uses frosted glass. Lens effects need Android 13 and hardware acceleration."
                    chosen == null -> "Custom"
                    else -> null
                },
                selected = chosen,
                options = GlassPreset.entries.map { it to it.label },
                onSelect = { it?.let(::select) }
            )
            GlassPreview(Modifier.padding(horizontal = 16.dp))
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.padding(start = 8.dp)) {
                Text(if (expanded) "Hide fine-tuning" else "Fine-tune glass")
            }

            if (expanded) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    GlassSlider("Transparency", style.transparency) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(transparency = it))
                    }
                    GlassSlider("Blur", style.blur) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(blur = it))
                    }
                    GlassSlider("Refraction", style.refraction, supportsShader) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(refraction = it))
                    }
                    GlassSlider("Edge brightness", style.edgeIntensity) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(edgeIntensity = it))
                    }
                    GlassSlider("Edge width", style.edgeWidth) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(edgeWidth = it))
                    }
                    GlassSlider("Surface sheen", style.sheen) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(sheen = it))
                    }
                    GlassSlider("Colour split", style.dispersion, supportsShader) {
                        AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(dispersion = it))
                    }
                }
                SwitchRow(
                    title = "High-quality glass",
                    description = "Adds extra blur samples and live refraction to scrolling panels. Uses more GPU power.",
                    checked = style.enhanced,
                    enabled = supportsShader
                ) {
                    AppSettings.updateGlassStyle(AppSettings.glassStyle.copy(enhanced = it))
                    AppSettings.saveGlassStyle()
                }
            }
        }
    }
}

@Composable
private fun GlassSlider(label: String, value: Float, enabled: Boolean = true, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.bodySmall)
    }
    Slider(
        value = value,
        onValueChange = onChange,
        onValueChangeFinished = AppSettings::saveGlassStyle,
        enabled = enabled
    )
}

@Composable
private fun GlassPreview(modifier: Modifier = Modifier) {
    val source = rememberGlassState()
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().glassSource(source)) {
            drawRect(Brush.horizontalGradient(listOf(scheme.tertiary, scheme.primary, scheme.secondary)))
            val gap = size.width / 13f
            for (i in 0..13) {
                drawLine(scheme.onPrimary.copy(alpha = 0.30f),
                    Offset(i * gap - 50f, size.height), Offset(i * gap + 25f, 0f), strokeWidth = 1.5.dp.toPx())
            }
            drawCircle(scheme.primaryContainer, size.height * 0.27f, Offset(size.width * 0.50f, size.height * 0.35f))
        }
        CompositionLocalProvider(LocalGlassState provides source) {
            Box(
                Modifier.fillMaxWidth(0.68f).height(64.dp)
                    .glassPanel(RoundedCornerShape(22.dp))
                    .background(scheme.surface.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Text("Live preview", color = scheme.onSurface, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
