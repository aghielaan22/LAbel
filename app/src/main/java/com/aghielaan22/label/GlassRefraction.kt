package com.aghielaan22.label

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp

private const val LENS = """
    uniform shader backdrop;
    uniform float2 bounds;
    uniform float radius;
    uniform float bend;
    uniform float bevel;
    uniform float frost;
    uniform float spectrum;
    uniform float quality;

    half4 main(float2 p) {
        float2 center = bounds * 0.5;
        float2 relative = p - center;
        float2 q = abs(relative) - (center - radius);
        float edgeDistance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
        float rim = 1.0 - smoothstep(0.0, bevel, -edgeDistance);
        float2 vector = max(q, 0.0);
        if (max(vector.x, vector.y) < 0.001) {
            vector = q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0);
        }
        float2 normal = sign(relative) * vector / max(length(vector), 0.001);
        float2 sampleAt = p - normal * rim * rim * bend;
        half4 sampleColor = backdrop.eval(sampleAt);
        if (frost > 0.05) {
            float2 x = float2(frost, 0.0);
            float2 y = x.yx;
            sampleColor = (sampleColor * 4.0 + backdrop.eval(sampleAt + x) +
                backdrop.eval(sampleAt - x) + backdrop.eval(sampleAt + y) +
                backdrop.eval(sampleAt - y)) * 0.125;
            if (quality > 0.5) {
                float2 diagonal = (x + y) * 0.72;
                float2 other = (x - y) * 0.72;
                sampleColor = (sampleColor * 8.0 + backdrop.eval(sampleAt + diagonal) +
                    backdrop.eval(sampleAt - diagonal) + backdrop.eval(sampleAt + other) +
                    backdrop.eval(sampleAt - other)) / 12.0;
            }
        }
        if (spectrum > 0.05 && rim > 0.01) {
            float2 split = normal * spectrum * rim;
            half4 red = backdrop.eval(sampleAt + split);
            half4 blue = backdrop.eval(sampleAt - split);
            sampleColor.r = min(red.r, sampleColor.a);
            sampleColor.b = min(blue.b, sampleColor.a);
        }
        return sampleColor;
    }
"""

@RequiresApi(33)
internal fun Modifier.refractedBackdrop(
    state: GlassBackdrop,
    blur: Dp,
    style: GlassStyle,
    shape: Shape
): Modifier = composed {
    val panel = rememberGraphicsLayer()
    val shader = remember { runCatching { RuntimeShader(LENS) }.getOrNull() }
    if (shader == null) return@composed this
    var origin by remember { mutableStateOf(Offset.Zero) }
    onGloballyPositioned { origin = it.positionInWindow() }.drawWithCache {
        if (size.minDimension <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
        val outline = shape.createOutline(size, layoutDirection, this)
        val radius = if (outline is Outline.Rounded) outline.roundRect.topLeftCornerRadius.x else 0f
        shader.setFloatUniform("bounds", size.width, size.height)
        shader.setFloatUniform("radius", minOf(radius, size.minDimension * 0.5f))
        shader.setFloatUniform("bend", minOf(size.minDimension * 0.32f, 33f * density) * style.refraction)
        shader.setFloatUniform("bevel", minOf(size.minDimension * 0.5f, (5f + 19f * style.edgeWidth) * density).coerceAtLeast(1f))
        shader.setFloatUniform("frost", blur.toPx() * 0.48f)
        shader.setFloatUniform("spectrum", style.dispersion * density * 6f)
        shader.setFloatUniform("quality", if (style.enhanced) 1f else 0f)
        panel.renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
        onDrawWithContent {
            val delta = state.origin - origin
            panel.record {
                translate(delta.x, delta.y) { drawLayer(state.layer) }
            }
            drawLayer(panel)
            drawContent()
        }
    }
}
