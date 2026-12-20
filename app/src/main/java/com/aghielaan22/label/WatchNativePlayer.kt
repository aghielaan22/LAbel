package com.aghielaan22.label

import android.media.AudioManager
import android.os.SystemClock
import android.view.Window
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.key
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
internal fun WatchPlayer(
    route: WatchRoute.Player,
    store: WatchStore,
    previous: WatchVideo?,
    next: WatchVideo?,
    compact: Boolean,
    sleepTimer: WatchSleepTimer,
    onPosition: (Int) -> Unit,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onSelect: (WatchVideo) -> Unit
) {
    val context = LocalContext.current.applicationContext
    var attempt by remember { mutableIntStateOf(0) }
    val binding = rememberWatchPlayback(context, attempt)
    val player = binding.player
    if (player == null) {
        if (binding.failed) {
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Watch playback couldn’t start.", Modifier.weight(1f))
                TextButton(onClick = { attempt++ }) { Text("Retry") }
                TextButton(onClick = onClose) { Text("Close") }
            }
        } else {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }
    key(player) {
        WatchBoundPlayer(player, route, store, previous, next, compact, sleepTimer, onPosition,
            onMinimize, onExpand, onClose, onSelect)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun WatchBoundPlayer(
    player: ExoPlayer,
    route: WatchRoute.Player,
    store: WatchStore,
    previous: WatchVideo?,
    next: WatchVideo?,
    compact: Boolean,
    sleepTimer: WatchSleepTimer,
    onPosition: (Int) -> Unit,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onSelect: (WatchVideo) -> Unit
) {
    val video = route.video
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestVideo by rememberUpdatedState(video)
    val latestNext by rememberUpdatedState(next)
    val selectNext by rememberUpdatedState(onSelect)
    val publishPosition by rememberUpdatedState(onPosition)
    var streams by remember(video.id) { mutableStateOf<List<WatchStream>>(emptyList()) }
    var activeStream by remember(video.id) { mutableStateOf<WatchStream?>(null) }
    var desiredHeight by rememberSaveable(video.id) { mutableIntStateOf(WatchPreferences.quality.height) }
    var position by rememberSaveable(video.id) { mutableLongStateOf(route.start * 1000L) }
    var duration by remember { mutableLongStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var seekable by remember { mutableStateOf(false) }
    var liveSource by remember { mutableStateOf(video.live) }
    var tracks by remember { mutableStateOf(player.currentTracks) }
    var controls by remember { mutableStateOf(true) }
    var controlsRevision by remember { mutableIntStateOf(0) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    var zoomed by rememberSaveable { mutableStateOf(false) }
    var videoSize by remember(player) { mutableStateOf(player.videoSize) }
    var generation by remember { mutableIntStateOf(0) }
    var preparedGeneration by remember { mutableIntStateOf(-1) }
    var refreshUrls by remember { mutableStateOf(false) }
    var waitingOnline by remember { mutableStateOf(false) }
    var foreground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    val recovery = remember(video.id) { WatchRecovery() }
    val failedStreams = remember(video.id) { mutableSetOf<String>() }
    var error by remember { mutableStateOf<String?>(null) }
    var fallback by remember { mutableStateOf(false) }
    var canEmbed by remember { mutableStateOf(false) }
    var outsideScope by remember { mutableStateOf(false) }
    var verifiedKind by remember { mutableStateOf<WatchKind?>(null) }
    var effectsEnabled by remember { mutableStateOf(true) }
    var hasPlayed by rememberSaveable(video.id) { mutableStateOf(false) }
    var completed by rememberSaveable(video.id) { mutableStateOf(false) }
    var shouldPlay by rememberSaveable(video.id) { mutableStateOf(WatchPreferences.autoplay) }
    var skip by remember { mutableStateOf<WatchSkip?>(null) }
    var skipNotice by remember { mutableStateOf<Pair<WatchSkip, Long>?>(null) }
    val skipped = remember(video.id) { mutableSetOf<String>() }

    val watchScrobbling = WatchPreferences.musicScrobbling &&
        ((ListenBrainz.enabled && ListenBrainz.isConnected) || LastFm.username != null)
    val listen = remember(video.id) { WatchMusicListen() }
    var musicTrack by remember(video.id) { mutableStateOf<WatchMusicTrack?>(null) }

    fun sampleListen(isPlaying: Boolean) {
        if (!watchScrobbling) return
        val track = musicTrack
        val timestamp = listen.sample(isPlaying, SystemClock.elapsedRealtime(),
            System.currentTimeMillis() / 1000, track?.durationMs)
        if (track != null && timestamp != null) {
            ListenBrainz.submitListen(track.song, timestamp)
            LastFm.scrobble(track.song, timestamp)
        }
    }

    LaunchedEffect(watchScrobbling, video.id, NetworkMonitor.isOnline) {
        if (!watchScrobbling) {
            listen.pause()
        } else if (NetworkMonitor.isOnline && video.deviceUri == null && musicTrack == null) {
            musicTrack = withTimeoutOrNull(22_000L) {
                watchRequest { WatchStreams.details(video) }.getOrNull()?.musicTrack
            }
        }
    }

    fun refreshControls() {
        controls = true
        controlsRevision++
    }
    fun applySkip(segment: WatchSkip) {
        skipped.add(segment.id)
        player.seekTo(segment.endMs.coerceAtMost(duration.takeIf { it > 0 } ?: segment.endMs))
        skip = null
        skipNotice = segment to SystemClock.elapsedRealtime()
        refreshControls()
    }

    fun hasSeekableTimeline(): Boolean =
        preparedGeneration == generation && !player.currentTimeline.isEmpty &&
            player.isCurrentMediaItemSeekable

    fun checkpoint(save: Boolean = false) {
        val seekableTimeline = hasSeekableTimeline()
        position = watchResumePosition(position, player.currentPosition, seekableTimeline)
        if (!fallback) publishPosition((position / 1_000L).toInt())
        if (save && hasPlayed && !completed && !fallback && !liveSource && !latestVideo.live &&
            (position > 0 || seekableTimeline)) {
            store.setProgress(latestVideo.copy(kind = verifiedKind), (position / 1000L).toInt(), false)
        }
    }

    fun load(refresh: Boolean) {
        checkpoint()
        generation++
        refreshUrls = refresh
        waitingOnline = false
        error = null
        canEmbed = false
        outsideScope = false
        skip = null
        skipNotice = null
        seekable = false
        buffering = true
        playing = false
        player.stop()
    }

    fun openEmbeddedPlayer() {
        if (verifiedKind == null || !foreground) return
        checkpoint(save = true)
        fullscreen = false
        fallback = true
        player.stop()
    }

    fun recover(message: String, renderFailure: Boolean = false, restricted: Boolean = false) {
        checkpoint(save = true)
        buffering = false
        val remote = latestVideo.deviceUri == null
        val failed = activeStream?.takeIf { preparedGeneration == generation && NetworkMonitor.isOnline }
        canEmbed = remote && verifiedKind != null && foreground && !restricted
        val step = if (restricted) WatchRecoveryStep.ShowError else recovery.next(
            online = NetworkMonitor.isOnline,
            local = !remote,
            renderFailure = renderFailure,
            hasEffects = effectsEnabled && !AppSettings.appearance.batterySaver && (
                WatchPreferences.look != WatchLook.Original ||
                    WatchPreferences.sharpness != 0f || WatchPreferences.color != 0f
                ),
            hasAlternative = failed != null &&
                selectWatchStream(streams, desiredHeight, failedStreams + failed.id) != null,
            canRefresh = remote,
            canEmbed = canEmbed && WatchPreferences.embedFallback
        )
        when (step) {
            WatchRecoveryStep.WaitForNetwork -> {
                waitingOnline = true
                error = "You’re offline. Playback will retry when you reconnect."
                player.stop()
            }
            WatchRecoveryStep.TurnOffEffects -> {
                effectsEnabled = false
                load(refresh = false)
            }
            WatchRecoveryStep.TryAnotherStream -> {
                failed?.let { failedStreams.add(it.id) }
                load(refresh = false)
            }
            WatchRecoveryStep.RefreshSource -> {
                // A renewed URL can recover the same representation, including an adaptive manifest.
                failedStreams.clear()
                load(refresh = true)
            }
            WatchRecoveryStep.OpenEmbed -> openEmbeddedPlayer()
            WatchRecoveryStep.ShowError -> {
                error = message
                player.stop()
            }
        }
    }

    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (preparedGeneration == generation && !fallback) shouldPlay = playWhenReady
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                if (!isPlaying) listen.pause()
                if (isPlaying && preparedGeneration == generation && !fallback) {
                    hasPlayed = true
                    completed = false
                }
            }
            override fun onVideoSizeChanged(size: VideoSize) { videoSize = size }
            override fun onTracksChanged(value: androidx.media3.common.Tracks) { tracks = value }
            override fun onPlaybackStateChanged(state: Int) {
                if (fallback || preparedGeneration != generation) return
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0)
                    seekable = hasSeekableTimeline()
                    liveSource = player.isCurrentMediaItemLive || latestVideo.live
                }
                if (state == Player.STATE_ENDED && hasPlayed && !completed) {
                    completed = true
                    val seconds = (player.currentPosition.coerceAtLeast(0) / 1000L).toInt()
                    store.setProgress(latestVideo.copy(kind = verifiedKind), seconds, true)
                    if (sleepTimer.preventsAdvance(SystemClock.elapsedRealtime())) {
                        shouldPlay = false
                        player.pause()
                        sleepTimer.choose(WatchSleepChoice.Off)
                    } else if (foreground && shouldPlay && WatchPreferences.playNext) latestNext?.let(selectNext)
                }
            }
            override fun onPlayerError(failure: PlaybackException) {
                if (fallback || preparedGeneration != generation || error != null) return
                val renderFailure = when (failure.errorCode) {
                    PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
                    PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED -> true
                    else -> false
                }
                val message = if (latestVideo.deviceUri != null) {
                    "This file couldn’t play. Re-add it from On this device if access changed."
                } else "This source couldn’t play."
                recover(message, renderFailure)
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE -> {
                    foreground = false
                    checkpoint(save = true)
                }
                Lifecycle.Event.ON_STOP -> fullscreen = false
                else -> Unit
            }
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            checkpoint(save = true)
            player.stop()
        }
    }

    val online = NetworkMonitor.isOnline
    val canPrepare = foreground || hasPlayed
    LaunchedEffect(online, canPrepare, waitingOnline) {
        if (online && canPrepare && waitingOnline) {
            load(refresh = true)
        }
    }
    LaunchedEffect(player, generation, canPrepare, fallback) {
        if (!canPrepare || fallback || error != null || preparedGeneration == generation) return@LaunchedEffect
        val request = generation
        // Resolve and prepare under the same request. Old results cannot replace a newer source.
        val available = withTimeoutOrNull(18_000L) {
            watchRequest { WatchStreams.resolveWithKind(latestVideo, refresh = refreshUrls) }
        }
        if (request != generation || !canPrepare || fallback) return@LaunchedEffect
        refreshUrls = false
        val failure = available?.exceptionOrNull()
        if (failure is WatchShortsException || failure is WatchRestrictedException || failure is WatchOutOfScopeException) {
            outsideScope = failure is WatchOutOfScopeException || failure is WatchShortsException
            recover(failure.message ?: "This video is unavailable.", restricted = true)
            return@LaunchedEffect
        }
        val resolvedMedia = available?.getOrNull()
        verifiedKind = resolvedMedia?.first
        val resolved = resolvedMedia?.second.orEmpty()
        if (resolved.isEmpty()) {
            val message = when {
                latestVideo.deviceUri != null -> "Allow access to this file again from On this device."
                available == null -> "The video source took too long to load."
                failure != null -> "The video stream couldn’t be loaded."
                else -> "No direct stream is available for this video."
            }
            recover(message)
            return@LaunchedEffect
        }

        streams = resolved
        val stream = selectWatchStream(resolved, desiredHeight, failedStreams)
            ?: selectWatchStream(resolved, desiredHeight)
            ?: return@LaunchedEffect
        activeStream = stream
        val source = watchRequest {
            val factory = WatchVideoCache.factory(context)
            watchMediaSource(context, latestVideo, stream, factory)
        }
        if (request != generation || !canPrepare || fallback) return@LaunchedEffect
        val mediaSource = source.getOrElse {
            recover("The video source couldn’t be opened.")
            return@LaunchedEffect
        }
        val effectResult = runCatching {
            player.setVideoEffects(if (effectsEnabled && !AppSettings.appearance.batterySaver) {
                watchEffects(WatchPreferences.look, WatchPreferences.sharpness, WatchPreferences.color)
            } else emptyList())
        }
        if (effectResult.isFailure) {
            recover("The video effects couldn’t be applied.", renderFailure = true)
            return@LaunchedEffect
        }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, if (stream.adaptive) desiredHeight else Int.MAX_VALUE)
            .build()
        val startPosition = if (liveSource || latestVideo.live) C.TIME_UNSET else position
        player.setMediaSource(mediaSource, startPosition)
        preparedGeneration = request
        player.playWhenReady = shouldPlay && !completed
        player.prepare()
    }
    LaunchedEffect(generation, preparedGeneration, buffering, canPrepare, fallback, waitingOnline, error) {
        if (preparedGeneration != generation || !buffering || !canPrepare || fallback ||
            waitingOnline || error != null) return@LaunchedEffect
        val request = generation
        // The Media3 loader may stall without delivering an error or completing buffering.
        delay(if (desiredHeight == Int.MAX_VALUE && (activeStream?.height ?: 0) >= 1080) 14_000L else 22_000L)
        if (generation == request && preparedGeneration == request && canPrepare &&
            player.playbackState == Player.STATE_BUFFERING && !fallback && error == null) {
            recover("The source stopped responding.")
        }
    }
    LaunchedEffect(WatchPreferences.captions, WatchPreferences.captionsLanguage, desiredHeight, tracks, activeStream, foreground) {
        val textTracks = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT && it.isSupported }
        val requestedLanguage = WatchPreferences.captionsLanguage
        val builder = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, if (activeStream?.adaptive == true) desiredHeight else Int.MAX_VALUE)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !WatchPreferences.captions)
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !foreground)
        if (WatchPreferences.captions) {
            val supported = textTracks.flatMap { group ->
                (0 until group.length).filter(group::isTrackSupported).map { group to it }
            }
            val selected = supported.firstOrNull { (group, index) ->
                requestedLanguage.isNotEmpty() && group.getTrackFormat(index).language == requestedLanguage
            } ?: supported.firstOrNull()
            if (selected != null) {
                val (group, index) = selected
                builder.addOverride(TrackSelectionOverride(group.mediaTrackGroup, index))
            }
        }
        player.trackSelectionParameters = builder.build()
    }
    LaunchedEffect(
        WatchPreferences.look, WatchPreferences.sharpness, WatchPreferences.color, AppSettings.appearance.batterySaver
    ) {
        if (preparedGeneration == generation && !fallback && error == null) {
            val applied = runCatching {
                player.setVideoEffects(if (effectsEnabled && !AppSettings.appearance.batterySaver) {
                    watchEffects(WatchPreferences.look, WatchPreferences.sharpness, WatchPreferences.color)
                } else emptyList())
            }
            if (applied.isFailure) recover("The video effects couldn’t be applied.", renderFailure = true)
        }
    }
    LaunchedEffect(next?.id, online, playing, AppSettings.appearance.batterySaver, WatchPreferences.prefetch) {
        val network = context.getSystemService(android.net.ConnectivityManager::class.java)
        if (online && playing && WatchPreferences.prefetch && !AppSettings.appearance.batterySaver && next != null &&
            network?.isActiveNetworkMetered == false) {
            watchRequest { WatchStreams.resolve(next) }
        }
    }

    val mode = WatchPreferences.sponsorMode
    val categories = WatchPreferences.sponsorCategories
    var segments by remember { mutableStateOf<List<WatchSkip>>(emptyList()) }
    LaunchedEffect(video.id, mode, categories, fallback) {
        segments = emptyList()
        if (!fallback && video.deviceUri == null && !video.live && mode != WatchSponsorMode.Off) {
            segments = watchRequest { WatchSponsor.segments(video.id, categories) }.getOrDefault(emptyList())
        }
    }
    LaunchedEffect(player, generation, fallback, watchScrobbling) {
        if (fallback) return@LaunchedEffect
        var lastCheckpoint = position
        while (true) {
            sampleListen(playing && !fallback)
            if (preparedGeneration == generation && error == null && !fallback) {
                duration = player.duration.coerceAtLeast(0)
                seekable = hasSeekableTimeline()
                checkpoint()
                if (seekable && kotlin.math.abs(position - lastCheckpoint) >= 5_000L) {
                    checkpoint(save = true)
                    lastCheckpoint = position
                }
                val pending = segments.firstOrNull {
                    !liveSource && it.id !in skipped && position in it.startMs until it.endMs
                }
                val currentMode = WatchPreferences.sponsorMode
                skip = if (currentMode == WatchSponsorMode.Ask && seekable) pending else null
                if (currentMode == WatchSponsorMode.Auto && playing && seekable && pending != null) applySkip(pending)
            }
            if (skipNotice?.let { SystemClock.elapsedRealtime() - it.second >= 5_000 } == true) skipNotice = null
            delay(if (!AppSettings.appearance.batterySaver && playing) 350L else 850L)
        }
    }
    val sleepDeadline = sleepTimer.deadlineMs
    LaunchedEffect(player, sleepDeadline, fallback) {
        if (sleepDeadline <= 0L || fallback) return@LaunchedEffect
        val volume = player.volume
        try {
            delay((sleepDeadline - SystemClock.elapsedRealtime() - 7_000L).coerceAtLeast(0L))
            while (true) {
                val remaining = sleepDeadline - SystemClock.elapsedRealtime()
                if (remaining <= 0L) break
                player.volume = volume * watchSleepVolume(remaining)
                delay(120L)
            }
            shouldPlay = false
            player.pause()
            checkpoint(save = true)
            sleepTimer.choose(WatchSleepChoice.Off)
        } finally {
            player.volume = volume
        }
    }
    LaunchedEffect(playing, controlsRevision, skip, skipNotice) {
        if (playing && skip == null && skipNotice == null) {
            delay(3_600L)
            controls = false
        }
    }

    if (fallback) {
        val start = if (liveSource || latestVideo.live) 0 else (position / 1000L).toInt()
        WatchEmbeddedPlayer(
            route.copy(video = latestVideo.copy(kind = verifiedKind), start = start), store, shouldPlay, compact, onMinimize, onExpand, onClose,
            onPlaybackSample = ::sampleListen, onPosition = onPosition
        ) {
            latestNext?.let(selectNext)
        }
        return
    }

    val retryPlayback: () -> Unit = {
        recovery.reset()
        shouldPlay = true
        failedStreams.clear()
        effectsEnabled = true
        load(refresh = latestVideo.deviceUri == null)
    }
    val playPause = {
        val ended = completed || player.playbackState == Player.STATE_ENDED
        shouldPlay = ended || if (preparedGeneration == generation) !player.playWhenReady else !shouldPlay
        if (shouldPlay && ended) player.seekToDefaultPosition()
        player.playWhenReady = shouldPlay && foreground
        refreshControls()
    }
    val seekBy: (Int) -> Unit = { direction ->
        if (seekable) {
            val requested = player.currentPosition + direction * WatchPreferences.seekSeconds * 1000L
            player.seekTo(requested.coerceIn(0L, duration))
        }
        refreshControls()
    }

    if (compact) {
        WatchMiniBar(latestVideo.title, playing, onExpand, playPause, onClose) {
            WatchPlayerView(player, Modifier.width(120.dp).height(68.dp).background(Color.Black), keepScreenOn = false)
        }
        return
    }

    val surface: @Composable (Modifier) -> Unit = { modifier ->
        WatchNativeSurface(
            player, modifier, fullscreen, controls || !playing || error != null, buffering,
            playing, shouldPlay, seekable, position, duration, streams, activeStream, desiredHeight, tracks, error, canEmbed, skip, skipNotice?.first,
            previous?.let { { onSelect(it) } }, next?.let { { onSelect(it) } },
            zoomed = zoomed, onZoom = { zoomed = it; refreshControls() }, sleepTimer = sleepTimer,
            onFullscreen = { fullscreen = !fullscreen; refreshControls() },
            onSwipeUp = { if (!fullscreen) { fullscreen = true; refreshControls() } },
            onSwipeDown = {
                if (fullscreen) {
                    fullscreen = false
                    refreshControls()
                } else onMinimize()
            },
            onMinimize = { fullscreen = false; onMinimize() },
            onTap = { if (controls) controls = false else refreshControls() },
            onInteraction = ::refreshControls,
            onPlayPause = playPause,
            onSeekBy = seekBy,
            onSeek = { if (seekable) player.seekTo(it); refreshControls() },
            onQuality = {
                if (it != desiredHeight) {
                    desiredHeight = it
                    failedStreams.clear()
                    recovery.reset()
                    load(refresh = false)
                }
            },
            onRetry = retryPlayback.takeUnless { outsideScope },
            onEmbed = ::openEmbeddedPlayer,
            onSkip = ::applySkip,
            onUndo = {
                player.seekTo(it.startMs)
                skipNotice = null
            }
        )
    }
    val inlineLimit = (LocalConfiguration.current.screenHeightDp.dp * .52f).coerceAtLeast(190.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val modifier = Modifier.fillMaxWidth().height((maxWidth * 9f / 16f).coerceIn(190.dp, inlineLimit))
        if (!fullscreen) surface(modifier)
        else Box(modifier.background(Color.Black))
    }
    if (fullscreen) {
        val aspectRatio = videoSize.takeIf { it.height > 0 && it.width > 0 }?.let {
            it.width * it.pixelWidthHeightRatio / it.height
        }
        WatchFullscreenDialog(aspectRatio, onDismiss = { fullscreen = false }) {
            surface(Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun WatchMiniBar(
    title: String,
    playing: Boolean,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onClose: () -> Unit,
    preview: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
            .glassPanel(RoundedCornerShape(18.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onExpand)) { preview() }
        Text(title, Modifier.weight(1f).clickable(onClick = onExpand).padding(horizontal = 8.dp, vertical = 10.dp),
            style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = onPlayPause) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play")
        }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close mini-player") }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun WatchPlayerView(player: ExoPlayer, modifier: Modifier, keepScreenOn: Boolean, zoomed: Boolean = false) {
    AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = false } },
        update = {
            it.player = player
            it.keepScreenOn = keepScreenOn
            it.resizeMode = if (zoomed) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        },
        onRelease = { it.player = null },
        modifier = modifier
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun WatchPlaybackOptions(
    player: ExoPlayer,
    streams: List<WatchStream>,
    stream: WatchStream?,
    desiredHeight: Int,
    tracks: androidx.media3.common.Tracks,
    onQuality: (Int) -> Unit,
    zoomed: Boolean,
    onZoom: (Boolean) -> Unit,
    sleepTimer: WatchSleepTimer,
    onDismiss: () -> Unit
) {
    var speed by remember { mutableFloatStateOf(player.playbackParameters.speed) }
    val languages = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.flatMap { group ->
        (0 until group.length).filter(group::isTrackSupported)
            .mapNotNull { group.getTrackFormat(it).language?.takeIf(String::isNotBlank) }
    }.distinct().sorted()
    val quality = streams.filter { it.height > 0 }.map(WatchStream::height)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playback options") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Video size", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!zoomed, { onZoom(false) }, label = { Text("Fit") })
                    FilterChip(zoomed, { onZoom(true) }, label = { Text("Fill screen") })
                }
                HorizontalDivider()
                Text("Sleep timer", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatchSleepChoice.entries.forEach { choice ->
                        FilterChip(sleepTimer.choice == choice, { sleepTimer.choose(choice) }, label = { Text(choice.label) })
                    }
                }
                HorizontalDivider()
                Text("Quality", style = MaterialTheme.typography.titleSmall)
                if (quality.isEmpty() && streams.none { it.adaptive }) {
                    Text(if (stream == null) "Loading available quality" else "Original file")
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(desiredHeight == Int.MAX_VALUE, { onQuality(Int.MAX_VALUE) }, label = { Text("Auto") })
                        quality.forEach { height ->
                            FilterChip(desiredHeight == height, { onQuality(height) }, label = { Text("${height}p") })
                        }
                    }
                }
                HorizontalDivider()
                Text("Speed", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WATCH_SPEEDS.forEach { rate ->
                        FilterChip(rate == speed, {
                            speed = rate
                            player.playbackParameters = PlaybackParameters(rate)
                        }, label = { Text(if (rate == 1f) "Normal" else "${rate}×") })
                    }
                }
                HorizontalDivider()
                Text("Captions", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(!WatchPreferences.captions, { WatchPreferences.captions(false) }, label = { Text("Off") })
                    FilterChip(WatchPreferences.captions && WatchPreferences.captionsLanguage.isEmpty(), {
                        WatchPreferences.captionsLanguage("")
                        WatchPreferences.captions(true)
                    }, label = { Text("Auto") })
                    languages.forEach { language ->
                        val name = java.util.Locale.forLanguageTag(language).displayLanguage.ifBlank { language }
                        FilterChip(WatchPreferences.captions && WatchPreferences.captionsLanguage == language, {
                            WatchPreferences.captionsLanguage(language)
                            WatchPreferences.captions(true)
                        }, label = { Text(name) })
                    }
                }
                HorizontalDivider()
                Text("Stream info", style = MaterialTheme.typography.titleSmall)
                val format = player.videoFormat
                val info = listOfNotNull(
                    stream?.let { if (it.adaptive) "Adaptive stream" else if (it.height > 0) "Direct stream" else "Device file" },
                    format?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width} × ${it.height}" },
                    format?.frameRate?.takeIf { it > 0 }?.let { "${it.roundToInt()} fps" },
                    format?.sampleMimeType
                )
                Text(info.joinToString(" · ").ifBlank { "Stream information becomes available during playback." },
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun WatchNativeSurface(
    player: ExoPlayer,
    modifier: Modifier,
    fullscreen: Boolean,
    visible: Boolean,
    buffering: Boolean,
    playing: Boolean,
    playRequested: Boolean,
    seekable: Boolean,
    position: Long,
    duration: Long,
    streams: List<WatchStream>,
    stream: WatchStream?,
    desiredHeight: Int,
    tracks: androidx.media3.common.Tracks,
    error: String?,
    canEmbed: Boolean,
    skip: WatchSkip?,
    notice: WatchSkip?,
    previous: (() -> Unit)?,
    next: (() -> Unit)?,
    zoomed: Boolean,
    onZoom: (Boolean) -> Unit,
    sleepTimer: WatchSleepTimer,
    onFullscreen: () -> Unit,
    onSwipeUp: () -> Unit,
    onSwipeDown: () -> Unit,
    onMinimize: () -> Unit,
    onTap: () -> Unit,
    onInteraction: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekBy: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onQuality: (Int) -> Unit,
    onRetry: (() -> Unit)?,
    onEmbed: () -> Unit,
    onSkip: (WatchSkip) -> Unit,
    onUndo: (WatchSkip) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val window = (view.parent as? DialogWindowProvider)?.window ?: context.findWatchActivity()?.window
    val audio = context.getSystemService(AudioManager::class.java)
    val tap by rememberUpdatedState(onTap)
    val seekBy by rememberUpdatedState(onSeekBy)
    val interact by rememberUpdatedState(onInteraction)
    val swipeUp by rememberUpdatedState(onSwipeUp)
    val swipeDown by rememberUpdatedState(onSwipeDown)
    val zoom by rememberUpdatedState(onZoom)
    var qualityMenu by remember { mutableStateOf(false) }
    var scrub by remember { mutableFloatStateOf(-1f) }
    var gestureLabel by remember { mutableStateOf<String?>(null) }
    var gestureRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(window, WatchPreferences.brightness) {
        val before = window?.attributes?.screenBrightness
        window?.setWatchBrightness(WatchPreferences.brightness)
        onDispose { if (before != null) window.setWatchBrightness(before) }
    }
    LaunchedEffect(gestureRevision) {
        delay(850L)
        gestureLabel = null
    }
    val edgeGestures = WatchPreferences.edgeGestures
    val minimizeGesture = WatchPreferences.swipeToMini
    val expandGesture = WatchPreferences.swipeToFullscreen
    val sensitivity = WatchPreferences.gestureSensitivity
    val verticalGestures = if (error == null && (edgeGestures || minimizeGesture || expandGesture)) {
        Modifier.pointerInput(window, audio, edgeGestures, minimizeGesture, expandGesture, sensitivity) {
            var brightness = 0.5f
            var volume = 0f
            var zone = WatchSwipeZone.Center
            var verticalDistance = 0f
            val swipeDistance = sensitivity.distanceDp.dp.toPx()
            detectVerticalDragGestures(
                onDragStart = { offset ->
                    zone = watchSwipeZone(offset.x, size.width.toFloat())
                    verticalDistance = 0f
                    brightness = window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                    volume = audio?.getStreamVolume(AudioManager.STREAM_MUSIC)?.toFloat() ?: 0f
                    interact()
                },
                onDragEnd = {
                    if (zone == WatchSwipeZone.Center) {
                        when {
                            minimizeGesture && verticalDistance >= swipeDistance -> swipeDown()
                            expandGesture && verticalDistance <= -swipeDistance -> swipeUp()
                        }
                    }
                }
            ) { change, distance ->
                change.consume()
                verticalDistance += distance
                val fraction = -distance / size.height.coerceAtLeast(1)
                if (edgeGestures && zone == WatchSwipeZone.Brightness && window != null) {
                    brightness = (brightness + fraction).coerceIn(0.04f, 1f)
                    window.setWatchBrightness(brightness)
                    gestureLabel = "Brightness ${(brightness * 100).roundToInt()}%"
                    gestureRevision++
                } else if (edgeGestures && zone == WatchSwipeZone.Volume && audio != null) {
                    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                    volume = (volume + fraction * max).coerceIn(0f, max.toFloat())
                    runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume.roundToInt(), 0) }
                    gestureLabel = "Volume ${(volume / max * 100).roundToInt()}%"
                    gestureRevision++
                }
            }
        }
    } else Modifier
    val pinch = if (error == null) Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var scale = 1f
            var pinching = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.count { it.pressed } >= 2) {
                    pinching = true
                    scale *= event.calculateZoom()
                    when {
                        scale >= 1.12f -> { zoom(true); scale = 1f }
                        scale <= 0.89f -> { zoom(false); scale = 1f }
                    }
                }
                if (pinching) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    } else Modifier
    Box(modifier.background(Color.Black).then(pinch).then(verticalGestures), contentAlignment = Alignment.Center) {
        WatchPlayerView(player, Modifier.fillMaxSize(), keepScreenOn = true, zoomed = zoomed)
        if (error == null) {
            Box(Modifier.matchParentSize()
                .pointerInput(WatchPreferences.gestures) {
                    detectTapGestures(
                        onTap = { tap() },
                        onDoubleTap = if (WatchPreferences.gestures) { point ->
                            seekBy(if (point.x < size.width / 2f) -1 else 1)
                        } else null
                    )
                }
            )
            if (visible) Column(Modifier.fillMaxSize().padding(8.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.glassPanel(RoundedCornerShape(28.dp))
                            .background(Color.Black.copy(alpha = .38f), RoundedCornerShape(28.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (previous != null) IconButton(onClick = previous) {
                            Icon(Icons.Default.SkipPrevious, "Previous video", tint = Color.White)
                        }
                        IconButton(onClick = onPlayPause) {
                            val pause = playing || (buffering && playRequested)
                            if (buffering) CircularProgressIndicator(
                                modifier = Modifier.size(38.dp), color = Color.White, strokeWidth = 2.dp
                            )
                            Icon(if (pause) Icons.Default.Pause else Icons.Default.PlayArrow,
                                if (pause) "Pause" else "Play", tint = Color.White)
                        }
                        if (next != null) IconButton(onClick = next) {
                            Icon(Icons.Default.SkipNext, "Next video", tint = Color.White)
                        }
                    }
                }
                Column(
                    Modifier.fillMaxWidth().glassPanel(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = .55f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp)
                ) {
                    if (seekable && duration > 0) Slider(
                        value = scrub.takeIf { it >= 0f } ?: (position.toFloat() / duration).coerceIn(0f, 1f),
                        onValueChange = { scrub = it; onInteraction() },
                        onValueChangeFinished = {
                            if (scrub >= 0f) onSeek((scrub * duration).toLong())
                            scrub = -1f
                        },
                        modifier = Modifier.fillMaxWidth().height(34.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (duration > 0) "${displayWatchTime(position / 1000)} / ${displayWatchTime(duration / 1000)}" else "",
                            modifier = Modifier.weight(1f), color = Color.White,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (seekable && WatchPreferences.showSeekButtons) {
                            IconButton(onClick = { onSeekBy(-1) }) {
                                Text("−${WatchPreferences.seekSeconds}s", color = Color.White)
                            }
                            IconButton(onClick = { onSeekBy(1) }) {
                                Text("+${WatchPreferences.seekSeconds}s", color = Color.White)
                            }
                        }
                        IconButton(onClick = { qualityMenu = true; onInteraction() }) {
                            Icon(Icons.Default.Settings, "Playback options", tint = Color.White)
                        }
                        if (!fullscreen) IconButton(onClick = onMinimize) {
                            Icon(Icons.Default.KeyboardArrowDown, "Minimize video", tint = Color.White)
                        }
                        IconButton(onClick = onFullscreen) {
                            Icon(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                if (fullscreen) "Exit fullscreen" else "Fullscreen", tint = Color.White)
                        }
                    }
                }
            } else if (buffering) {
                CircularProgressIndicator(color = Color.White)
            }
            if (qualityMenu) {
                WatchPlaybackOptions(player, streams, stream, desiredHeight, tracks, onQuality,
                    zoomed, onZoom, sleepTimer) { qualityMenu = false }
            }
        } else {
            Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error, color = Color.White)
                Row(horizontalArrangement = Arrangement.Center) {
                    onRetry?.let { TextButton(onClick = it) { Text("Retry") } }
                    if (canEmbed) TextButton(onClick = onEmbed) { Text("Try embedded player") }
                }
            }
        }
        if (skip != null) TextButton(onClick = { onSkip(skip) },
            modifier = Modifier.align(Alignment.TopEnd).glassPanel(RoundedCornerShape(14.dp))) { Text("Skip segment") }
        if (notice != null) TextButton(onClick = { onUndo(notice) },
            modifier = Modifier.align(Alignment.TopEnd).glassPanel(RoundedCornerShape(14.dp))) { Text("Skipped · Undo") }
        gestureLabel?.let { Text(it, Modifier.align(Alignment.TopCenter)
            .background(Color.Black.copy(alpha = .7f), RoundedCornerShape(9.dp)).padding(8.dp), color = Color.White) }
    }
}

private fun Window.setWatchBrightness(value: Float) {
    val updated: WindowManager.LayoutParams = attributes
    updated.screenBrightness = value
    attributes = updated
}

private fun displayWatchTime(seconds: Long): String {
    val minutes = seconds / 60
    val remaining = (seconds % 60).toString().padStart(2, '0')
    return if (minutes < 60) "$minutes:$remaining" else "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}:$remaining"
}
