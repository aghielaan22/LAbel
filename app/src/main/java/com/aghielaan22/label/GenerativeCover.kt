package com.aghielaan22.label

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlin.math.abs

enum class CoverPattern {
    ConcentricRings,
    DiagonalRibbons,
    MeshBlobs,
    HalftoneGrid,
    StackedBars
}

data class GenerativeCoverPalette(
    val bgStartArgb: Int,
    val bgEndArgb: Int,
    val accentArgb: Int,
    val highlightArgb: Int
)

data class GenerativeCoverSpec(
    val seed: Long,
    val pattern: CoverPattern,
    val palette: GenerativeCoverPalette,
    val monogram: String,
    val angleDegrees: Float
)

/**
 * Deterministic cover art generator for songs or playlists missing real artwork.
 * Uses FNV-1a 64-bit hashing so the same track always produces the exact same cover.
 */
object GenerativeCover {

    val palettes: List<GenerativeCoverPalette> = listOf(
        // Deep plum & blush
        GenerativeCoverPalette(0xFF231628.toInt(), 0xFF3E2242.toInt(), 0xFFC77DAA.toInt(), 0xFFF2D4E4.toInt()),
        // Midnight slate & ice
        GenerativeCoverPalette(0xFF121B26.toInt(), 0xFF20344A.toInt(), 0xFF6DA6CE.toInt(), 0xFFD9ECF7.toInt()),
        // Forest pine & sage
        GenerativeCoverPalette(0xFF13221C.toInt(), 0xFF223D32.toInt(), 0xFF6CA88C.toInt(), 0xFFD5EDE1.toInt()),
        // Terracotta & warm cream
        GenerativeCoverPalette(0xFF2B1814.toInt(), 0xFF4B281E.toInt(), 0xFFD17A54.toInt(), 0xFFF6DFD3.toInt()),
        // Indigo & lilac
        GenerativeCoverPalette(0xFF191933.toInt(), 0xFF2D2C5C.toInt(), 0xFF8B88E0.toInt(), 0xFFE3E2FC.toInt()),
        // Espresso & amber
        GenerativeCoverPalette(0xFF241A12.toInt(), 0xFF42301E.toInt(), 0xFFD19A4A.toInt(), 0xFFF8E8CC.toInt()),
        // Charcoal & pearl
        GenerativeCoverPalette(0xFF16161A.toInt(), 0xFF2B2B33.toInt(), 0xFF8A8A96.toInt(), 0xFFE8E8EE.toInt()),
        // Petrol & mint
        GenerativeCoverPalette(0xFF102428.toInt(), 0xFF1B3F46.toInt(), 0xFF56B2B8.toInt(), 0xFFD2F1F2.toInt())
    )

    fun hashSeed(input: String): Long {
        var hash = -0x340d631b7bdddcdbL // FNV offset basis 0xcbf29ce484222325L signed
        for (ch in input) {
            hash = hash xor ch.code.toLong()
            hash *= 0x100000001b3L
        }
        return hash
    }

    fun monogramFor(title: String?, artist: String?): String {
        val cleanTitle = title.orEmpty().trim()
        val words = cleanTitle.split(Regex("\\s+")).filter { it.any { c -> c.isLetterOrDigit() } }
        return when {
            words.size >= 2 -> "${words[0].first { it.isLetterOrDigit() }.uppercaseChar()}${words[1].first { it.isLetterOrDigit() }.uppercaseChar()}"
            words.size == 1 -> words[0].filter { it.isLetterOrDigit() }.take(2).uppercase()
            !artist.isNullOrBlank() -> artist.trim().filter { it.isLetterOrDigit() }.take(2).uppercase().ifBlank { "♪" }
            else -> "♪"
        }
    }

    fun specFor(key: String?, title: String? = null, artist: String? = null): GenerativeCoverSpec {
        val seedSource = listOfNotNull(
            key?.takeIf { it.isNotBlank() },
            title?.takeIf { it.isNotBlank() },
            artist?.takeIf { it.isNotBlank() }
        ).joinToString("|").ifBlank { "label-default-cover" }

        val seed = hashSeed(seedSource)
        val positive = abs(seed xor (seed ushr 32))
        val paletteIndex = (positive % palettes.size).toInt()
        val patternIndex = ((positive / palettes.size) % CoverPattern.entries.size).toInt()
        val angle = (((positive ushr 12) % 90L) - 45L).toFloat()

        return GenerativeCoverSpec(
            seed = seed,
            pattern = CoverPattern.entries[patternIndex],
            palette = palettes[paletteIndex],
            monogram = monogramFor(title, artist),
            angleDegrees = angle
        )
    }
}

@Composable
fun GenerativeCoverArt(
    key: String?,
    title: String? = null,
    artist: String? = null,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    showMonogram: Boolean = true
) {
    val spec = remember(key, title, artist) { GenerativeCover.specFor(key, title, artist) }
    val bgStart = Color(spec.palette.bgStartArgb)
    val bgEnd = Color(spec.palette.bgEndArgb)
    val accent = Color(spec.palette.accentArgb)
    val highlight = Color(spec.palette.highlightArgb)

    Box(modifier = modifier.clip(shape), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(bgStart, bgEnd),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            when (spec.pattern) {
                CoverPattern.ConcentricRings -> {
                    val center = Offset(size.width * 0.68f, size.height * 0.34f)
                    val baseR = size.minDimension * 0.22f
                    for (i in 1..4) {
                        drawCircle(
                            color = (if (i % 2 == 0) highlight else accent).copy(alpha = 0.28f - i * 0.04f),
                            radius = baseR * i,
                            center = center,
                            style = Stroke(width = size.minDimension * 0.045f)
                        )
                    }
                }

                CoverPattern.DiagonalRibbons -> {
                    rotate(spec.angleDegrees, pivot = Offset(size.width / 2f, size.height / 2f)) {
                        val bandW = size.width * 0.22f
                        drawRoundRect(
                            color = accent.copy(alpha = 0.32f),
                            topLeft = Offset(-size.width * 0.2f, size.height * 0.16f),
                            size = Size(size.width * 1.4f, bandW),
                            cornerRadius = CornerRadius(bandW / 2f, bandW / 2f)
                        )
                        drawRoundRect(
                            color = highlight.copy(alpha = 0.20f),
                            topLeft = Offset(-size.width * 0.2f, size.height * 0.56f),
                            size = Size(size.width * 1.4f, bandW * 0.65f),
                            cornerRadius = CornerRadius(bandW / 2f, bandW / 2f)
                        )
                    }
                }

                CoverPattern.MeshBlobs -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.52f), Color.Transparent),
                            center = Offset(size.width * 0.22f, size.height * 0.28f),
                            radius = size.maxDimension * 0.65f
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.22f, size.height * 0.28f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(highlight.copy(alpha = 0.30f), Color.Transparent),
                            center = Offset(size.width * 0.80f, size.height * 0.78f),
                            radius = size.maxDimension * 0.58f
                        ),
                        radius = size.maxDimension * 0.58f,
                        center = Offset(size.width * 0.80f, size.height * 0.78f)
                    )
                }

                CoverPattern.HalftoneGrid -> {
                    val step = size.minDimension / 5f
                    val dotR = size.minDimension * 0.055f
                    for (row in 0..5) {
                        for (col in 0..5) {
                            val fade = 0.30f * ((row + col) / 10f) + 0.06f
                            drawCircle(
                                color = accent.copy(alpha = fade),
                                radius = dotR * (0.65f + 0.5f * ((row + 1) / 6f)),
                                center = Offset(col * step + step * 0.5f, row * step + step * 0.5f)
                            )
                        }
                    }
                }

                CoverPattern.StackedBars -> {
                    val barCount = 5
                    val gap = size.width * 0.04f
                    val barW = (size.width * 0.72f - gap * (barCount - 1)) / barCount
                    val startX = size.width * 0.14f
                    val heights = floatArrayOf(0.32f, 0.58f, 0.74f, 0.44f, 0.62f)
                    for (i in 0 until barCount) {
                        val h = size.height * heights[(i + abs(spec.seed.toInt()) % barCount) % barCount]
                        drawRoundRect(
                            color = (if (i == 2) highlight else accent).copy(alpha = if (i == 2) 0.36f else 0.24f),
                            topLeft = Offset(startX + i * (barW + gap), size.height - h * 0.88f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }
            }

            // Subtle diagonal sheen
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.55f, 0f)
                lineTo(0f, size.height * 0.55f)
                close()
            }
            drawPath(path, color = Color.White.copy(alpha = 0.04f))
        }

        if (showMonogram) {
            Text(
                text = spec.monogram,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                ),
                color = highlight.copy(alpha = 0.88f)
            )
        }
    }
}
