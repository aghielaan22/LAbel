package com.aghielaan22.label.pet

enum class PetSpecies(val displayName: String, val tagline: String) {
    CAT("Cat", "Purrs on every chorus"),
    BLOB("Blob", "Bounces to the bassline"),
    DRAGON("Dragon", "Guards your late-night queue"),
    GHOST("Ghost", "Floats through ambient tracks"),
    ROBOT("Robot", "Syncs cleanly to the BPM"),
    DOG("Dog", "Always hyped for your favorites"),
    TIGER("Tiger", "Fierce groove energy"),
    PANDA("Panda", "Chill lo-fi specialist"),
    BUNNY("Bunny", "Quick ears for crisp beats"),
    FOX("Fox", "Finds hidden gems"),
    PENGUIN("Penguin", "Waddles through playlists")
}

enum class PetMood(val label: String) {
    HAPPY("Vibing"),
    OKAY("Chill"),
    SAD("Quiet"),
    ASLEEP("Napping")
}

enum class EvolutionStage(
    val title: String,
    val minListens: Int,
    val minStreak: Int,
    val crestLabel: String
) {
    HATCHLING("Hatchling", 0, 0, "I"),
    SPROUT("Sprout", 10, 2, "II"),
    COMPANION("Companion", 35, 5, "III"),
    VIRTUOSO("Virtuoso", 90, 12, "IV"),
    LEGEND("Legend", 200, 25, "V")
}

enum class PetColorMode(val label: String) {
    NATURAL("Natural"),
    ALBUM_ART("Album Art"),
    OCEAN("Ocean"),
    MINT("Mint"),
    SUNSET("Sunset"),
    BERRY("Berry"),
    LAVENDER("Lavender"),
    NOIR("Noir")
}

enum class PetAccessory(val label: String) {
    NONE("None"),
    BOW("Ribbon Bow"),
    GLASSES("Classic Specs"),
    CROWN("Gold Crown"),
    SCARF("Cozy Scarf"),
    HALO("Halo"),
    HEADPHONES("Studio Headphones"),
    VINYL_CAP("Vinyl Cap"),
    CASSETTE_SCARF("Cassette Scarf"),
    BASS_SHADES("Bass Shades"),
    TREBLE_PIN("Gold Treble Pin")
}

enum class PetScene(val label: String) {
    DEFAULT("Glass Default"),
    MEADOW("Meadow"),
    NIGHT_SKY("Night Sky"),
    BEACH("Beach"),
    VINYL_LOUNGE("Vinyl Lounge"),
    ROOFTOP_CONCERT("Rooftop Concert"),
    LOFI_DESK("Lo-Fi Desk"),
    MIDNIGHT_SUBWAY("Midnight Subway"),
    NEON_STAGE("Neon Stage")
}

enum class ItemRarity(val label: String) {
    COMMON("Common"),
    RARE("Rare"),
    EPIC("Epic"),
    LEGENDARY("Legendary")
}

enum class ShopCategory(val label: String) {
    ACCESSORY("Accessories"),
    SCENE("Scenes"),
    COLOR("Palettes")
}

enum class PetTouchZone {
    HEAD,
    BELLY,
    FEET
}

enum class PetGesture {
    HEAD_PAT,
    BELLY_TICKLE,
    FOOT_BOOP,
    DOUBLE_TAP,
    CUDDLE,
    RUB
}

enum class PetQuestKind {
    COUNTED_LISTENS,
    LISTEN_MINUTES,
    LIKED_OR_PET
}

data class PetShopItem(
    val id: String,
    val name: String,
    val description: String,
    val cost: Int,
    val rarity: ItemRarity,
    val category: ShopCategory,
    val accessory: PetAccessory? = null,
    val scene: PetScene? = null,
    val colorMode: PetColorMode? = null
)

data class PetQuest(
    val id: String,
    val title: String,
    val kind: PetQuestKind,
    val target: Int,
    val progress: Int = 0,
    val rewardCoins: Int,
    val rewardXp: Int,
    val claimed: Boolean = false
) {
    val isComplete: Boolean get() = progress >= target
}

data class PetDaySummary(
    val dayKey: String,
    val listens: Int = 0,
    val listenMinutes: Int = 0,
    val likes: Int = 0
)

data class PetSettings(
    val beatReactive: Boolean = true,
    val albumArtColors: Boolean = true,
    val animationsEnabled: Boolean = true,
    val sleepNapEnabled: Boolean = true
)

data class PetState(
    val name: String = "Melo",
    val species: PetSpecies = PetSpecies.CAT,
    val onboarded: Boolean = false,
    val level: Int = 1,
    val xp: Int = 0,
    val coins: Int = 60,
    val moodScore: Int = 78,
    val energyScore: Int = 85,
    val totalListens: Int = 0,
    val totalListenMs: Long = 0L,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val highestStage: EvolutionStage = EvolutionStage.HATCHLING,
    val lastDayKey: String = "",
    val lastActiveDayKey: String = "",
    val dailyListens: Int = 0,
    val dailyListenMsRemainder: Long = 0L,
    val dailyListenMinutesAwarded: Int = 0,
    val dailyLikesAwarded: Int = 0,
    val dailyTaps: Int = 0,
    val lastTapAtMs: Long = 0L,
    val lastTreatDayKey: String = "",
    val seenArtistsToday: Set<String> = emptySet(),
    val colorMode: PetColorMode = PetColorMode.NATURAL,
    val equippedAccessory: PetAccessory = PetAccessory.NONE,
    val equippedScene: PetScene = PetScene.VINYL_LOUNGE,
    val ownedItems: Set<String> = setOf("acc_none", "scene_default", "scene_vinyl_lounge", "color_natural", "color_album_art"),
    val quests: List<PetQuest> = emptyList(),
    val history: List<PetDaySummary> = emptyList(),
    val settings: PetSettings = PetSettings()
)

data class PetEventResult(
    val state: PetState,
    val message: String? = null,
    val coinsEarned: Int = 0,
    val xpEarned: Int = 0,
    val leveledUp: Boolean = false,
    val evolved: Boolean = false
)

object ListenPetCatalog {
    val items: List<PetShopItem> = listOf(
        // Accessories (ported + music-themed)
        PetShopItem("acc_none", "None", "Bare and cozy", 0, ItemRarity.COMMON, ShopCategory.ACCESSORY, accessory = PetAccessory.NONE),
        PetShopItem("acc_bow", "Ribbon Bow", "Classic pixel bow", 40, ItemRarity.COMMON, ShopCategory.ACCESSORY, accessory = PetAccessory.BOW),
        PetShopItem("acc_glasses", "Classic Specs", "Smart studio glasses", 55, ItemRarity.COMMON, ShopCategory.ACCESSORY, accessory = PetAccessory.GLASSES),
        PetShopItem("acc_scarf", "Cozy Scarf", "Warm knit scarf", 65, ItemRarity.COMMON, ShopCategory.ACCESSORY, accessory = PetAccessory.SCARF),
        PetShopItem("acc_headphones", "Studio Headphones", "Over-ear monitoring cans", 90, ItemRarity.RARE, ShopCategory.ACCESSORY, accessory = PetAccessory.HEADPHONES),
        PetShopItem("acc_vinyl_cap", "Vinyl Cap", "Curved DJ cap with record patch", 110, ItemRarity.RARE, ShopCategory.ACCESSORY, accessory = PetAccessory.VINYL_CAP),
        PetShopItem("acc_cassette_scarf", "Cassette Scarf", "Retro tape-reel knit", 125, ItemRarity.RARE, ShopCategory.ACCESSORY, accessory = PetAccessory.CASSETTE_SCARF),
        PetShopItem("acc_bass_shades", "Bass Shades", "Neon equalizer sunglasses", 160, ItemRarity.EPIC, ShopCategory.ACCESSORY, accessory = PetAccessory.BASS_SHADES),
        PetShopItem("acc_treble_pin", "Gold Treble Pin", "Polished clef badge", 180, ItemRarity.EPIC, ShopCategory.ACCESSORY, accessory = PetAccessory.TREBLE_PIN),
        PetShopItem("acc_crown", "Gold Crown", "Royal pixel crown", 240, ItemRarity.LEGENDARY, ShopCategory.ACCESSORY, accessory = PetAccessory.CROWN),
        PetShopItem("acc_halo", "Halo", "Soft golden ring", 280, ItemRarity.LEGENDARY, ShopCategory.ACCESSORY, accessory = PetAccessory.HALO),

        // Scenes (ported + music-themed)
        PetShopItem("scene_default", "Glass Default", "Clean LAbel glass backdrop", 0, ItemRarity.COMMON, ShopCategory.SCENE, scene = PetScene.DEFAULT),
        PetShopItem("scene_vinyl_lounge", "Vinyl Lounge", "Warm lamp & spinning record", 0, ItemRarity.COMMON, ShopCategory.SCENE, scene = PetScene.VINYL_LOUNGE),
        PetShopItem("scene_meadow", "Meadow", "Soft green hillside breeze", 70, ItemRarity.COMMON, ShopCategory.SCENE, scene = PetScene.MEADOW),
        PetShopItem("scene_night_sky", "Night Sky", "Quiet stars & moon glow", 85, ItemRarity.RARE, ShopCategory.SCENE, scene = PetScene.NIGHT_SKY),
        PetShopItem("scene_beach", "Beach", "Sunset tide and breeze", 100, ItemRarity.RARE, ShopCategory.SCENE, scene = PetScene.BEACH),
        PetShopItem("scene_lofi_desk", "Lo-Fi Desk", "Warm desk lamp & steaming mug", 120, ItemRarity.RARE, ShopCategory.SCENE, scene = PetScene.LOFI_DESK),
        PetShopItem("scene_midnight_subway", "Midnight Subway", "Gliding window reflections", 150, ItemRarity.EPIC, ShopCategory.SCENE, scene = PetScene.MIDNIGHT_SUBWAY),
        PetShopItem("scene_rooftop_concert", "Rooftop Concert", "City skyline & string lights", 190, ItemRarity.EPIC, ShopCategory.SCENE, scene = PetScene.ROOFTOP_CONCERT),
        PetShopItem("scene_neon_stage", "Neon Stage", "Live pulsing EQ spotlight", 260, ItemRarity.LEGENDARY, ShopCategory.SCENE, scene = PetScene.NEON_STAGE),

        // Color Palettes
        PetShopItem("color_natural", "Natural", "Signature species palette", 0, ItemRarity.COMMON, ShopCategory.COLOR, colorMode = PetColorMode.NATURAL),
        PetShopItem("color_album_art", "Album Art", "Follows current song artwork", 0, ItemRarity.COMMON, ShopCategory.COLOR, colorMode = PetColorMode.ALBUM_ART),
        PetShopItem("color_ocean", "Ocean", "Deep sea teal & foam", 50, ItemRarity.COMMON, ShopCategory.COLOR, colorMode = PetColorMode.OCEAN),
        PetShopItem("color_mint", "Mint", "Fresh pastel mint", 50, ItemRarity.COMMON, ShopCategory.COLOR, colorMode = PetColorMode.MINT),
        PetShopItem("color_sunset", "Sunset", "Warm coral & amber", 60, ItemRarity.RARE, ShopCategory.COLOR, colorMode = PetColorMode.SUNSET),
        PetShopItem("color_berry", "Berry", "Plum & rose tones", 60, ItemRarity.RARE, ShopCategory.COLOR, colorMode = PetColorMode.BERRY),
        PetShopItem("color_lavender", "Lavender", "Dreamy dusk violet", 75, ItemRarity.RARE, ShopCategory.COLOR, colorMode = PetColorMode.LAVENDER),
        PetShopItem("color_noir", "Noir", "Crisp monochrome slate", 95, ItemRarity.EPIC, ShopCategory.COLOR, colorMode = PetColorMode.NOIR)
    )

    fun byId(id: String): PetShopItem? = items.firstOrNull { it.id == id }
    fun itemForAccessory(accessory: PetAccessory): PetShopItem? = items.firstOrNull { it.accessory == accessory }
    fun itemForScene(scene: PetScene): PetShopItem? = items.firstOrNull { it.scene == scene }
    fun itemForColor(color: PetColorMode): PetShopItem? = items.firstOrNull { it.colorMode == color }
}
