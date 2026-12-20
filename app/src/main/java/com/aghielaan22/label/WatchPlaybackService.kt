package com.aghielaan22.label

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Owns the Watch audio session and its foreground notification while playback is active. */
@OptIn(UnstableApi::class)
class WatchPlaybackService : MediaSessionService() {
    private var current: MediaSession? = null
    private val binder = PlaybackBinder()

    internal inner class PlaybackBinder : Binder() {
        fun open(): ExoPlayer = openPlayer()
        fun close(player: ExoPlayer) {
            if (current?.player === player) releasePlayer()
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        val sessionBinder = super.onBind(intent)
        return if (intent?.action == ACTION_BIND_PLAYER) binder else sessionBinder
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = current

    private fun openPlayer(): ExoPlayer {
        releasePlayer()
        val player = ExoPlayer.Builder(this).build().apply {
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
            playbackParameters = PlaybackParameters(WatchPreferences.defaultSpeed)
        }
        val builder = MediaSession.Builder(this, player).setId("label-watch").setCallback(
            object : MediaSession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo):
                    MediaSession.ConnectionResult {
                    // Only Watch can set media items, after checking the video's content category.
                    val commands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                        .remove(Player.COMMAND_SET_MEDIA_ITEM)
                        .remove(Player.COMMAND_CHANGE_MEDIA_ITEMS)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
                        .setAvailablePlayerCommands(commands).build()
                }
            }
        )
        packageManager.getLaunchIntentForPackage(packageName)?.let { intent ->
            builder.setSessionActivity(PendingIntent.getActivity(this, 43, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        val session = builder.build()
        current = session
        addSession(session)
        return player
    }

    private fun releasePlayer() {
        val session = current ?: return
        current = null
        val player = session.player
        removeSession(session)
        session.release()
        player.release()
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    internal companion object {
        const val ACTION_BIND_PLAYER = "com.aghielaan22.label.BIND_WATCH_PLAYER"
    }
}

internal class WatchPlaybackBinding {
    var player by mutableStateOf<ExoPlayer?>(null)
    var failed by mutableStateOf(false)
}

@Composable
internal fun rememberWatchPlayback(context: Context, attempt: Int): WatchPlaybackBinding {
    val state = remember(attempt) { WatchPlaybackBinding() }
    DisposableEffect(context, state) {
        var disposed = false
        var binder: WatchPlaybackService.PlaybackBinder? = null
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (disposed) return
                val connected = service as? WatchPlaybackService.PlaybackBinder
                binder = connected
                state.player = connected?.open()
                state.failed = connected == null
            }

            override fun onBindingDied(name: ComponentName) = onServiceDisconnected(name)

            override fun onNullBinding(name: ComponentName) = onServiceDisconnected(name)

            override fun onServiceDisconnected(name: ComponentName) {
                binder = null
                state.player = null
                state.failed = true
            }
        }
        val intent = Intent(context, WatchPlaybackService::class.java)
            .setAction(WatchPlaybackService.ACTION_BIND_PLAYER)
        val bound = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
        if (!bound) state.failed = true
        onDispose {
            disposed = true
            // The inner player's checkpoint effect runs as its composition is removed.
            val player = state.player
            val connected = binder
            if (bound) {
                android.os.Handler(context.mainLooper).post {
                    if (player != null) connected?.close(player)
                    context.unbindService(connection)
                }
            }
        }
    }
    return state
}
