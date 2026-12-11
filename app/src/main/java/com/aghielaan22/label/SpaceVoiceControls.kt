package com.aghielaan22.label

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.findViewTreeLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

internal object SpaceMediaUpdates {
    var lyricsSave by mutableIntStateOf(0)
        private set

    fun voiceSavedFromLyrics() { lyricsSave++ }
}

@Composable
internal fun LyricsSpaceRecorder(songTitle: String) {
    val client = rememberPrivateSpaceClient() ?: return
    var account by remember(client) { mutableStateOf<String?>(null) }
    LaunchedEffect(client) {
        try {
            val key = client.savedKey()
            if (key != null && client.load(key) != null) account = key
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Lyrics remain available when the optional space relay is unavailable.
        }
    }
    account?.let { key ->
        SpaceVoiceControls(canSave = true, title = songTitle) { name, bytes ->
            client.uploadMedia(key, "voice", name, bytes)
            SpaceMediaUpdates.voiceSavedFromLyrics()
        }
    }
}

@Composable
internal fun SpaceVoiceControls(
    canSave: Boolean,
    title: String,
    onRecord: () -> Unit = {},
    canStart: Boolean = canSave,
    onSave: suspend (String, ByteArray) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    val scope = rememberCoroutineScope()
    val recorder = remember { VoiceTake() }
    val playback = rememberSpaceVoicePlayback()
    var name by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun start() {
        if (!canStart) return
        playback.stop()
        onRecord()
        message = null
        name = title.take(60)
        recorder.start(context)
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true) start()
        else message = "Allow microphone access to record your voice."
    }

    LaunchedEffect(recorder.recording) {
        if (recorder.recording) {
            delay(90_000L)
            recorder.finish()
        }
    }

    DisposableEffect(lifecycle, recorder) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && recorder.recording) recorder.finish()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            recorder.discard()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val draft = recorder.draft
        when {
            recorder.recording -> TextButton(onClick = { recorder.finish() }) { Text("Stop recording") }
            draft != null -> {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    singleLine = true,
                    label = { Text("Recording name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row {
                    TextButton(enabled = !saving, onClick = {
                        if (playback.playing != null) playback.stop()
                        else playback.playFile(draft, "draft") { message = "Couldn't preview this take." }
                    }) { Text(if (playback.playing == null) "Preview" else "Stop") }
                    TextButton(enabled = canSave && !saving, onClick = {
                        saving = true
                        message = null
                        playback.stop()
                        val recordingName = name.trim().ifEmpty { "Voice recording" }
                        scope.launch {
                            try {
                                val bytes = withContext(Dispatchers.IO) {
                                    if (draft.length() !in 1..SPACE_MEDIA_BYTES.toLong()) {
                                        throw IOException("This recording exceeds 1 MiB.")
                                    }
                                    draft.readBytes()
                                }
                                onSave(recordingName, bytes)
                                recorder.discard()
                                message = "Saved to your space."
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = e.localizedMessage ?: "Couldn't save the recording."
                            } finally {
                                saving = false
                            }
                        }
                    }) { Text(if (saving) "Saving…" else "Save to Space") }
                    TextButton(enabled = !saving, onClick = {
                        playback.stop()
                        recorder.discard()
                        message = null
                    }) { Text("Discard") }
                }
            }
            else -> TextButton(enabled = canStart, onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) start()
                else permission.launch(Manifest.permission.RECORD_AUDIO)
            }) { Text("Record voice") }
        }
        if (recorder.recording) Text("Microphone on · up to 90 seconds")
        (recorder.error ?: message)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private class VoiceTake {
    var recording by mutableStateOf(false)
        private set
    var draft by mutableStateOf<File?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var pending: File? = null
    private var recorder: MediaRecorder? = null

    private companion object {
        var active: VoiceTake? = null
    }

    @Suppress("DEPRECATION")
    fun start(context: Context) {
        if (recording || draft != null) return
        if (active != null) {
            error = "Stop the other recording first."
            return
        }
        active = this
        error = null
        try {
            val file = File.createTempFile("label-voice-", ".m4a", context.cacheDir)
            pending = file
            val microphone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else MediaRecorder()
            recorder = microphone
            microphone.setAudioSource(MediaRecorder.AudioSource.MIC)
            microphone.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            microphone.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            microphone.setAudioChannels(1)
            microphone.setAudioSamplingRate(44100)
            microphone.setAudioEncodingBitRate(64000)
            microphone.setOutputFile(file.absolutePath)
            microphone.setMaxDuration(91_000)
            microphone.setMaxFileSize(SPACE_MEDIA_BYTES.toLong())
            microphone.setOnInfoListener { source, what, _ ->
                if (recorder === source && (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                    what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)
                ) finish(automatic = true)
            }
            microphone.setOnErrorListener { source, _, _ ->
                if (recorder === source) {
                    discard()
                    error = "Recording interrupted. Try again."
                }
            }
            microphone.prepare()
            microphone.start()
            recording = true
        } catch (_: Exception) {
            discard()
            error = "Couldn't start the microphone."
        }
    }

    fun finish(automatic: Boolean = false) {
        val microphone = recorder ?: return
        val file = pending
        recorder = null
        pending = null
        recording = false
        val stopped = runCatching { microphone.stop() }.isSuccess
        runCatching { microphone.release() }
        if (active === this) active = null
        if ((stopped || automatic) && file != null && file.length() in 1..SPACE_MEDIA_BYTES.toLong()) {
            draft = file
        } else {
            file?.delete()
            error = "Couldn't save this take. Try recording for at least a second."
        }
    }

    fun discard() {
        val microphone = recorder
        recorder = null
        recording = false
        runCatching { microphone?.release() }
        if (active === this) active = null
        pending?.delete()
        pending = null
        draft?.delete()
        draft = null
        error = null
    }
}

internal class SpaceVoicePlayback {
    var playing by mutableStateOf<String?>(null)
        private set

    private var media: MediaPlayer? = null
    private var temporaryFile: File? = null

    fun play(
        context: Context, id: String, bytes: ByteArray,
        onReady: ((() -> Unit) -> Unit)? = null,
        onError: () -> Unit
    ) {
        stop()
        try {
            val file = File.createTempFile("label-preview-", ".m4a", context.cacheDir)
            temporaryFile = file
            file.writeBytes(bytes)
            open(file, id, onReady, onError)
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun playFile(file: File, id: String, onError: () -> Unit) {
        stop()
        open(file, id, null, onError)
    }

    private fun open(file: File, id: String, onReady: ((() -> Unit) -> Unit)?, onError: () -> Unit) {
        val player = MediaPlayer()
        media = player
        playing = id
        try {
            file.inputStream().use { player.setDataSource(it.fd) }
            player.setOnPreparedListener {
                val start = { if (player === media) player.start() }
                if (onReady == null) start() else onReady(start)
            }
            player.setOnCompletionListener { if (it === media) stop() }
            player.setOnErrorListener { source, _, _ ->
                if (source === media) {
                    stop()
                    onError()
                }
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            stop()
            onError()
        }
    }

    fun stop() {
        val player = media
        media = null
        playing = null
        runCatching { player?.release() }
        temporaryFile?.delete()
        temporaryFile = null
    }
}

@Composable
internal fun rememberSpaceVoicePlayback(): SpaceVoicePlayback {
    val playback = remember { SpaceVoicePlayback() }
    val lifecycle = LocalView.current.findViewTreeLifecycleOwner()?.lifecycle
    DisposableEffect(lifecycle, playback) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) playback.stop()
        }
        lifecycle?.addObserver(observer)
        onDispose {
            lifecycle?.removeObserver(observer)
            playback.stop()
        }
    }
    return playback
}
