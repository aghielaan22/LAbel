package com.aghielaan22.label.pet

/**
 * 24x24 layered pixel-art sprite engine for LAbel Pet (zero image assets).
 *
 * Each sprite is composed of 7 independent layers so parts can animate separately:
 *   tail -> body -> paws -> ears -> head -> eyes -> mouth
 *
 * Legend:
 *  '.' transparent
 *  'B' body (primary color)
 *  'D' dark shade (patches, outlines, shadows, horns)
 *  'L' light highlight (belly, muzzle, inner ear, visor)
 *  'S' secondary marking (tiger stripes, fox tail tip, penguin beak/feet, accents)
 *  'E' dark ink (eyes, mouth)
 *  'P' blush / pink nose / inner ear accent
 *  'T' teardrop / sleep Z accent
 *  'W' white glint / eye sparkle
 */
internal object ListenPetSprites {
    const val GRID_SIZE = 24

    data class LayeredSprite(
        val tail: List<String>,
        val body: List<String>,
        val paws: List<String>,
        val ears: List<String>,
        val head: List<String>,
        val eyes: List<String>,
        val mouth: List<String>
    ) {
        /** Flattens all layers into a single 24x24 grid (bottom-to-top). */
        fun flatten(): List<String> {
            val out = Array(GRID_SIZE) { CharArray(GRID_SIZE) { '.' } }
            val layers = listOf(tail, body, paws, ears, head, eyes, mouth)
            for (layer in layers) {
                for (r in 0 until GRID_SIZE) {
                    val row = layer[r]
                    for (c in 0 until GRID_SIZE) {
                        val ch = row[c]
                        if (ch != '.') out[r][c] = ch
                    }
                }
            }
            return out.map { String(it) }
        }
    }

    data class SpeciesPalette(
        val body: Int,
        val dark: Int,
        val light: Int,
        val stripe: Int,
        val blush: Int
    )

    data class AccessoryAnchors(
        val bowRow: Int,
        val bowCol: Int,
        val glassesRow: Int,
        val glassesCol: Int,
        val crownRow: Int,
        val crownCol: Int
    )

    fun naturalPalette(species: PetSpecies): SpeciesPalette = when (species) {
        PetSpecies.CAT -> SpeciesPalette(
            body = 0xFFE8A86B.toInt(),
            dark = 0xFFB06D3B.toInt(),
            light = 0xFFFFE9CF.toInt(),
            stripe = 0xFF8C4F27.toInt(),
            blush = 0xFFFF98A8.toInt()
        )
        PetSpecies.BLOB -> SpeciesPalette(
            body = 0xFF69DFC4.toInt(),
            dark = 0xFF399E89.toInt(),
            light = 0xFFD9FFF5.toInt(),
            stripe = 0xFF4EC2AA.toInt(),
            blush = 0xFFFFA5BA.toInt()
        )
        PetSpecies.DRAGON -> SpeciesPalette(
            body = 0xFF5DC47A.toInt(),
            dark = 0xFF2E7D4A.toInt(),
            light = 0xFFEAF7BE.toInt(),
            stripe = 0xFFFFB74D.toInt(),
            blush = 0xFFFF8F9B.toInt()
        )
        PetSpecies.GHOST -> SpeciesPalette(
            body = 0xFFEDEFF7.toInt(),
            dark = 0xFF9EA6C4.toInt(),
            light = 0xFFFFFFFF.toInt(),
            stripe = 0xFFBAC4E6.toInt(),
            blush = 0xFFFFA9C3.toInt()
        )
        PetSpecies.ROBOT -> SpeciesPalette(
            body = 0xFF90A4AE.toInt(),
            dark = 0xFF455A64.toInt(),
            light = 0xFFCFD8DC.toInt(),
            stripe = 0xFF4FC3F7.toInt(),
            blush = 0xFFFFAB91.toInt()
        )
        PetSpecies.DOG -> SpeciesPalette(
            body = 0xFFD69F63.toInt(),
            dark = 0xFF7D5029.toInt(),
            light = 0xFFFFE9C8.toInt(),
            stripe = 0xFF9B683A.toInt(),
            blush = 0xFFFF99A4.toInt()
        )
        PetSpecies.TIGER -> SpeciesPalette(
            body = 0xFFF29438.toInt(),
            dark = 0xFF2D221B.toInt(),
            light = 0xFFFFE8CE.toInt(),
            stripe = 0xFF231914.toInt(),
            blush = 0xFFFF8E9E.toInt()
        )
        PetSpecies.PANDA -> SpeciesPalette(
            body = 0xFFF4F5F7.toInt(),
            dark = 0xFF252830.toInt(),
            light = 0xFFFFFFFF.toInt(),
            stripe = 0xFF20232A.toInt(),
            blush = 0xFFFFA4B5.toInt()
        )
        PetSpecies.BUNNY -> SpeciesPalette(
            body = 0xFFE2DDD9.toInt(),
            dark = 0xFF9C938D.toInt(),
            light = 0xFFFFFAF5.toInt(),
            stripe = 0xFFF5B6C6.toInt(),
            blush = 0xFFFFA8BB.toInt()
        )
        PetSpecies.FOX -> SpeciesPalette(
            body = 0xFFEB7532.toInt(),
            dark = 0xFF5A2D1A.toInt(),
            light = 0xFFFFF1E0.toInt(),
            stripe = 0xFFFFFFFF.toInt(),
            blush = 0xFFFF9E9E.toInt()
        )
        PetSpecies.PENGUIN -> SpeciesPalette(
            body = 0xFF2B3544.toInt(),
            dark = 0xFF171D26.toInt(),
            light = 0xFFF5F8FC.toInt(),
            stripe = 0xFFFFA726.toInt(),
            blush = 0xFFFF9EAF.toInt()
        )
    }

    /** Pixel-aligned accessory coordinates on the 24x24 grid per species. */
    fun accessoryAnchors(species: PetSpecies): AccessoryAnchors = when (species) {
        PetSpecies.CAT -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 2, crownCol = 9)
        PetSpecies.BLOB -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 11, glassesCol = 7, crownRow = 3, crownCol = 9)
        PetSpecies.DRAGON -> AccessoryAnchors(bowRow = 4, bowCol = 14, glassesRow = 9, glassesCol = 7, crownRow = 1, crownCol = 9)
        PetSpecies.GHOST -> AccessoryAnchors(bowRow = 4, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 1, crownCol = 9)
        PetSpecies.ROBOT -> AccessoryAnchors(bowRow = 4, bowCol = 14, glassesRow = 9, glassesCol = 7, crownRow = 1, crownCol = 9)
        PetSpecies.DOG -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 2, crownCol = 9)
        PetSpecies.TIGER -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 2, crownCol = 9)
        PetSpecies.PANDA -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 2, crownCol = 9)
        PetSpecies.BUNNY -> AccessoryAnchors(bowRow = 6, bowCol = 13, glassesRow = 11, glassesCol = 7, crownRow = 3, crownCol = 9)
        PetSpecies.FOX -> AccessoryAnchors(bowRow = 5, bowCol = 14, glassesRow = 10, glassesCol = 7, crownRow = 2, crownCol = 9)
        PetSpecies.PENGUIN -> AccessoryAnchors(bowRow = 4, bowCol = 14, glassesRow = 9, glassesCol = 7, crownRow = 1, crownCol = 9)
    }

    /** Convenience flattened 24x24 grid for widget rendering and tests. */
    fun grid(
        species: PetSpecies,
        mood: PetMood,
        breatheUp: Boolean = false,
        isBlinking: Boolean = false
    ): List<String> = layered(
        species = species,
        mood = mood,
        isBlinking = isBlinking,
        happyEyesClosed = false,
        mouthOpenYawn = false,
        lookShiftX = 0
    ).flatten()

    fun layered(
        species: PetSpecies,
        mood: PetMood,
        isBlinking: Boolean = false,
        happyEyesClosed: Boolean = false,
        mouthOpenYawn: Boolean = false,
        lookShiftX: Int = 0
    ): LayeredSprite {
        val tail = GridCanvas()
        val body = GridCanvas()
        val paws = GridCanvas()
        val ears = GridCanvas()
        val head = GridCanvas()
        val eyes = GridCanvas()
        val mouth = GridCanvas()

        when (species) {
            PetSpecies.CAT -> buildCat(tail, body, paws, ears, head)
            PetSpecies.BLOB -> buildBlob(tail, body, paws, ears, head)
            PetSpecies.DRAGON -> buildDragon(tail, body, paws, ears, head)
            PetSpecies.GHOST -> buildGhost(tail, body, paws, ears, head)
            PetSpecies.ROBOT -> buildRobot(tail, body, paws, ears, head)
            PetSpecies.DOG -> buildDog(tail, body, paws, ears, head)
            PetSpecies.TIGER -> buildTiger(tail, body, paws, ears, head)
            PetSpecies.PANDA -> buildPanda(tail, body, paws, ears, head)
            PetSpecies.BUNNY -> buildBunny(tail, body, paws, ears, head)
            PetSpecies.FOX -> buildFox(tail, body, paws, ears, head)
            PetSpecies.PENGUIN -> buildPenguin(tail, body, paws, ears, head)
        }

        val eyeRow = when (species) {
            PetSpecies.BLOB, PetSpecies.BUNNY -> 11
            PetSpecies.DRAGON, PetSpecies.ROBOT, PetSpecies.PENGUIN -> 9
            else -> 10
        }
        val leftCol = 8
        val rightCol = 15
        val shift = lookShiftX.coerceIn(-1, 1)

        buildFace(
            eyes = eyes,
            mouth = mouth,
            species = species,
            mood = mood,
            eyeRow = eyeRow,
            leftCol = leftCol,
            rightCol = rightCol,
            isBlinking = isBlinking,
            happyEyesClosed = happyEyesClosed,
            mouthOpenYawn = mouthOpenYawn,
            lookShiftX = shift
        )

        return LayeredSprite(
            tail = tail.build(),
            body = body.build(),
            paws = paws.build(),
            ears = ears.build(),
            head = head.build(),
            eyes = eyes.build(),
            mouth = mouth.build()
        )
    }

    private fun buildFace(
        eyes: GridCanvas,
        mouth: GridCanvas,
        species: PetSpecies,
        mood: PetMood,
        eyeRow: Int,
        leftCol: Int,
        rightCol: Int,
        isBlinking: Boolean,
        happyEyesClosed: Boolean,
        mouthOpenYawn: Boolean,
        lookShiftX: Int
    ) {
        // Panda dark eye patches
        if (species == PetSpecies.PANDA) {
            eyes.fillRect(eyeRow - 1, leftCol - 1, eyeRow + 1, leftCol + 1, 'D')
            eyes.fillRect(eyeRow - 1, rightCol - 1, eyeRow + 1, rightCol + 1, 'D')
        }

        when {
            mood == PetMood.ASLEEP -> {
                eyes.hLine(eyeRow, leftCol - 1, leftCol + 1, 'E')
                eyes.hLine(eyeRow, rightCol - 1, rightCol + 1, 'E')
                if (mouthOpenYawn) {
                    mouth.fillRect(eyeRow + 2, 11, eyeRow + 4, 12, 'E')
                    mouth.set(eyeRow + 3, 11, 'P')
                } else {
                    mouth.hLine(eyeRow + 2, 11, 12, 'E')
                }
            }

            happyEyesClosed -> {
                // Happy ^ ^ eyes during pat/cuddle/high five
                eyes.set(eyeRow, leftCol - 1, 'E')
                eyes.set(eyeRow - 1, leftCol, 'E')
                eyes.set(eyeRow, leftCol + 1, 'E')
                eyes.set(eyeRow, rightCol - 1, 'E')
                eyes.set(eyeRow - 1, rightCol, 'E')
                eyes.set(eyeRow, rightCol + 1, 'E')
                eyes.set(eyeRow + 1, leftCol - 2, 'P')
                eyes.set(eyeRow + 1, rightCol + 2, 'P')
                drawHappyMouth(mouth, eyeRow, species)
            }

            isBlinking -> {
                eyes.hLine(eyeRow, leftCol - 1, leftCol + 1, 'E')
                eyes.hLine(eyeRow, rightCol - 1, rightCol + 1, 'E')
                when (mood) {
                    PetMood.HAPPY -> {
                        eyes.set(eyeRow + 1, leftCol - 2, 'P')
                        eyes.set(eyeRow + 1, rightCol + 2, 'P')
                        drawHappyMouth(mouth, eyeRow, species)
                    }
                    PetMood.OKAY -> drawOkayMouth(mouth, eyeRow, species)
                    PetMood.SAD -> {
                        eyes.set(eyeRow + 1, rightCol + 1, 'T')
                        drawSadMouth(mouth, eyeRow, species)
                    }
                    PetMood.ASLEEP -> Unit
                }
            }

            mouthOpenYawn -> {
                eyes.hLine(eyeRow, leftCol - 1, leftCol + 1, 'E')
                eyes.hLine(eyeRow, rightCol - 1, rightCol + 1, 'E')
                mouth.fillRect(eyeRow + 2, 10, eyeRow + 4, 13, 'E')
                mouth.fillRect(eyeRow + 3, 11, eyeRow + 3, 12, 'P')
            }

            mood == PetMood.HAPPY -> {
                drawOpenEye(eyes, eyeRow, leftCol + lookShiftX, species)
                drawOpenEye(eyes, eyeRow, rightCol + lookShiftX, species)
                eyes.set(eyeRow + 1, leftCol - 2, 'P')
                eyes.set(eyeRow + 1, rightCol + 2, 'P')
                drawHappyMouth(mouth, eyeRow, species)
            }

            mood == PetMood.OKAY -> {
                drawOpenEye(eyes, eyeRow, leftCol + lookShiftX, species, sparkle = false)
                drawOpenEye(eyes, eyeRow, rightCol + lookShiftX, species, sparkle = false)
                drawOkayMouth(mouth, eyeRow, species)
            }

            mood == PetMood.SAD -> {
                eyes.fillRect(eyeRow, leftCol + lookShiftX, eyeRow + 1, leftCol + lookShiftX, 'E')
                eyes.fillRect(eyeRow, rightCol + lookShiftX, eyeRow + 1, rightCol + lookShiftX, 'E')
                eyes.set(eyeRow - 1, leftCol - 1, 'E')
                eyes.set(eyeRow - 1, rightCol + 1, 'E')
                eyes.set(eyeRow + 2, rightCol + 1, 'T')
                drawSadMouth(mouth, eyeRow, species)
            }
        }
    }

    private fun drawOpenEye(eyes: GridCanvas, row: Int, col: Int, species: PetSpecies, sparkle: Boolean = true) {
        val eyeColor = if (species == PetSpecies.ROBOT) 'S' else 'E'
        eyes.set(row, col, eyeColor)
        eyes.set(row - 1, col, if (sparkle) 'W' else eyeColor)
        if (species == PetSpecies.BUNNY || species == PetSpecies.PANDA || species == PetSpecies.DOG) {
            eyes.set(row, col + 1, eyeColor)
        }
    }

    private fun drawHappyMouth(mouth: GridCanvas, eyeRow: Int, species: PetSpecies) {
        if (species == PetSpecies.PENGUIN) {
            mouth.fillRect(eyeRow + 1, 11, eyeRow + 2, 12, 'S')
            mouth.set(eyeRow + 2, 10, 'S')
            mouth.set(eyeRow + 2, 13, 'S')
            return
        }
        mouth.set(eyeRow + 2, 10, 'E')
        mouth.hLine(eyeRow + 3, 11, 12, 'E')
        mouth.set(eyeRow + 2, 13, 'E')
        if (species == PetSpecies.CAT || species == PetSpecies.FOX || species == PetSpecies.TIGER || species == PetSpecies.BUNNY) {
            mouth.set(eyeRow + 1, 11, 'P')
            mouth.set(eyeRow + 1, 12, 'P')
        }
    }

    private fun drawOkayMouth(mouth: GridCanvas, eyeRow: Int, species: PetSpecies) {
        if (species == PetSpecies.PENGUIN) {
            mouth.fillRect(eyeRow + 1, 11, eyeRow + 2, 12, 'S')
            return
        }
        mouth.hLine(eyeRow + 2, 10, 13, 'E')
    }

    private fun drawSadMouth(mouth: GridCanvas, eyeRow: Int, species: PetSpecies) {
        if (species == PetSpecies.PENGUIN) {
            mouth.fillRect(eyeRow + 1, 11, eyeRow + 2, 12, 'S')
            mouth.set(eyeRow + 3, 10, 'E')
            mouth.set(eyeRow + 3, 13, 'E')
            return
        }
        mouth.hLine(eyeRow + 2, 11, 12, 'E')
        mouth.set(eyeRow + 3, 10, 'E')
        mouth.set(eyeRow + 3, 13, 'E')
    }

    // ---- Species builders (24x24 layered) ----

    private fun buildCat(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Pointy ears
        ears.fillRect(4, 6, 7, 8, 'D')
        ears.set(4, 7, 'D')
        ears.fillRect(5, 7, 6, 7, 'P')
        ears.fillRect(4, 15, 7, 17, 'D')
        ears.fillRect(5, 16, 6, 16, 'P')
        // Round head
        head.fillRoundedRect(6, 5, 13, 18, 'B')
        head.fillRect(10, 8, 12, 15, 'L') // soft cheeks/muzzle
        head.hLine(7, 10, 13, 'S') // forehead tabby mark
        // Torso
        body.fillRoundedRect(13, 7, 19, 16, 'B')
        body.fillRect(14, 9, 18, 14, 'L')
        // Paws
        paws.fillRect(19, 7, 21, 9, 'D')
        paws.fillRect(19, 14, 21, 16, 'D')
        paws.hLine(21, 7, 9, 'L')
        paws.hLine(21, 14, 16, 'L')
        // Curled tail
        tail.fillRect(15, 17, 18, 19, 'B')
        tail.fillRect(12, 19, 16, 20, 'D')
        tail.set(11, 20, 'S')
    }

    private fun buildBlob(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Little top sprout
        ears.set(5, 11, 'D')
        ears.set(5, 12, 'D')
        ears.set(4, 12, 'L')
        // Squishy dome head/body
        head.fillRoundedRect(6, 5, 15, 18, 'B')
        head.fillRect(8, 7, 10, 9, 'W') // glossy shine
        body.fillRoundedRect(13, 4, 20, 19, 'B')
        body.fillRect(16, 6, 19, 17, 'L')
        // Tiny stub feet
        paws.hLine(21, 7, 9, 'D')
        paws.hLine(21, 14, 16, 'D')
        // Soft puff behind
        tail.fillRect(16, 19, 18, 20, 'L')
    }

    private fun buildDragon(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Horns & wings
        ears.fillRect(3, 6, 5, 7, 'S')
        ears.fillRect(3, 16, 5, 17, 'S')
        ears.fillRect(12, 3, 16, 5, 'D')
        ears.fillRect(13, 4, 15, 4, 'S')
        ears.fillRect(12, 18, 16, 20, 'D')
        ears.fillRect(13, 19, 15, 19, 'S')
        // Head
        head.fillRoundedRect(5, 5, 12, 18, 'B')
        head.fillRect(9, 8, 11, 15, 'L')
        // Body
        body.fillRoundedRect(12, 7, 19, 16, 'B')
        body.fillRect(13, 9, 18, 14, 'L')
        body.set(14, 11, 'S'); body.set(16, 11, 'S'); body.set(18, 11, 'S')
        // Claws
        paws.fillRect(19, 7, 21, 9, 'D')
        paws.fillRect(19, 14, 21, 16, 'D')
        paws.set(21, 7, 'W'); paws.set(21, 9, 'W')
        paws.set(21, 14, 'W'); paws.set(21, 16, 'W')
        // Spiky tail
        tail.fillRect(16, 17, 19, 20, 'B')
        tail.set(15, 20, 'S')
        tail.set(14, 21, 'S')
    }

    private fun buildGhost(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Soft top curl
        ears.fillRect(4, 10, 5, 13, 'L')
        // Floating sheet head & body
        head.fillRoundedRect(5, 5, 13, 18, 'B')
        head.fillRect(7, 7, 11, 16, 'L')
        body.fillRect(12, 5, 19, 18, 'B')
        // Wavy bottom hem (paws layer floats gently)
        paws.fillRect(19, 5, 20, 7, 'B')
        paws.fillRect(19, 10, 21, 13, 'B')
        paws.fillRect(19, 16, 20, 18, 'B')
        paws.hLine(20, 6, 6, 'D')
        paws.hLine(21, 11, 12, 'D')
        // Trailing wisp
        tail.set(15, 19, 'L')
        tail.set(16, 20, 'D')
    }

    private fun buildRobot(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Antenna & side bolts
        ears.vLine(3, 11, 5, 'D')
        ears.set(2, 11, 'S')
        ears.fillRect(8, 3, 10, 4, 'D')
        ears.fillRect(8, 19, 10, 20, 'D')
        // Boxy head with visor
        head.fillRect(5, 5, 12, 18, 'B')
        head.fillRect(7, 6, 11, 17, 'L')
        head.hLine(5, 5, 18, 'D')
        // Chassis body
        body.fillRect(13, 6, 19, 17, 'B')
        body.fillRect(14, 8, 18, 15, 'D')
        body.fillRect(15, 10, 16, 13, 'S') // status light bar
        // Tracks/feet
        paws.fillRect(20, 6, 21, 9, 'D')
        paws.fillRect(20, 14, 21, 17, 'D')
        // Power plug tail
        tail.hLine(16, 18, 20, 'D')
        tail.fillRect(15, 20, 17, 21, 'S')
    }

    private fun buildDog(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Floppy ears
        ears.fillRoundedRect(6, 3, 12, 5, 'D')
        ears.fillRoundedRect(6, 18, 12, 20, 'D')
        // Head & snout
        head.fillRoundedRect(6, 5, 13, 18, 'B')
        head.fillRoundedRect(10, 8, 13, 15, 'L')
        head.fillRect(10, 11, 10, 12, 'E') // button nose
        // Body
        body.fillRoundedRect(13, 7, 19, 16, 'B')
        body.fillRect(14, 9, 18, 14, 'L')
        // Paws
        paws.fillRect(19, 7, 21, 9, 'L')
        paws.fillRect(19, 14, 21, 16, 'L')
        paws.hLine(21, 7, 9, 'D')
        paws.hLine(21, 14, 16, 'D')
        // Wagging tail
        tail.fillRect(14, 17, 17, 19, 'B')
        tail.fillRect(11, 18, 14, 20, 'D')
        tail.set(10, 20, 'L')
    }

    private fun buildTiger(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Rounded tiger ears
        ears.fillRoundedRect(4, 5, 7, 8, 'B')
        ears.set(5, 6, 'D'); ears.set(5, 7, 'P')
        ears.fillRoundedRect(4, 15, 7, 18, 'B')
        ears.set(5, 17, 'D'); ears.set(5, 16, 'P')
        // Head with dark stripes
        head.fillRoundedRect(6, 5, 13, 18, 'B')
        head.fillRect(10, 8, 13, 15, 'L')
        // Iconic forehead & cheek stripes
        head.vLine(7, 11, 8, 'S'); head.vLine(7, 12, 8, 'S')
        head.hLine(7, 9, 14, 'S')
        head.hLine(9, 5, 6, 'S'); head.hLine(11, 5, 6, 'S')
        head.hLine(9, 17, 18, 'S'); head.hLine(11, 17, 18, 'S')
        // Striped body
        body.fillRoundedRect(13, 7, 19, 16, 'B')
        body.fillRect(14, 9, 18, 14, 'L')
        body.hLine(15, 7, 8, 'S'); body.hLine(17, 7, 8, 'S')
        body.hLine(15, 15, 16, 'S'); body.hLine(17, 15, 16, 'S')
        // Paws
        paws.fillRect(19, 7, 21, 9, 'L')
        paws.fillRect(19, 14, 21, 16, 'L')
        paws.hLine(21, 7, 9, 'D'); paws.hLine(21, 14, 16, 'D')
        // Striped tail
        tail.fillRect(15, 17, 18, 19, 'B')
        tail.fillRect(12, 19, 15, 20, 'S')
        tail.set(11, 20, 'B')
        tail.set(10, 20, 'S')
    }

    private fun buildPanda(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Round black ears
        ears.fillRoundedRect(4, 5, 7, 8, 'D')
        ears.fillRoundedRect(4, 15, 7, 18, 'D')
        // White fluffy head
        head.fillRoundedRect(6, 5, 13, 18, 'B')
        head.fillRect(9, 8, 13, 15, 'L')
        // White belly + black shoulder band
        body.fillRoundedRect(13, 7, 19, 16, 'D')
        body.fillRoundedRect(14, 9, 18, 14, 'B')
        // Black paws
        paws.fillRect(19, 6, 21, 9, 'D')
        paws.fillRect(19, 14, 21, 17, 'D')
        // Tiny puff tail
        tail.fillRect(16, 17, 18, 18, 'D')
    }

    private fun buildBunny(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Tall floppy bunny ears
        ears.fillRect(1, 7, 7, 9, 'B')
        ears.fillRect(2, 8, 6, 8, 'S') // pink inner ear
        ears.fillRect(1, 14, 7, 16, 'B')
        ears.fillRect(2, 15, 6, 15, 'S')
        // Round soft head
        head.fillRoundedRect(7, 6, 14, 17, 'B')
        head.fillRect(11, 9, 13, 14, 'L')
        // Plump body
        body.fillRoundedRect(14, 7, 20, 16, 'B')
        body.fillRect(15, 9, 19, 14, 'L')
        // Big bouncy feet
        paws.fillRect(20, 6, 21, 9, 'L')
        paws.fillRect(20, 14, 21, 17, 'L')
        // Cotton tail
        tail.fillRoundedRect(16, 17, 19, 19, 'L')
    }

    private fun buildFox(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Tall pointed ears with dark tips
        ears.fillRect(3, 5, 7, 8, 'B')
        ears.hLine(3, 5, 6, 'D')
        ears.fillRect(5, 6, 6, 7, 'L')
        ears.fillRect(3, 15, 7, 18, 'B')
        ears.hLine(3, 17, 18, 'D')
        ears.fillRect(5, 16, 6, 17, 'L')
        // Cheeky fox face (white lower cheeks)
        head.fillRoundedRect(6, 5, 13, 18, 'B')
        head.fillRect(10, 5, 13, 18, 'L')
        head.fillRect(10, 10, 11, 13, 'B')
        // Body
        body.fillRoundedRect(13, 7, 19, 16, 'B')
        body.fillRect(14, 9, 18, 14, 'L')
        // Dark fox socks/paws
        paws.fillRect(19, 7, 21, 9, 'D')
        paws.fillRect(19, 14, 21, 16, 'D')
        // Big fluffy tail with white tip
        tail.fillRect(14, 17, 19, 20, 'B')
        tail.fillRect(12, 19, 15, 22, 'B')
        tail.fillRect(11, 20, 13, 22, 'S') // white tip
    }

    private fun buildPenguin(tail: GridCanvas, body: GridCanvas, paws: GridCanvas, ears: GridCanvas, head: GridCanvas) {
        // Side flippers on ears layer so they flap gently
        ears.fillRect(13, 4, 17, 6, 'D')
        ears.fillRect(13, 17, 17, 19, 'D')
        // Round dark head with white face heart
        head.fillRoundedRect(5, 6, 12, 17, 'B')
        head.fillRoundedRect(7, 7, 11, 16, 'L')
        head.set(7, 11, 'B'); head.set(7, 12, 'B')
        // Plump belly body
        body.fillRoundedRect(12, 6, 19, 17, 'B')
        body.fillRoundedRect(12, 8, 18, 15, 'L')
        // Orange webbed feet
        paws.fillRect(20, 7, 21, 10, 'S')
        paws.fillRect(20, 13, 21, 16, 'S')
        // Cute short tail
        tail.fillRect(17, 18, 19, 19, 'D')
    }

    /** Minimal helper to paint crisp 24x24 grids without manual string-counting errors. */
    private class GridCanvas {
        private val grid = Array(GRID_SIZE) { CharArray(GRID_SIZE) { '.' } }

        fun set(r: Int, c: Int, ch: Char) {
            if (r in 0 until GRID_SIZE && c in 0 until GRID_SIZE) {
                grid[r][c] = ch
            }
        }

        fun hLine(r: Int, c1: Int, c2: Int, ch: Char) {
            for (c in c1..c2) set(r, c, ch)
        }

        fun vLine(r1: Int, c: Int, r2: Int, ch: Char) {
            for (r in r1..r2) set(r, c, ch)
        }

        fun fillRect(r1: Int, c1: Int, r2: Int, c2: Int, ch: Char) {
            for (r in r1..r2) {
                for (c in c1..c2) {
                    set(r, c, ch)
                }
            }
        }

        fun fillRoundedRect(r1: Int, c1: Int, r2: Int, c2: Int, ch: Char) {
            for (r in r1..r2) {
                for (c in c1..c2) {
                    val isCorner = (r == r1 || r == r2) && (c == c1 || c == c2)
                    if (!isCorner) set(r, c, ch)
                }
            }
        }

        fun build(): List<String> = grid.map { String(it) }
    }
}
