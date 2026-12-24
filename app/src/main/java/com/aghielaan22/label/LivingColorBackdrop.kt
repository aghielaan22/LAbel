package com.aghielaan22.label

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen atmospheric backdrop inspired by Apple Music's calm restraint:
 * - Animated 650ms palette crossfade across tracks
 * - Soft radial album-colored blobs that gently breathe while playing
 * - Low-opacity procedural grain to eliminate 8-bit gradient banding
 * - Automatic tonal fallback when Battery Saver is enabled
 */
@Composable
fun LivingColorBackdrop(
    dominantColor: Color,
    accentColor: Color,
    isPlaying: Boolean,
    graphite: Boolean = false,
    batterySaver: Boolean = AppSettings.batterySaver,
    modifier: Modifier = Modifier
) {
    val scheme = remember(dominantColor, accentColor, graphite) {
        LivingColorMath.build(
            dominantArgb = dominantColor.toArgb(),
            accentArgb = accentColor.toArgb(),
            dark = true,
            graphite = graphite
        )
    }

    val crossfadeMs = if (batterySaver) 0 else 650
    val animatedBg by animateColorAsState(
        targetValue = Color(scheme.backgroundArgb),
        animationSpec = tween(crossfadeMs),
        label = "livingBg"
    )
    val animatedAccent by animateColorAsState(
        targetValue = Color(scheme.accentArgb),
        animationSpec = tween(crossfadeMs),
        label = "livingAccent"
    )
    val animatedGlow by animateColorAsState(
        targetValue = Color(scheme.secondaryGlowArgb),
        animationSpec = tween(crossfadeMs),
        label = "livingGlow"
    )

    val phase = if (!batterySaver && isPlaying && !graphite) {
        val transition = rememberInfiniteTransition(label = "livingBreath")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (Math.PI * 2.0).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "livingPhase"
        )
        value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val maxDim = size.maxDimension.coerceAtLeast(1f)
                val night = Color(0xFF0A0A0D)

                // Deterministic lightweight grain points cached per surface size to stop banding.
                val rng = Random(42071)
                val grainCount = if (batterySaver) 0 else 160
                val grainLight = List(grainCount / 2) { Offset(rng.nextFloat() * w, rng.nextFloat() * h) }
                val grainDark = List(grainCount / 2) { Offset(rng.nextFloat() * w, rng.nextFloat() * h) }

                val baseWash = Brush.verticalGradient(
                    colors = listOf(
                        lerp(night, animatedBg, 0.88f),
                        lerp(night, animatedBg, 0.45f),
                        Color(0xFF060608)
                    ),
                    endY = h
                )

                val driftX = sin(phase) * w * 0.05f
                val driftY = cos(phase) * h * 0.035f

                val blob1 = Brush.radialGradient(
                    colors = listOf(animatedAccent.copy(alpha = if (graphite) 0.05f else 0.24f), Color.Transparent),
                    center = Offset(w * 0.78f + driftX, h * 0.18f + driftY),
                    radius = maxDim * 0.56f
                )
                val blob2 = Brush.radialGradient(
                    colors = listOf(animatedGlow.copy(alpha = if (graphite) 0.04f else 0.22f), Color.Transparent),
                    center = Offset(w * 0.16f - driftX * 0.8f, h * 0.44f - driftY * 0.7f),
                    radius = maxDim * 0.52f
                )
                val blob3 = Brush.radialGradient(
                    colors = listOf(animatedBg.copy(alpha = if (graphite) 0.06f else 0.30f), Color.Transparent),
                    center = Offset(w * 0.55f + driftY * 0.6f, h * 0.82f),
                    radius = maxDim * 0.48f
                )

                onDrawBehind {
                    drawRect(baseWash)
                    if (!batterySaver) {
                        drawRect(blob1)
                        drawRect(blob2)
                        drawRect(blob3)
                        if (grainLight.isNotEmpty()) {
                            drawPoints(
                                points = grainLight,
                                pointMode = PointMode.Points,
                                color = Color.White.copy(alpha = 0.025f),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                            drawPoints(
                                points = grainDark,
                                pointMode = PointMode.Points,
                                color = Color.Black.copy(alpha = 0.04f),
                                strokeWidth = 2f,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
    )
}
