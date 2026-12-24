package com.aghielaan22.label.pet

import com.aghielaan22.label.PlayerController
import com.aghielaan22.label.SleepTimer
import org.json.JSONObject

data class StudioPetBadge(
    val name: String,
    val species: PetSpecies,
    val stage: EvolutionStage,
    val colorMode: PetColorMode,
    val accessory: PetAccessory,
    val mood: PetMood
)

object StudioPetSync {
    fun currentBadge(): StudioPetBadge {
        val state = ListenPetStore.state
        val mood = ListenPetEngine.moodFor(
            state = state,
            sleepTimerActive = SleepTimer.isActive,
            isPlaying = PlayerController.isPlaying
        )
        return StudioPetBadge(
            name = state.name,
            species = state.species,
            stage = state.highestStage,
            colorMode = if (state.colorMode == PetColorMode.ALBUM_ART) PetColorMode.NATURAL else state.colorMode,
            accessory = state.equippedAccessory,
            mood = mood
        )
    }

    fun toJson(badge: StudioPetBadge): JSONObject = JSONObject().apply {
        put("name", badge.name.take(20))
        put("species", badge.species.name)
        put("stage", badge.stage.name)
        put("colorMode", badge.colorMode.name)
        put("accessory", badge.accessory.name)
        put("mood", badge.mood.name)
    }

    fun fromJson(obj: JSONObject?): StudioPetBadge? {
        if (obj == null) return null
        val species = PetSpecies.entries.firstOrNull { it.name == obj.optString("species") } ?: return null
        val stage = EvolutionStage.entries.firstOrNull { it.name == obj.optString("stage") } ?: EvolutionStage.HATCHLING
        val color = PetColorMode.entries.firstOrNull { it.name == obj.optString("colorMode") } ?: PetColorMode.NATURAL
        val accessory = PetAccessory.entries.firstOrNull { it.name == obj.optString("accessory") } ?: PetAccessory.NONE
        val mood = PetMood.entries.firstOrNull { it.name == obj.optString("mood") } ?: PetMood.OKAY
        val name = obj.optString("name").trim().ifEmpty { species.displayName }.take(20)
        return StudioPetBadge(
            name = name,
            species = species,
            stage = stage,
            colorMode = if (color == PetColorMode.ALBUM_ART) PetColorMode.NATURAL else color,
            accessory = accessory,
            mood = mood
        )
    }
}
