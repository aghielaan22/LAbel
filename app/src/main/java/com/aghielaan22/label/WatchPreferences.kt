package com.aghielaan22.label

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal enum class WatchQuality(val label: String, val height: Int) {
    Auto("Auto · best available", Int.MAX_VALUE), DataSaver("360p", 360), Standard("480p", 480), Hd("720p", 720), FullHd("1080p", 1080)
}

internal enum class WatchLook(val label: String) {
    Original("Original"), Film("Film"), Retro("Retro"), Drawn("Drawn")
}

internal enum class WatchSponsorMode(val label: String) {
    Off("Off"), Ask("Ask before skipping"), Auto("Auto skip")
}

internal enum class WatchSegment(val id: String, val label: String) {
    Sponsor("sponsor", "Sponsors"), Intro("intro", "Intro"), Outro("outro", "Outro"),
    SelfPromotion("selfpromo", "Self-promotion"), Reminder("interaction", "Interaction reminders"),
    Filler("filler", "Filler"), Silence("music_offtopic", "Non-music sections")
}

internal enum class WatchTile(val label: String) {
    List("List"), Cinema("Full-width tiles"), Compact("Compact list")
}

internal enum class WatchMotion(val label: String, val duration: Int) {
    Off("Off", 0), Quick("Quick", 100), Subtle("Subtle", 150), Fluid("Fluid", 290), Relaxed("Relaxed", 420)
}

internal enum class WatchTransition(val label: String) {
    Fade("Fade"), Horizontal("Slide sideways"), Vertical("Slide vertically"), Zoom("Soft zoom")
}

internal enum class WatchFullscreenOrientation(val label: String) {
    Portrait("Portrait"), MatchVideo("Match video"), Landscape("Landscape"), Device("Device orientation")
}

internal enum class WatchGestureSensitivity(val label: String, val distanceDp: Int) {
    Light("Light", 36), Standard("Standard", 52), Firm("Firm", 72)
}

internal object WatchPreferences {
    private var prefs: android.content.SharedPreferences? = null
    var autoplay by mutableStateOf(true)
        private set
    var playNext by mutableStateOf(true)
        private set
    var showSeekButtons by mutableStateOf(false)
        private set
    var gestures by mutableStateOf(true)
        private set
    var rememberMode by mutableStateOf(true)
        private set
    var largeCards by mutableStateOf(true)
        private set
    var showContinue by mutableStateOf(true)
        private set
    var showFollowing by mutableStateOf(true)
        private set
    var showLive by mutableStateOf(true)
        private set
    var embedFallback by mutableStateOf(true)
        private set
    var prefetch by mutableStateOf(true)
        private set
    var captions by mutableStateOf(false)
        private set
    var brightness by mutableStateOf(-1f)
        private set
    var quality by mutableStateOf(WatchQuality.Auto)
        private set
    var cacheMiB by mutableStateOf(256)
        private set
    var seekSeconds by mutableStateOf(10)
        private set
    var look by mutableStateOf(WatchLook.Original)
        private set
    var sharpness by mutableStateOf(0f)
        private set
    var color by mutableStateOf(0f)
        private set
    var sponsorMode by mutableStateOf(WatchSponsorMode.Off)
        private set
    var sponsorCategories by mutableStateOf(setOf(WatchSegment.Sponsor))
        private set
    var tile by mutableStateOf(WatchTile.List)
        private set
    var tileDetails by mutableStateOf(true)
        private set
    var tileDuration by mutableStateOf(true)
        private set
    var tileCorners by mutableStateOf(true)
        private set
    var motion by mutableStateOf(WatchMotion.Fluid)
        private set
    var dockMotion by mutableStateOf(true)
        private set
    var edgeGestures by mutableStateOf(true)
        private set
    var swipeToMini by mutableStateOf(true)
        private set
    var transition by mutableStateOf(WatchTransition.Fade)
        private set
    var swipeTabs by mutableStateOf(false)
        private set
    var swipeToFullscreen by mutableStateOf(true)
        private set
    var fullscreenOrientation by mutableStateOf(WatchFullscreenOrientation.Portrait)
        private set
    var gestureSensitivity by mutableStateOf(WatchGestureSensitivity.Standard)
        private set
    var recentSearchHistory by mutableStateOf(true)
        private set
    var showRelated by mutableStateOf(true)
        private set
    var showComments by mutableStateOf(true)
        private set
    var defaultSpeed by mutableStateOf(1f)
        private set
    var captionsLanguage by mutableStateOf("")
        private set
    val motionDuration get() = if (AppSettings.appearance.batterySaver) 0 else motion.duration
    var musicScrobbling by mutableStateOf(false)
        private set
    var lastWatchMode by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val settings = context.applicationContext.getSharedPreferences("watch_preferences", Context.MODE_PRIVATE)
        prefs = settings
        autoplay = settings.getBoolean("autoplay", true)
        playNext = settings.getBoolean("next", true)
        showSeekButtons = settings.getBoolean("showSeekButtons", false)
        gestures = settings.getBoolean("gestures", true)
        rememberMode = settings.getBoolean("rememberMode", true)
        largeCards = settings.getBoolean("largeCards", true)
        showContinue = settings.getBoolean("showContinue", true)
        showFollowing = settings.getBoolean("showFollowing", true)
        showLive = settings.getBoolean("showLive", true)
        embedFallback = settings.getBoolean("embedFallback", true)
        prefetch = settings.getBoolean("prefetch", true)
        captions = settings.getBoolean("captions", false)
        musicScrobbling = settings.getBoolean("musicScrobbling", false)
        lastWatchMode = settings.getBoolean("watchMode", false)
        tile = WatchTile.entries.firstOrNull { it.name == settings.getString("tile", null) } ?: WatchTile.List
        tileDetails = settings.getBoolean("tileDetails", true)
        tileDuration = settings.getBoolean("tileDuration", true)
        tileCorners = settings.getBoolean("tileCorners", true)
        motion = WatchMotion.entries.firstOrNull { it.name == settings.getString("motion", null) } ?: WatchMotion.Fluid
        dockMotion = settings.getBoolean("dockMotion", true)
        edgeGestures = settings.getBoolean("edgeGestures", true)
        swipeToMini = settings.getBoolean("swipeToMini", true)
        transition = WatchTransition.entries.firstOrNull { it.name == settings.getString("transition", null) } ?: WatchTransition.Fade
        swipeTabs = settings.getBoolean("swipeTabs", false)
        swipeToFullscreen = settings.getBoolean("swipeToFullscreen", true)
        fullscreenOrientation = WatchFullscreenOrientation.entries.firstOrNull {
            it.name == settings.getString("fullscreenOrientation", null)
        } ?: WatchFullscreenOrientation.Portrait
        gestureSensitivity = WatchGestureSensitivity.entries.firstOrNull {
            it.name == settings.getString("gestureSensitivity", null)
        } ?: WatchGestureSensitivity.Standard
        recentSearchHistory = settings.getBoolean("recentSearchHistory", true)
        showRelated = settings.getBoolean("showRelated", true)
        showComments = settings.getBoolean("showComments", true)
        defaultSpeed = settings.getFloat("defaultSpeed", 1f).takeIf { it in WATCH_SPEEDS } ?: 1f
        captionsLanguage = settings.getString("captionsLanguage", "").orEmpty()
        brightness = settings.getFloat("brightness", -1f).coerceIn(-1f, 1f)
        sharpness = settings.getFloat("sharpness", 0f).coerceIn(0f, 1f)
        color = settings.getFloat("color", 0f).coerceIn(-1f, 1f)
        cacheMiB = settings.getInt("cache", 256).takeIf { it in WATCH_CACHE_SIZES } ?: 256
        seekSeconds = settings.getInt("seek", 10).takeIf { it in WATCH_SEEK_INTERVALS } ?: 10
        quality = WatchQuality.entries.firstOrNull { it.name == settings.getString("quality", null) } ?: WatchQuality.Auto
        look = WatchLook.entries.firstOrNull { it.name == settings.getString("look", null) } ?: WatchLook.Original
        sponsorMode = WatchSponsorMode.entries.firstOrNull { it.name == settings.getString("sponsor", null) } ?: WatchSponsorMode.Off
        val names = settings.getStringSet("categories", setOf(WatchSegment.Sponsor.name)).orEmpty()
        sponsorCategories = WatchSegment.entries.filterTo(linkedSetOf()) { it.name in names }
    }

    fun autoplay(value: Boolean) { autoplay = value; save("autoplay", value) }
    fun playNext(value: Boolean) { playNext = value; save("next", value) }
    fun showSeekButtons(value: Boolean) { showSeekButtons = value; save("showSeekButtons", value) }
    fun gestures(value: Boolean) { gestures = value; save("gestures", value) }
    fun rememberMode(value: Boolean) { rememberMode = value; save("rememberMode", value) }
    fun largeCards(value: Boolean) { largeCards = value; save("largeCards", value) }
    fun showContinue(value: Boolean) { showContinue = value; save("showContinue", value) }
    fun showFollowing(value: Boolean) { showFollowing = value; save("showFollowing", value) }
    fun showLive(value: Boolean) { showLive = value; save("showLive", value) }
    fun embedFallback(value: Boolean) { embedFallback = value; save("embedFallback", value) }
    fun prefetch(value: Boolean) { prefetch = value; save("prefetch", value) }
    fun captions(value: Boolean) { captions = value; save("captions", value) }
    fun musicScrobbling(value: Boolean) {
        musicScrobbling = value
        save("musicScrobbling", value)
        if (value) ListenBrainz.retryPending()
    }
    fun lastMode(value: Boolean) { lastWatchMode = value; save("watchMode", value) }
    fun brightness(value: Float) { brightness = value; prefs?.edit()?.putFloat("brightness", value)?.apply() }
    fun sharpness(value: Float) { sharpness = value; prefs?.edit()?.putFloat("sharpness", value)?.apply() }
    fun color(value: Float) { color = value; prefs?.edit()?.putFloat("color", value)?.apply() }
    fun cacheMiB(value: Int) { cacheMiB = value; prefs?.edit()?.putInt("cache", value)?.apply() }
    fun seekSeconds(value: Int) { seekSeconds = value; prefs?.edit()?.putInt("seek", value)?.apply() }
    fun quality(value: WatchQuality) { quality = value; save("quality", value.name) }
    fun look(value: WatchLook) { look = value; save("look", value.name) }
    fun tile(value: WatchTile) { tile = value; save("tile", value.name) }
    fun tileDetails(value: Boolean) { tileDetails = value; save("tileDetails", value) }
    fun tileDuration(value: Boolean) { tileDuration = value; save("tileDuration", value) }
    fun tileCorners(value: Boolean) { tileCorners = value; save("tileCorners", value) }
    fun motion(value: WatchMotion) { motion = value; save("motion", value.name) }
    fun dockMotion(value: Boolean) { dockMotion = value; save("dockMotion", value) }
    fun edgeGestures(value: Boolean) { edgeGestures = value; save("edgeGestures", value) }
    fun swipeToMini(value: Boolean) { swipeToMini = value; save("swipeToMini", value) }
    fun transition(value: WatchTransition) { transition = value; save("transition", value.name) }
    fun swipeTabs(value: Boolean) { swipeTabs = value; save("swipeTabs", value) }
    fun swipeToFullscreen(value: Boolean) { swipeToFullscreen = value; save("swipeToFullscreen", value) }
    fun fullscreenOrientation(value: WatchFullscreenOrientation) {
        fullscreenOrientation = value
        save("fullscreenOrientation", value.name)
    }
    fun gestureSensitivity(value: WatchGestureSensitivity) {
        gestureSensitivity = value
        save("gestureSensitivity", value.name)
    }
    fun recentSearchHistory(value: Boolean) { recentSearchHistory = value; save("recentSearchHistory", value) }
    fun showRelated(value: Boolean) { showRelated = value; save("showRelated", value) }
    fun showComments(value: Boolean) { showComments = value; save("showComments", value) }
    fun defaultSpeed(value: Float) { defaultSpeed = value; prefs?.edit()?.putFloat("defaultSpeed", value)?.apply() }
    fun captionsLanguage(value: String) { captionsLanguage = value; save("captionsLanguage", value) }
    fun sponsorMode(value: WatchSponsorMode) { sponsorMode = value; save("sponsor", value.name) }
    fun toggleCategory(value: WatchSegment) {
        sponsorCategories = if (value in sponsorCategories) sponsorCategories - value else sponsorCategories + value
        prefs?.edit()?.putStringSet("categories", sponsorCategories.map { it.name }.toSet())?.apply()
    }

    private fun save(key: String, value: Boolean) { prefs?.edit()?.putBoolean(key, value)?.apply() }
    private fun save(key: String, value: String) { prefs?.edit()?.putString(key, value)?.apply() }
}

internal val WATCH_CACHE_SIZES = listOf(0, 128, 256, 512, 1024)
internal val WATCH_SEEK_INTERVALS = listOf(5, 10, 15, 30)

internal val WATCH_SPEEDS = listOf(.5f, .75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
