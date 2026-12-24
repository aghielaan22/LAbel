package com.aghielaan22.label.pet

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

internal fun resolvePalette(
    species: PetSpecies,
    colorMode: PetColorMode,
    albumAccent: Color?
): ListenPetSprites.SpeciesPalette {
    val natural = ListenPetSprites.naturalPalette(species)
    return when (colorMode) {
        PetColorMode.NATURAL -> natural
        PetColorMode.ALBUM_ART -> {
            val accent = albumAccent ?: return natural
            val body = lerp(Color(natural.body), accent, 0.58f)
            val dark = lerp(Color(natural.dark), accent, 0.45f)
            val light = lerp(Color.White, accent, 0.20f)
            val stripe = lerp(accent, Color.Black, 0.35f)
            ListenPetSprites.SpeciesPalette(
                body = colorToArgbInt(body),
                dark = colorToArgbInt(dark),
                light = colorToArgbInt(light),
                stripe = colorToArgbInt(stripe),
                blush = natural.blush
            )
        }
        PetColorMode.OCEAN -> ListenPetSprites.SpeciesPalette(
            body = 0xFF4CA8D6.toInt(), dark = 0xFF1F5D85.toInt(),
            light = 0xFFE3F5FF.toInt(), stripe = 0xFF2874A6.toInt(), blush = 0xFFFF9FB0.toInt()
        )
        PetColorMode.MINT -> ListenPetSprites.SpeciesPalette(
            body = 0xFF6CD6B2.toInt(), dark = 0xFF2E8C72.toInt(),
            light = 0xFFE6FFF6.toInt(), stripe = 0xFF40AB8A.toInt(), blush = 0xFFFFA8BB.toInt()
        )
        PetColorMode.SUNSET -> ListenPetSprites.SpeciesPalette(
            body = 0xFFFF9364.toInt(), dark = 0xFFB84C2C.toInt(),
            light = 0xFFFFEFE6.toInt(), stripe = 0xFFD9643A.toInt(), blush = 0xFFFFC178.toInt()
        )
        PetColorMode.BERRY -> ListenPetSprites.SpeciesPalette(
            body = 0xFFD16CA6.toInt(), dark = 0xFF7D2E5E.toInt(),
            light = 0xFFFFE6F4.toInt(), stripe = 0xFFA3477E.toInt(), blush = 0xFFFFB2C8.toInt()
        )
        PetColorMode.LAVENDER -> ListenPetSprites.SpeciesPalette(
            body = 0xFFA68CE8.toInt(), dark = 0xFF5D469C.toInt(),
            light = 0xFFF2ECFF.toInt(), stripe = 0xFF7E64C4.toInt(), blush = 0xFFFFA8CA.toInt()
        )
        PetColorMode.NOIR -> ListenPetSprites.SpeciesPalette(
            body = 0xFF6D7380.toInt(), dark = 0xFF2B2F38.toInt(),
            light = 0xFFE8ECF2.toInt(), stripe = 0xFF434954.toInt(), blush = 0xFFD699A4.toInt()
        )
    }
}

private fun colorToArgbInt(c: Color): Int {
    val a = (c.alpha * 255f).toInt().coerceIn(0, 255)
    val r = (c.red * 255f).toInt().coerceIn(0, 255)
    val g = (c.green * 255f).toInt().coerceIn(0, 255)
    val b = (c.blue * 255f).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

@Composable
fun rememberSystemAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }
}

@Composable
fun ListenPetCanvas(
    species: PetSpecies,
    mood: PetMood,
    stage: EvolutionStage,
    colorMode: PetColorMode,
    accessory: PetAccessory,
    scene: PetScene,
    albumAccent: Color?,
    beatLevel: Float,
    animate: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    onTouchZone: ((PetTouchZone) -> Unit)? = null,
    onGesture: ((PetGesture) -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    var tapPulseAtMs by remember { mutableLongStateOf(0L) }
    var lastTapZone by remember { mutableStateOf(PetTouchZone.HEAD) }
    var lastGesture by remember { mutableStateOf<PetGesture?>(null) }
    var lastRubAtMs by remember { mutableLongStateOf(0L) }
    var rubAccum by remember { mutableStateOf(0f) }

    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "pet_loop")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pet_phase"
        ).value
    } else {
        0f
    }

    val clampedBeat = if (animate && isPlaying) beatLevel.coerceIn(0f, 1f) else 0f
    val palette = remember(species, colorMode, albumAccent) {
        resolvePalette(species, colorMode, albumAccent)
    }
    val activeReaction = tapPulseAtMs > 0L && (System.currentTimeMillis() - tapPulseAtMs) in 0..900L
    val effectiveMood = if (activeReaction && mood != PetMood.ASLEEP) PetMood.HAPPY else mood
    val sprite = remember(species, effectiveMood) {
        ListenPetSprites.layered(species, effectiveMood)
    }
    val anchors = remember(species) {
        ListenPetSprites.accessoryAnchors(species)
    }

    val gestureModifier = if (onGesture != null || onTouchZone != null) {
        modifier
            .pointerInput(onGesture, onTouchZone) {
                detectTapGestures(
                    onTap = { offset ->
                        val relY = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val zone = when {
                            relY < 0.48f -> PetTouchZone.HEAD
                            relY < 0.78f -> PetTouchZone.BELLY
                            else -> PetTouchZone.FEET
                        }
                        val gesture = when (zone) {
                            PetTouchZone.HEAD -> PetGesture.HEAD_PAT
                            PetTouchZone.BELLY -> PetGesture.BELLY_TICKLE
                            PetTouchZone.FEET -> PetGesture.FOOT_BOOP
                        }
                        lastTapZone = zone
                        lastGesture = gesture
                        tapPulseAtMs = System.currentTimeMillis()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onGesture?.invoke(gesture) ?: onTouchZone?.invoke(zone)
                    },
                    onDoubleTap = {
                        lastTapZone = PetTouchZone.HEAD
                        lastGesture = PetGesture.DOUBLE_TAP
                        tapPulseAtMs = System.currentTimeMillis()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGesture?.invoke(PetGesture.DOUBLE_TAP) ?: onTouchZone?.invoke(PetTouchZone.HEAD)
                    },
                    onLongPress = {
                        lastTapZone = PetTouchZone.BELLY
                        lastGesture = PetGesture.CUDDLE
                        tapPulseAtMs = System.currentTimeMillis()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onGesture?.invoke(PetGesture.CUDDLE) ?: onTouchZone?.invoke(PetTouchZone.BELLY)
                    }
                )
            }
            .pointerInput(onGesture) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        rubAccum += kotlin.math.abs(dragAmount)
                        val now = System.currentTimeMillis()
                        if (rubAccum > 70f && now - lastRubAtMs > 750L) {
                            rubAccum = 0f
                            lastRubAtMs = now
                            lastTapZone = PetTouchZone.BELLY
                            lastGesture = PetGesture.RUB
                            tapPulseAtMs = now
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onGesture?.invoke(PetGesture.RUB) ?: onTouchZone?.invoke(PetTouchZone.BELLY)
                        }
                    },
                    onDragEnd = { rubAccum = 0f },
                    onDragCancel = { rubAccum = 0f }
                )
            }
    } else modifier

    Canvas(modifier = gestureModifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // 1. Scene background
        drawPetScene(scene, phase, clampedBeat, albumAccent)

        // 2. Compute integer-snapped grid metrics (zero hairline gaps between pixels)
        val grid = ListenPetSprites.GRID_SIZE
        val spriteArea = minOf(w * 0.78f, h * 0.76f)
        val px = (spriteArea / grid).coerceAtLeast(1f)
        val originX = floor((w - px * grid) / 2f)
        val originY = floor((h - px * grid) / 2f + h * 0.06f)

        // Breathing + beat bounce
        val breathOffsetY = if (animate) {
            val base = if (mood == PetMood.ASLEEP) 0.35f else 0.5f
            (sin(phase) * base * px)
        } else 0f
        val beatBounceY = if (mood == PetMood.ASLEEP) 0f else (-clampedBeat * 1.4f * px)
        val wagSpeed = if (activeReaction) 6f else 2f
        val wagAmp = if (activeReaction) 1.05f else 0.45f
        val tailShiftX = if (animate && mood != PetMood.ASLEEP) (sin(phase * wagSpeed) * wagAmp * px) else 0f
        val headShiftY = if (mood == PetMood.ASLEEP) 0.25f * px else (-clampedBeat * 0.55f * px)

        val tapAgeMs = System.currentTimeMillis() - tapPulseAtMs
        val tapPop = if (animate && tapPulseAtMs > 0L && tapAgeMs in 0..520L) {
            val t = tapAgeMs / 520f
            val amp = when (lastGesture) {
                PetGesture.DOUBLE_TAP -> -2.1f
                PetGesture.CUDDLE -> -0.5f
                PetGesture.RUB -> -0.7f
                else -> -1.2f
            }
            sin(t * PI.toFloat()) * amp * px
        } else 0f

        // 3. Ground shadow
        val shadowScale = 1f - (clampedBeat * 0.14f)
        drawOval(
            color = Color.Black.copy(alpha = 0.24f),
            topLeft = Offset(
                originX + px * (5f + (1f - shadowScale) * 4f),
                originY + px * 21.4f
            ),
            size = Size(px * 14f * shadowScale, px * 2.1f)
        )

        // 4. Evolution crest halo behind head (Stage III+)
        if (stage.ordinal >= EvolutionStage.COMPANION.ordinal) {
            val glowAlpha = 0.14f + stage.ordinal * 0.04f + clampedBeat * 0.14f
            val glowColor = albumAccent ?: Color(0xFFFFD54F)
            drawCircle(
                color = glowColor.copy(alpha = glowAlpha.coerceAtMost(0.45f)),
                radius = px * (9.5f + clampedBeat * 1.1f),
                center = Offset(originX + px * 12f, originY + px * 12f + beatBounceY * 0.5f)
            )
        }

        val yBase = originY + breathOffsetY + beatBounceY + tapPop

        // 5. Layered 24x24 pixel sprite (zero seams)
        drawPixelLayer(sprite.tail, originX + tailShiftX, yBase, px, palette)
        drawPixelLayer(sprite.body, originX, yBase, px, palette)
        drawPixelLayer(sprite.paws, originX, originY + tapPop * 0.3f, px, palette)
        drawPixelLayer(sprite.ears, originX, yBase + headShiftY, px, palette)
        drawPixelLayer(sprite.head, originX, yBase + headShiftY, px, palette)
        drawPixelLayer(sprite.eyes, originX, yBase + headShiftY, px, palette)
        drawPixelLayer(sprite.mouth, originX, yBase + headShiftY, px, palette)

        // 6. Accessory layer
        drawAccessory(accessory, anchors, originX, yBase + headShiftY, px, albumAccent, clampedBeat)

        // 7. Sleep Zzz animation when SleepTimer is active
        if (mood == PetMood.ASLEEP) {
            drawSleepZzz(originX, yBase, px, phase)
        }

        // 8. Beat musical notes around pet
        if (animate && isPlaying && clampedBeat > 0.25f && mood != PetMood.ASLEEP) {
            drawBeatSparkles(originX, yBase, px, phase, clampedBeat, albumAccent ?: Color(0xFFFFD54F))
        }

        // 9. Quick tap burst
        if (animate && tapPulseAtMs > 0L && tapAgeMs in 0..500L) {
            val t = tapAgeMs / 500f
            val centerY = when (lastTapZone) {
                PetTouchZone.HEAD -> yBase + px * 6f
                PetTouchZone.BELLY -> yBase + px * 13f
                PetTouchZone.FEET -> originY + px * 20f
            }
            val burstColor = Color(0xFFFF7AA2).copy(alpha = 1f - t)
            for (i in 0 until 5) {
                val angle = (i * 72f + 15f) * (PI / 180.0)
                val dist = px * (1.5f + t * 5f)
                val bx = originX + px * 12f + (cos(angle) * dist).toFloat()
                val by = centerY + (sin(angle) * dist).toFloat() - t * px * 2f
                drawRect(
                    color = burstColor,
                    topLeft = Offset(bx, by),
                    size = Size(px * 0.9f, px * 0.9f)
                )
            }
        }
    }
}

private fun DrawScope.drawPixelLayer(
    layer: List<String>,
    originX: Float,
    originY: Float,
    px: Float,
    palette: ListenPetSprites.SpeciesPalette
) {
    val ink = Color(0xFF1A1C24.toInt())
    val tear = Color(0xFF72C7FF.toInt())
    val white = Color.White

    for (r in layer.indices) {
        val row = layer[r]
        val y0 = floor(originY + r * px)
        val y1 = ceil(originY + (r + 1) * px)
        val cellH = (y1 - y0).coerceAtLeast(1f)

        for (c in row.indices) {
            val ch = row[c]
            if (ch == '.') continue
            val color = when (ch) {
                'B' -> Color(palette.body)
                'D' -> Color(palette.dark)
                'L' -> Color(palette.light)
                'S' -> Color(palette.stripe)
                'E' -> ink
                'P' -> Color(palette.blush)
                'T' -> tear
                'W' -> white
                else -> continue
            }
            val x0 = floor(originX + c * px)
            val x1 = ceil(originX + (c + 1) * px)
            val cellW = (x1 - x0).coerceAtLeast(1f)
            drawRect(color = color, topLeft = Offset(x0, y0), size = Size(cellW, cellH))
        }
    }
}

private fun DrawScope.drawPx(originX: Float, originY: Float, px: Float, r: Float, c: Float, w: Float = 1f, h: Float = 1f, color: Color) {
    val x0 = floor(originX + c * px)
    val y0 = floor(originY + r * px)
    val x1 = ceil(originX + (c + w) * px)
    val y1 = ceil(originY + (r + h) * px)
    drawRect(color = color, topLeft = Offset(x0, y0), size = Size((x1 - x0).coerceAtLeast(1f), (y1 - y0).coerceAtLeast(1f)))
}

private fun DrawScope.drawAccessory(
    accessory: PetAccessory,
    a: ListenPetSprites.AccessoryAnchors,
    ox: Float,
    oy: Float,
    px: Float,
    albumAccent: Color?,
    beat: Float
) {
    when (accessory) {
        PetAccessory.NONE -> Unit
        PetAccessory.BOW -> {
            val pink = Color(0xFFFF6E9C.toInt())
            val dark = Color(0xFFD63F73.toInt())
            drawPx(ox, oy, px, a.bowRow.toFloat(), (a.bowCol - 2).toFloat(), 2f, 2f, pink)
            drawPx(ox, oy, px, a.bowRow.toFloat(), (a.bowCol + 1).toFloat(), 2f, 2f, pink)
            drawPx(ox, oy, px, (a.bowRow + 0.5f), a.bowCol.toFloat(), 1f, 1f, dark)
        }
        PetAccessory.GLASSES -> {
            val frame = Color(0xFF1E222B.toInt())
            val lens = Color(0x80B3E5FC.toInt())
            drawPx(ox, oy, px, a.glassesRow.toFloat(), (a.glassesCol - 4).toFloat(), 4f, 3f, frame)
            drawPx(ox, oy, px, (a.glassesRow + 0.5f), (a.glassesCol - 3.3f), 2.6f, 2f, lens)
            drawPx(ox, oy, px, a.glassesRow.toFloat(), (a.glassesCol + 1).toFloat(), 4f, 3f, frame)
            drawPx(ox, oy, px, (a.glassesRow + 0.5f), (a.glassesCol + 1.7f), 2.6f, 2f, lens)
            drawPx(ox, oy, px, (a.glassesRow + 1).toFloat(), a.glassesCol.toFloat(), 1f, 1f, frame)
        }
        PetAccessory.CROWN -> {
            val gold = Color(0xFFFFD54F.toInt())
            val gem = Color(0xFFE53935.toInt())
            drawPx(ox, oy, px, (a.crownRow + 1).toFloat(), (a.crownCol - 3).toFloat(), 7f, 2f, gold)
            drawPx(ox, oy, px, a.crownRow.toFloat(), (a.crownCol - 3).toFloat(), 1f, 1f, gold)
            drawPx(ox, oy, px, (a.crownRow - 0.5f), a.crownCol.toFloat(), 1f, 1.5f, gold)
            drawPx(ox, oy, px, a.crownRow.toFloat(), (a.crownCol + 3).toFloat(), 1f, 1f, gold)
            drawPx(ox, oy, px, (a.crownRow + 1.4f), a.crownCol.toFloat(), 1f, 1f, gem)
        }
        PetAccessory.SCARF -> {
            val wool = Color(0xFFE55966.toInt())
            val stripe = Color(0xFFFFD1DC.toInt())
            drawPx(ox, oy, px, 15f, 7f, 10f, 2f, wool)
            drawPx(ox, oy, px, 17f, 13f, 2.5f, 3.5f, wool)
            drawPx(ox, oy, px, 18.5f, 13f, 2.5f, 1f, stripe)
        }
        PetAccessory.HALO -> {
            val gold = Color(0xFFFFEA70.toInt())
            val glow = Color(0x66FFE082.toInt())
            drawPx(ox, oy, px, (a.crownRow - 2.2f), (a.crownCol - 3.5f), 8f, 1.4f, glow)
            drawPx(ox, oy, px, (a.crownRow - 1.8f), (a.crownCol - 3f), 7f, 1f, gold)
        }
        PetAccessory.HEADPHONES -> {
            val band = Color(0xFF232732.toInt())
            val cup = albumAccent ?: Color(0xFF42A5F5.toInt())
            val pad = Color(0xFFCFD8DC.toInt())
            drawPx(ox, oy, px, (a.crownRow + 0.5f), 5f, 14f, 1.3f, band)
            drawPx(ox, oy, px, (a.crownRow + 1.5f), 4.5f, 1.2f, 8.5f, band)
            drawPx(ox, oy, px, (a.crownRow + 1.5f), 18.3f, 1.2f, 8.5f, band)
            drawPx(ox, oy, px, (a.glassesRow - 0.5f), 3.3f, 2.4f, 4.4f, cup)
            drawPx(ox, oy, px, (a.glassesRow - 0.5f), 18.3f, 2.4f, 4.4f, cup)
            drawPx(ox, oy, px, (a.glassesRow + 0.3f), 5.3f, 0.8f, 2.8f, pad)
            drawPx(ox, oy, px, (a.glassesRow + 0.3f), 17.9f, 0.8f, 2.8f, pad)
        }
        PetAccessory.VINYL_CAP -> {
            val cap = Color(0xFF263238.toInt())
            val brim = Color(0xFF37474F.toInt())
            val record = Color(0xFF111318.toInt())
            val label = Color(0xFFFF7043.toInt())
            drawPx(ox, oy, px, (a.crownRow + 0.3f), 6.5f, 11f, 2.5f, cap)
            drawPx(ox, oy, px, (a.crownRow + 2.2f), 5.2f, 13.8f, 1.2f, brim)
            drawPx(ox, oy, px, (a.crownRow + 0.8f), 10.6f, 2.6f, 1.5f, record)
            drawPx(ox, oy, px, (a.crownRow + 1.2f), 11.4f, 1f, 0.8f, label)
        }
        PetAccessory.CASSETTE_SCARF -> {
            val tape = Color(0xFF37474F.toInt())
            val stripe = Color(0xFF26C6DA.toInt())
            val reel = Color(0xFFFFB74D.toInt())
            drawPx(ox, oy, px, 15f, 7f, 10f, 2.2f, tape)
            drawPx(ox, oy, px, 15.5f, 7f, 10f, 0.8f, stripe)
            drawPx(ox, oy, px, 15.7f, 9f, 1.2f, 1f, reel)
            drawPx(ox, oy, px, 15.7f, 13.8f, 1.2f, 1f, reel)
            drawPx(ox, oy, px, 17f, 13f, 2.4f, 3.6f, tape)
            drawPx(ox, oy, px, 19.6f, 13f, 2.4f, 0.9f, stripe)
        }
        PetAccessory.BASS_SHADES -> {
            val frame = Color(0xFF12151C.toInt())
            val neon = lerp(Color(0xFF00E5FF.toInt()), albumAccent ?: Color(0xFFFF4081.toInt()), beat.coerceIn(0f, 1f))
            drawPx(ox, oy, px, a.glassesRow.toFloat(), (a.glassesCol - 4.2f), 4.4f, 2.6f, frame)
            drawPx(ox, oy, px, a.glassesRow.toFloat(), (a.glassesCol + 0.8f), 4.4f, 2.6f, frame)
            drawPx(ox, oy, px, (a.glassesRow + 0.8f), a.glassesCol.toFloat(), 1f, 1f, frame)
            // EQ bars inside shades
            drawPx(ox, oy, px, (a.glassesRow + 0.7f), (a.glassesCol - 3.6f), 0.9f, 1.2f, neon)
            drawPx(ox, oy, px, (a.glassesRow + 0.4f), (a.glassesCol - 2.3f), 0.9f, 1.6f, neon)
            drawPx(ox, oy, px, (a.glassesRow + 0.7f), (a.glassesCol + 1.4f), 0.9f, 1.2f, neon)
            drawPx(ox, oy, px, (a.glassesRow + 0.4f), (a.glassesCol + 2.7f), 0.9f, 1.6f, neon)
        }
        PetAccessory.TREBLE_PIN -> {
            val gold = Color(0xFFFFD54F.toInt())
            val shadow = Color(0xFFB28704.toInt())
            drawPx(ox, oy, px, 16.5f, 9f, 1.2f, 2.5f, gold)
            drawPx(ox, oy, px, 15.8f, 8.6f, 2f, 1f, gold)
            drawPx(ox, oy, px, 18.2f, 8.3f, 1.4f, 1f, shadow)
        }
    }
}

private fun DrawScope.drawSleepZzz(ox: Float, oy: Float, px: Float, phase: Float) {
    val floatY = (sin(phase) * 0.7f * px)
    val c = Color(0xFFB3D9FF.toInt()).copy(alpha = 0.85f)
    // Tiny pixel Z
    drawPx(ox, oy + floatY, px, 4f, 17f, 2.4f, 0.7f, c)
    drawPx(ox, oy + floatY, px, 4.7f, 18.2f, 0.8f, 0.7f, c)
    drawPx(ox, oy + floatY, px, 5.4f, 17.5f, 0.8f, 0.7f, c)
    drawPx(ox, oy + floatY, px, 6.1f, 17f, 2.4f, 0.7f, c)
    // Smaller Z
    val c2 = c.copy(alpha = 0.55f)
    drawPx(ox, oy - floatY * 0.6f, px, 1.5f, 19.6f, 1.8f, 0.6f, c2)
    drawPx(ox, oy - floatY * 0.6f, px, 2.1f, 20.2f, 0.7f, 0.6f, c2)
    drawPx(ox, oy - floatY * 0.6f, px, 2.7f, 19.6f, 1.8f, 0.6f, c2)
}

private fun DrawScope.drawBeatSparkles(
    ox: Float,
    oy: Float,
    px: Float,
    phase: Float,
    beat: Float,
    accent: Color
) {
    val a = (beat * 0.85f).coerceIn(0f, 0.9f)
    val c = accent.copy(alpha = a)
    val lift = sin(phase * 2f) * 0.9f * px
    drawPx(ox, oy + lift, px, 5f, 2.5f, 1.1f, 2.6f, c)
    drawPx(ox, oy + lift, px, 4.8f, 3.6f, 1.4f, 0.9f, c)
    drawPx(ox, oy - lift, px, 6.5f, 20.5f, 1.1f, 2.6f, c)
    drawPx(ox, oy - lift, px, 6.3f, 19.4f, 1.4f, 0.9f, c)
}

private fun DrawScope.drawPetScene(
    scene: PetScene,
    phase: Float,
    beat: Float,
    albumAccent: Color?
) {
    val w = size.width
    val h = size.height
    val corner = CornerRadius(24f, 24f)

    when (scene) {
        PetScene.DEFAULT -> {
            val top = (albumAccent ?: Color(0xFF4A6FA5.toInt())).copy(alpha = 0.16f)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(top, Color.Transparent)),
                size = size,
                cornerRadius = corner
            )
        }
        PetScene.MEADOW -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF5FA8D3.toInt()), Color(0xFF9AD9B8.toInt()))),
                size = size, cornerRadius = corner
            )
            drawRect(color = Color(0xFF5CB86E.toInt()), topLeft = Offset(0f, h * 0.72f), size = Size(w, h * 0.28f))
            drawCircle(color = Color(0xFFFFE57F.toInt()), radius = w * 0.09f, center = Offset(w * 0.82f, h * 0.20f))
        }
        PetScene.NIGHT_SKY -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF0E132B.toInt()), Color(0xFF282F5C.toInt()))),
                size = size, cornerRadius = corner
            )
            drawCircle(color = Color(0xFFF7F2D4.toInt()), radius = w * 0.08f, center = Offset(w * 0.80f, h * 0.22f))
            for (i in 0 until 8) {
                val sx = w * (0.10f + (i * 0.11f) % 0.82f)
                val sy = h * (0.12f + (i * 0.17f) % 0.42f)
                val tw = 0.45f + 0.45f * sin(phase + i)
                drawCircle(color = Color.White.copy(alpha = tw), radius = 2.5f, center = Offset(sx, sy))
            }
        }
        PetScene.BEACH -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFFFF9A76.toInt()), Color(0xFFFFD39B.toInt()))),
                size = size, cornerRadius = corner
            )
            drawRect(color = Color(0xFF39A0CA.toInt()), topLeft = Offset(0f, h * 0.62f), size = Size(w, h * 0.14f))
            drawRect(color = Color(0xFFF2D096.toInt()), topLeft = Offset(0f, h * 0.76f), size = Size(w, h * 0.24f))
        }
        PetScene.VINYL_LOUNGE -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF241B2F.toInt()), Color(0xFF3E2942.toInt()))),
                size = size, cornerRadius = corner
            )
            // Warm floor wood
            drawRect(color = Color(0xFF2B1C17.toInt()), topLeft = Offset(0f, h * 0.76f), size = Size(w, h * 0.24f))
            // Spinning subtle vinyl silhouette
            val vc = Offset(w * 0.20f, h * 0.30f)
            val vr = minOf(w, h) * 0.14f
            drawCircle(color = Color(0xFF141118.toInt()), radius = vr, center = vc)
            drawCircle(color = Color(0xFF423A4A.toInt()).copy(alpha = 0.45f), radius = vr * 0.72f, center = vc)
            drawCircle(color = albumAccent ?: Color(0xFFFF7043.toInt()), radius = vr * 0.32f, center = vc)
            // Warm lamp glow
            val lampAlpha = 0.18f + beat * 0.12f
            drawCircle(
                color = Color(0xFFFFC168.toInt()).copy(alpha = lampAlpha),
                radius = w * 0.30f,
                center = Offset(w * 0.85f, h * 0.18f)
            )
        }
        PetScene.LOFI_DESK -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF1C2338.toInt()), Color(0xFF393657.toInt()))),
                size = size, cornerRadius = corner
            )
            // Desk surface
            drawRect(color = Color(0xFF4A332A.toInt()), topLeft = Offset(0f, h * 0.75f), size = Size(w, h * 0.25f))
            // Window with moon
            drawRect(color = Color(0xFF101626.toInt()), topLeft = Offset(w * 0.62f, h * 0.12f), size = Size(w * 0.26f, h * 0.34f))
            drawCircle(color = Color(0xFFFFF3C4.toInt()), radius = w * 0.04f, center = Offset(w * 0.77f, h * 0.24f))
            // Warm mug steam
            val steamY = sin(phase) * 4f
            drawRect(color = Color(0xFFE0E0E0.toInt()), topLeft = Offset(w * 0.12f, h * 0.66f), size = Size(w * 0.06f, h * 0.09f))
            drawCircle(color = Color.White.copy(alpha = 0.35f), radius = 4f, center = Offset(w * 0.15f, h * 0.61f + steamY))
        }
        PetScene.MIDNIGHT_SUBWAY -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF0C1220.toInt()), Color(0xFF1F2B42.toInt()))),
                size = size, cornerRadius = corner
            )
            // Passing tunnel light streaks
            val streakShift = ((phase / (2f * PI.toFloat())) * w) % w
            for (i in 0 until 4) {
                val sx = (streakShift + i * w * 0.30f) % (w + 40f) - 20f
                drawRect(
                    color = Color(0xFF70B8FF.toInt()).copy(alpha = 0.28f),
                    topLeft = Offset(sx, h * (0.20f + (i % 2) * 0.14f)),
                    size = Size(w * 0.18f, 3f)
                )
            }
            drawRect(color = Color(0xFF171E2E.toInt()), topLeft = Offset(0f, h * 0.76f), size = Size(w, h * 0.24f))
        }
        PetScene.ROOFTOP_CONCERT -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF161330.toInt()), Color(0xFF42234F.toInt()))),
                size = size, cornerRadius = corner
            )
            // Skyline blocks
            val blocks = listOf(0.05f to 0.35f, 0.20f to 0.28f, 0.38f to 0.40f, 0.62f to 0.30f, 0.80f to 0.36f)
            blocks.forEach { (bx, bh) ->
                drawRect(
                    color = Color(0xFF141122.toInt()),
                    topLeft = Offset(w * bx, h * (0.76f - bh * 0.5f)),
                    size = Size(w * 0.14f, h * bh)
                )
            }
            // String lights
            for (i in 0..7) {
                val lx = w * (0.08f + i * 0.12f)
                val ly = h * (0.14f + sin(i * 0.8f) * 0.03f)
                val glow = 0.65f + beat * 0.35f
                drawCircle(color = Color(0xFFFFD87A.toInt()).copy(alpha = glow), radius = 4f, center = Offset(lx, ly))
            }
            drawRect(color = Color(0xFF231D2E.toInt()), topLeft = Offset(0f, h * 0.76f), size = Size(w, h * 0.24f))
        }
        PetScene.NEON_STAGE -> {
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0xFF100824.toInt()), Color(0xFF28124D.toInt()))),
                size = size, cornerRadius = corner
            )
            val eqColor = albumAccent ?: Color(0xFF00E5FF.toInt())
            val bars = 12
            val barW = w / (bars * 1.4f)
            for (i in 0 until bars) {
                val wave = 0.25f + 0.45f * kotlin.math.abs(sin(phase * 1.5f + i * 0.65f))
                val barH = h * (0.12f + wave * 0.26f + beat * 0.22f)
                val bx = w * 0.06f + i * (barW * 1.32f)
                drawRect(
                    color = eqColor.copy(alpha = 0.28f + beat * 0.25f),
                    topLeft = Offset(bx, h * 0.78f - barH),
                    size = Size(barW, barH)
                )
            }
            drawRect(color = Color(0xFF120B26.toInt()), topLeft = Offset(0f, h * 0.78f), size = Size(w, h * 0.22f))
        }
    }
}
