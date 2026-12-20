package com.aghielaan22.label

import android.graphics.Color
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.ConvolutionFunction1D
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.SeparableConvolution
import androidx.media3.effect.SingleColorLut
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
internal fun watchEffects(look: WatchLook, sharpen: Float, color: Float): List<Effect> = buildList {
    when (look) {
        WatchLook.Original -> Unit
        WatchLook.Film -> {
            add(Contrast(0.13f))
            add(HslAdjustment.Builder().adjustSaturation(-16f).build())
            add(RgbAdjustment.Builder().setRedScale(1.05f).setBlueScale(0.91f).build())
        }
        WatchLook.Retro -> {
            add(Contrast(-0.14f))
            add(HslAdjustment.Builder().adjustSaturation(22f).adjustHue(-10f).build())
            add(RgbAdjustment.Builder().setGreenScale(0.91f).build())
        }
        WatchLook.Drawn -> {
            val size = 32
            fun tone(value: Int): Int = ((value * 6f / (size - 1)).roundToInt() * 255f / 6).roundToInt()
            add(SingleColorLut.createFromCube(Array(size) { r -> Array(size) { g ->
                IntArray(size) { b -> Color.rgb(tone(r), tone(g), tone(b)) }
            } }))
        }
    }
    if (color != 0f) add(HslAdjustment.Builder().adjustSaturation(color * 70f).build())
    if (sharpen > 0f) add(object : SeparableConvolution() {
        override fun getConvolution(presentationTimeUs: Long): ConvolutionFunction1D =
            object : ConvolutionFunction1D {
                override fun domainStart() = -1.1f
                override fun domainEnd() = 1.1f
                override fun value(samplePosition: Float): Float = when {
                    abs(samplePosition) < 0.1f -> 1f + sharpen * 0.55f
                    abs(abs(samplePosition) - 1f) < 0.1f -> -sharpen * 0.275f
                    else -> 0f
                }
            }
    })
}
