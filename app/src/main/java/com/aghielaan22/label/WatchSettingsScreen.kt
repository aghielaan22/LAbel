package com.aghielaan22.label

import android.content.ClipboardManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun WatchSettingsControls(state: WatchState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var panel by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var bytes by remember { mutableStateOf(0L) }
    var confirmClear by remember { mutableStateOf(false) }
    val store = state.store
    LaunchedEffect(Unit) {
        bytes = watchRequest { WatchVideoCache.bytes(context.applicationContext) }.getOrDefault(0L)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val content = store.exportBackup()
            message = if (watchRequest {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter().use { it.write(content) }
                    }
                }.isSuccess) "Watch backup saved." else "Couldn’t save the Watch backup."
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = if (watchRequest {
                    val content = withContext(Dispatchers.IO) {
                        val stream = checkNotNull(context.contentResolver.openInputStream(uri))
                        stream.use {
                            val bytes = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val count = it.read(buffer)
                                if (count < 0) break
                                require(bytes.size() + count <= 3_000_000)
                                bytes.write(buffer, 0, count)
                            }
                            bytes.toString(Charsets.UTF_8.name())
                        }
                    }
                    store.importBackup(content)
                    state.refreshDiscover(force = true)
                state.refreshAsmr(force = true)
                }.isSuccess) "Watch library merged." else "Couldn’t restore this Watch backup."
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WatchSettingsGroup("Playback") {
            WatchChoice("Streaming quality", WatchPreferences.quality, WatchQuality.entries, { it.label }, WatchPreferences::quality)
            WatchToggle("Start videos on tap", WatchPreferences.autoplay, WatchPreferences::autoplay)
            WatchToggle("Play next queued video", WatchPreferences.playNext, WatchPreferences::playNext)
            WatchToggle("Show captions when available", WatchPreferences.captions, WatchPreferences::captions)
            WatchChoice("Default playback speed", WatchPreferences.defaultSpeed, WATCH_SPEEDS, { "${it}×" }, WatchPreferences::defaultSpeed)
            WatchToggle("Show seek buttons", WatchPreferences.showSeekButtons, WatchPreferences::showSeekButtons,
                "Show the backward and forward buttons alongside the timeline.")
            WatchToggle("Double-tap to seek", WatchPreferences.gestures, WatchPreferences::gestures)
            WatchToggle("Brightness and volume gestures", WatchPreferences.edgeGestures, WatchPreferences::edgeGestures,
                "Brightness is on the left edge. Volume is on the right edge.")
            WatchToggle("Swipe up for fullscreen", WatchPreferences.swipeToFullscreen, WatchPreferences::swipeToFullscreen,
                "Start the swipe in the center of the video.")
            WatchToggle("Swipe down to exit fullscreen or minimize", WatchPreferences.swipeToMini, WatchPreferences::swipeToMini)
            WatchChoice("Fullscreen rotation", WatchPreferences.fullscreenOrientation, WatchFullscreenOrientation.entries,
                { it.label }, WatchPreferences::fullscreenOrientation)
            WatchChoice("Swipe sensitivity", WatchPreferences.gestureSensitivity, WatchGestureSensitivity.entries,
                { it.label }, WatchPreferences::gestureSensitivity)
            WatchChoice("Seek interval", WatchPreferences.seekSeconds, WATCH_SEEK_INTERVALS, { "$it seconds" }, WatchPreferences::seekSeconds)
            WatchToggle("Use system brightness", WatchPreferences.brightness < 0,
                { WatchPreferences.brightness(if (it) -1f else .6f) })
            if (WatchPreferences.brightness >= 0) WatchSlider("Video brightness", WatchPreferences.brightness,
                .04f..1f, WatchPreferences::brightness)
        }
        WatchSettingsGroup("Animation") {
            WatchChoice("Animation speed", WatchPreferences.motion, WatchMotion.entries, { it.label }, WatchPreferences::motion)
            WatchChoice("Screen transition", WatchPreferences.transition, WatchTransition.entries,
                { it.label }, WatchPreferences::transition)
            WatchToggle("Swipe sideways between Watch tabs", WatchPreferences.swipeTabs, WatchPreferences::swipeTabs)
            WatchToggle("Animate the navigation highlight", WatchPreferences.dockMotion, WatchPreferences::dockMotion)
        }
        WatchSettingsGroup("Video effects") {
            WatchChoice("Video look", WatchPreferences.look, WatchLook.entries, { it.label }, WatchPreferences::look)
            WatchSlider("Sharpening", WatchPreferences.sharpness, 0f..1f, WatchPreferences::sharpness)
            WatchSlider("Colour saturation", WatchPreferences.color, -1f..1f, WatchPreferences::color)
        }
        WatchSettingsGroup("Watch feeds") {
            WatchToggle("Remember Music or Watch", WatchPreferences.rememberMode, WatchPreferences::rememberMode)
            WatchToggle("Featured video on Home", WatchPreferences.largeCards, WatchPreferences::largeCards)
            WatchChoice("Video tiles", WatchPreferences.tile, WatchTile.entries, { it.label }, WatchPreferences::tile)
            WatchToggle("Show tile details", WatchPreferences.tileDetails, WatchPreferences::tileDetails)
            WatchToggle("Show duration badges", WatchPreferences.tileDuration, WatchPreferences::tileDuration)
            WatchToggle("Rounded thumbnails", WatchPreferences.tileCorners, WatchPreferences::tileCorners)
            WatchToggle("Show related videos", WatchPreferences.showRelated, WatchPreferences::showRelated)
            WatchToggle("Show comments section", WatchPreferences.showComments, WatchPreferences::showComments)
            WatchToggle("Keep recent searches", WatchPreferences.recentSearchHistory, WatchPreferences::recentSearchHistory)
            WatchAction("Clear recent searches", "${store.recentSearches.size} saved searches") { panel = "searches" }
            WatchToggle("Continue watching shelf", WatchPreferences.showContinue, WatchPreferences::showContinue)
            WatchToggle("Mix followed channels into picks", WatchPreferences.showFollowing, {
                WatchPreferences.showFollowing(it)
                state.refreshDiscover(force = true)
                state.refreshAsmr(force = true)
            })
            WatchToggle("Show live videos in recommendations", WatchPreferences.showLive, WatchPreferences::showLive)
            WatchAction("Manage subscriptions", "${store.follows.size} music and podcast channels · ${store.asmrFollows.size} ASMR channels") { panel = "subscriptions" }
            WatchAction("Reset hidden recommendations", "${store.hidden.size} videos and ${store.hiddenCreators.size} channels hidden") {
                store.resetHidden()
                message = "Hidden recommendations reset."
            }
        }
        WatchSettingsGroup("SponsorBlock") {
            WatchChoice("Segment skipping", WatchPreferences.sponsorMode, WatchSponsorMode.entries, { it.label }, WatchPreferences::sponsorMode)
            if (WatchPreferences.sponsorMode != WatchSponsorMode.Off) {
                WatchSegment.entries.forEach { segment ->
                    WatchToggle(segment.label, segment in WatchPreferences.sponsorCategories,
                        { WatchPreferences.toggleCategory(segment) })
                }
                Text("SponsorBlock receives the video ID to look up community-marked segments.",
                    modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
        WatchSettingsGroup("Performance") {
            WatchToggle("Prepare the next video on Wi-Fi", WatchPreferences.prefetch, WatchPreferences::prefetch,
                "Looks up the next stream before you reach it. Battery Saver pauses this.")
            WatchChoice("Video cache", WatchPreferences.cacheMiB, WATCH_CACHE_SIZES, { if (it == 0) "Off" else "$it MiB" },
                WatchPreferences::cacheMiB)
            WatchAction("Clear video cache", "${bytes / (1024 * 1024)} MiB used") { confirmClear = true }
        }
        WatchSettingsGroup("Backups") {
            WatchAction("Export Watch backup", "Saves follows, playlists, Watch Later, likes and history") {
                export.launch("label-watch-backup.json")
            }
            WatchAction("Restore Watch backup", "Merges a Watch backup into your current library") {
                restore.launch(arrayOf("application/json", "text/plain"))
            }
        }
        WatchSettingsGroup("Advanced") {
            WatchToggle("Try embedded playback when needed", WatchPreferences.embedFallback, WatchPreferences::embedFallback,
                "Embedded playback requires the Watch player to stay visible.")
            WatchAction("Reset playback settings", "Restore the default quality, gestures and video look") { panel = "reset" }
        }
        message?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.primary) }
    }
    if (panel == "subscriptions") {
        AlertDialog(onDismissRequest = { panel = null }, title = { Text("Manage subscriptions") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (store.follows.isEmpty() && store.asmrFollows.isEmpty()) Text("Follow a creator from a music video, podcast or ASMR video.")
                store.follows.forEach { channel ->
                    WatchAction(channel.name, "Music and podcasts · Tap to unfollow") { store.toggleFollow(channel) }
                }
                store.asmrFollows.forEach { channel ->
                    WatchAction(channel.name, "ASMR · Tap to unfollow") { store.toggleAsmrFollow(channel) }
                }
            }
        }, confirmButton = { TextButton(onClick = { panel = null }) { Text("Done") } })
    }
    if (panel == "searches") AlertDialog(
        onDismissRequest = { panel = null },
        title = { Text("Clear recent searches?") },
        confirmButton = { TextButton(onClick = { store.clearSearches(); panel = null }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { panel = null }) { Text("Cancel") } }
    )
    if (panel == "reset") AlertDialog(
        onDismissRequest = { panel = null }, title = { Text("Reset playback settings?") },
        text = { Text("Restores default playback controls and video effects.") },
        confirmButton = { TextButton(onClick = {
            WatchPreferences.quality(WatchQuality.Auto)
            WatchPreferences.autoplay(true)
            WatchPreferences.playNext(true)
            WatchPreferences.gestures(true)
            WatchPreferences.showSeekButtons(false)
            WatchPreferences.edgeGestures(true)
            WatchPreferences.swipeToMini(true)
            WatchPreferences.swipeToFullscreen(true)
            WatchPreferences.fullscreenOrientation(WatchFullscreenOrientation.Portrait)
            WatchPreferences.gestureSensitivity(WatchGestureSensitivity.Standard)
            WatchPreferences.defaultSpeed(1f)
            WatchPreferences.captionsLanguage("")
            WatchPreferences.seekSeconds(10)
            WatchPreferences.brightness(-1f)
            WatchPreferences.captions(false)
            WatchPreferences.look(WatchLook.Original)
            WatchPreferences.sharpness(0f)
            WatchPreferences.color(0f)
            WatchPreferences.prefetch(true)
            WatchPreferences.embedFallback(true)
            panel = null
        }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { panel = null }) { Text("Cancel") } }
    )
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("Clear video cache?") },
        text = { Text("Your Watch library will still be available.") },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                scope.launch {
                    message = if (watchRequest { WatchVideoCache.clear(context.applicationContext) }.isSuccess)
                        "Video cache cleared." else "Couldn’t clear the video cache."
                    bytes = watchRequest { WatchVideoCache.bytes(context.applicationContext) }.getOrDefault(0L)
                }
            }) { Text("Clear cache") }
        }, dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } })
}

@Composable
internal fun LastFmDialog(service: LastFmAccount, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val account = service.username
    fun pasteCredential(): String? {
        val clip = context.getSystemService(ClipboardManager::class.java)?.primaryClip
        val value = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()?.trim()
        if (value?.matches(Regex("[a-fA-F0-9]{32}")) == true) {
            error = null
            token = null
            return value
        }
        error = "Copy a 32-character Last.fm API credential first."
        return null
    }

    AlertDialog(onDismissRequest = onDismiss, title = { Text("Last.fm") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (account != null) {
                Text("Connected as $account for Watch.")
                TextButton(onClick = { service.disconnect(); onDismiss() }) { Text("Disconnect") }
            } else {
                Text("Sign in or create a Last.fm account. Copy your API key and shared secret, then authorize Watch.")
                TextButton(onClick = {
                    if (!openAccountPage(context, "https://www.last.fm/login")) error = "Couldn’t open Last.fm."
                }) { Text("Sign in to Last.fm") }
                TextButton(onClick = {
                    if (!openAccountPage(context, "https://www.last.fm/join")) error = "Couldn’t open Last.fm registration."
                }) { Text("Create a Last.fm account") }
                TextButton(onClick = {
                    if (!openAccountPage(context, "https://www.last.fm/api/account/create")) error = "Couldn’t open the API account page."
                }) { Text("Get API credentials") }
                OutlinedTextField(key, { key = it.trim().take(64); token = null; error = null }, label = { Text("API key") },
                    singleLine = true, enabled = !busy)
                TextButton(enabled = !busy, onClick = { pasteCredential()?.let { key = it } }) { Text("Paste API key") }
                OutlinedTextField(secret, { secret = it.trim().take(64); token = null; error = null }, label = { Text("Shared secret") },
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !busy)
                TextButton(enabled = !busy, onClick = { pasteCredential()?.let { secret = it } }) { Text("Paste shared secret") }
                token?.let { Text("After granting access in Last.fm, return here and tap Finish.") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        }
    }, confirmButton = {
        if (account == null) TextButton(enabled = !busy && key.length == 32 && secret.length == 32, onClick = {
            busy = true
            error = null
            scope.launch {
                val pending = token
                if (pending == null) {
                    watchRequest { service.token(key, secret) }.onSuccess { issued ->
                        val url = Uri.parse("https://www.last.fm/api/auth/").buildUpon()
                            .appendQueryParameter("api_key", key).appendQueryParameter("token", issued).build()
                        if (openAccountPage(context, url.toString())) token = issued else error = "Open Last.fm in a browser."
                    }.onFailure { error = "Check your API credentials and try again." }
                } else {
                    watchRequest { service.connect(key, secret, pending) }.onSuccess { onDismiss() }
                        .onFailure { error = "Authorize the app in Last.fm, then tap Finish again." }
                }
                busy = false
            }
        }) { Text(if (token != null) "Finish" else "Authorize") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}

@Composable
private fun WatchSettingsGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(24.dp)).padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        content()
    }
}

@Composable
private fun WatchAction(title: String, description: String? = null, onClick: () -> Unit) {
    ListItem(headlineContent = { Text(title) }, modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        supportingContent = description?.let { { Text(it) } })
}

@Composable
private fun WatchToggle(title: String, value: Boolean, onChange: (Boolean) -> Unit, description: String? = null) {
    SwitchRow(title, description, value, onCheckedChange = onChange)
}

@Composable
private fun <T> WatchChoice(title: String, value: T, choices: List<T>, label: (T) -> String, onChoice: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    WatchAction(title, label(value)) { open = true }
    DropdownMenu(open, { open = false }) {
        choices.forEach { item ->
            DropdownMenuItem(text = { Text(label(item)) }, onClick = { open = false; onChoice(item) })
        }
    }
}

@Composable
private fun WatchSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Slider(value.coerceIn(range), onChange, valueRange = range, modifier = Modifier.weight(1.4f))
    }
}
