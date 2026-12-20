package com.aghielaan22.label

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONObject

internal fun openWatchExternal(context: Context, url: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    true
} catch (_: ActivityNotFoundException) {
    false
}

@Composable
internal fun WatchEmbeddedPlayer(
    route: WatchRoute.Player,
    store: WatchStore,
    autoplay: Boolean,
    compact: Boolean,
    onMinimize: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    onPlaybackSample: (Boolean) -> Unit,
    onPosition: (Int) -> Unit,
    onFinished: () -> Unit
) {
    var retry by remember(route.video.id) { mutableIntStateOf(0) }
    var resumeAt by rememberSaveable(route.video.id) { mutableIntStateOf(route.start) }
    var playOnReopen by rememberSaveable(route.video.id) { mutableStateOf(autoplay) }
    val latestFinished by rememberUpdatedState(onFinished)
    val latestPlaybackSample by rememberUpdatedState(onPlaybackSample)
    val latestPosition by rememberUpdatedState(onPosition)
    var fullscreenBySwipe by rememberSaveable(route.video.id) { mutableStateOf(false) }
    val centerSwipe by rememberUpdatedState<(Boolean) -> Unit> { swipedUp ->
        if (!compact) {
            if (swipedUp && WatchPreferences.swipeToFullscreen) fullscreenBySwipe = true
            else if (!swipedUp && WatchPreferences.swipeToMini) {
                if (fullscreenBySwipe) fullscreenBySwipe = false else onMinimize()
            }
        }
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    if (!resumed) return
    key(route.video.id, retry) {
        val video by rememberUpdatedState(route.video)
        var reportedEnd by remember { mutableStateOf(false) }
        var ready by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<String?>(null) }
        var fullscreen by remember { mutableStateOf(false) }
        var openFailure by remember { mutableStateOf(false) }
        val session = remember {
            WatchWebSession(
                onError = { error = it },
                onFullscreen = { fullscreen = it },
                onCenterSwipe = { up -> centerSwipe(up) },
                appFullscreen = { fullscreenBySwipe },
                onStatus = { status ->
                    ready = status.optBoolean("ready")
                    val code = status.optInt("error")
                    if (code != 0) error = playerError(code)
                    latestPlaybackSample(resumed && ready && code == 0 && status.optInt("state", -1) == 1)
                    if (code == 0 && ready && status.optBoolean("played")) {
                        val playerState = status.optInt("state", -1)
                        val seconds = status.optInt("seconds").coerceAtLeast(0)
                        latestPosition(seconds)
                        when (playerState) {
                            0 -> if (!reportedEnd) {
                                val shouldAdvance = playOnReopen && WatchPreferences.playNext
                                reportedEnd = true
                                playOnReopen = false
                                resumeAt = 0
                                store.setProgress(video, seconds, true)
                                if (resumed && shouldAdvance) latestFinished()
                            }
                            1, 2 -> {
                                reportedEnd = false
                                playOnReopen = playerState == 1
                                if (!video.live) {
                                    resumeAt = seconds
                                    store.setProgress(video, seconds, false)
                                }
                            }
                        }
                    }
                }
            )
        }

        BackHandler(enabled = fullscreen) { session.leaveFullscreen() }
        LaunchedEffect(ready) {
            if (!ready) {
                delay(18_000)
                if (!ready && error == null) error = "The video player didn’t connect."
            }
        }
        LaunchedEffect(session, error, AppSettings.appearance.batterySaver) {
            if (error == null) {
                while (true) {
                    session.poll()
                    delay(if (AppSettings.appearance.batterySaver) 5_000L else 1_500L)
                }
            }
        }
        DisposableEffect(session) {
            onDispose { session.close() }
        }
        val viewport = remember(session) {
            movableContentOf<Modifier> { modifier ->
                AndroidView(
                    factory = { session.create(it, route.video.id, resumeAt, playOnReopen) },
                    modifier = modifier,
                    onRelease = session::release
                )
            }
        }
        if (compact) {
            WatchMiniBar(video.title, playOnReopen && error == null, onExpand, session::togglePlayback, onClose) {
                Box(
                    Modifier.width(120.dp).height(68.dp).clipToBounds()
                        .background(androidx.compose.ui.graphics.Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (error == null) viewport(Modifier.fillMaxSize().watchCompactViewport())
                    if (!ready && error == null) CircularProgressIndicator()
                    // The compact preview expands on tap. Transport lives in the mini-player controls.
                    Box(Modifier.matchParentSize().clickable(onClick = onExpand))
                }
            }
        } else if (fullscreenBySwipe && error == null) {
            WatchFullscreenDialog(aspectRatio = null, onDismiss = { fullscreenBySwipe = false }) {
                viewport(Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize()) {
                    if (!ready) CircularProgressIndicator(Modifier.align(Alignment.Center),
                        color = androidx.compose.ui.graphics.Color.White)
                    IconButton(
                        onClick = { fullscreenBySwipe = false },
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    ) {
                        Icon(Icons.Default.FullscreenExit, "Exit fullscreen", tint = androidx.compose.ui.graphics.Color.White)
                    }
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                Box(
                    Modifier.fillMaxWidth().height((maxWidth * 9f / 16f).coerceAtLeast(200.dp))
                        .background(androidx.compose.ui.graphics.Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    if (error == null) {
                        viewport(Modifier.fillMaxSize())
                        if (!ready) CircularProgressIndicator(color = androidx.compose.ui.graphics.Color.White)
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(error.orEmpty(), color = androidx.compose.ui.graphics.Color.White,
                                style = MaterialTheme.typography.bodyMedium)
                            Row {
                                TextButton(onClick = { retry++ }) { Text("Retry") }
                                TextButton(onClick = {
                                    openFailure = !openWatchExternal(context, route.video.url)
                                }) { Text("Open in YouTube") }
                            }
                            if (openFailure) Text("No browser or YouTube app is available.",
                                color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
            }
        }
    }
}

/** Keep the embedded player’s full viewport while fitting its output inside the preview. */
private fun Modifier.watchCompactViewport(): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val webWidth = maxOf(width, 280.dp.roundToPx())
    val webHeight = maxOf(height, 200.dp.roundToPx())
    val placeable = measurable.measure(Constraints.fixed(webWidth, webHeight))
    val scale = minOf(width.toFloat() / webWidth, height.toFloat() / webHeight)
    layout(width, height) {
        placeable.placeWithLayer((width - webWidth) / 2, (height - webHeight) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

private fun playerError(code: Int): String = when (code) {
    -2 -> "Open a new video from LAbel Watch to keep watching."
    100 -> "This video is private, removed, or unavailable."
    101, 150 -> "YouTube requires this video to be opened on its site."
    153 -> "YouTube couldn’t identify the embedded player."
    else -> "YouTube couldn’t play this video."
}

private class WatchWebSession(
    private val onError: (String) -> Unit,
    private val onFullscreen: (Boolean) -> Unit,
    private val onCenterSwipe: (Boolean) -> Unit,
    private val appFullscreen: () -> Boolean,
    private val onStatus: (JSONObject) -> Unit
) {
    private var web: WebView? = null
    private var restoreFullscreen: (() -> Unit)? = null
    private var pendingPoll = false

    @SuppressLint("SetJavaScriptEnabled")
    fun create(context: Context, id: String, seconds: Int, autoplay: Boolean): FrameLayout {
        close()
        val frame = object : FrameLayout(context) {
            private var startX = 0f
            private var startY = 0f
            private var tracking = false

            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                val handled = super.dispatchTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = event.x
                        startY = event.y
                        tracking = watchSwipeZone(startX, width.toFloat()) == WatchSwipeZone.Center
                    }
                    MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> tracking = false
                    MotionEvent.ACTION_UP -> {
                        val vertical = event.y - startY
                        val distance = kotlin.math.abs(vertical)
                        val minimum = resources.displayMetrics.density * WatchPreferences.gestureSensitivity.distanceDp
                        if (tracking && distance >= minimum && distance > kotlin.math.abs(event.x - startX)) {
                            onCenterSwipe(vertical < 0)
                        }
                        tracking = false
                    }
                }
                return handled
            }
        }.apply { setBackgroundColor(Color.BLACK) }
        try {
            require(isWatchVideoId(id))
            val html = context.assets.open("watch-player.html").bufferedReader().use { it.readText() }
                .replace("__VIDEO_ID__", id)
                .replace("__START_SECONDS__", seconds.coerceAtLeast(0).toString())
                .replace("__AUTOPLAY__", if (autoplay) "1" else "0")
            val browser = WebView(context)
            web = browser
            browser.setBackgroundColor(Color.TRANSPARENT)
            browser.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(browser, false)
            browser.webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    val activity = context.findWatchActivity()
                    if (activity == null || appFullscreen() || restoreFullscreen != null || view.parent != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    val window = activity.window
                    val bars = WindowInsetsCompat.Type.systemBars()
                    val insets = ViewCompat.getRootWindowInsets(window.decorView)
                    val showStatus = insets?.isVisible(WindowInsetsCompat.Type.statusBars()) != false
                    val showNavigation = insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) != false
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    val previousBehavior = controller.systemBarsBehavior
                    val overlay = FrameLayout(activity).apply {
                        setBackgroundColor(Color.BLACK)
                        addView(view, ViewGroup.LayoutParams(-1, -1))
                    }
                    activity.addContentView(overlay, ViewGroup.LayoutParams(-1, -1))
                    controller.systemBarsBehavior =
                        androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(bars)
                    restoreFullscreen = {
                        overlay.removeView(view)
                        (overlay.parent as? ViewGroup)?.removeView(overlay)
                        controller.systemBarsBehavior = previousBehavior
                        if (showStatus) controller.show(WindowInsetsCompat.Type.statusBars())
                        if (showNavigation) controller.show(WindowInsetsCompat.Type.navigationBars())
                        callback.onCustomViewHidden()
                    }
                    onFullscreen(true)
                }

                override fun onHideCustomView() = leaveFullscreen()
            }
            browser.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return request.url.scheme != "https"
                    if (request.hasGesture() && watchLink(request.url.toString()) != null) {
                        openWatchExternal(context, request.url.toString())
                    }
                    return true
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) onError("The video player couldn’t load.")
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    if (web === view) {
                        close()
                        onError("The video player closed unexpectedly.")
                    }
                    return true
                }
            }
            frame.addView(browser, ViewGroup.LayoutParams(-1, -1))
            browser.loadDataWithBaseURL("https://${context.packageName}/", html, "text/html", "UTF-8", null)
        } catch (_: RuntimeException) {
            close()
            onError("The video player is unavailable on this device.")
        } catch (_: java.io.IOException) {
            close()
            onError("The video player couldn’t load.")
        }
        return frame
    }

    fun poll() {
        val view = web ?: return
        if (pendingPoll) return
        pendingPoll = true
        view.evaluateJavascript("typeof labelWatchStatus === 'function' ? labelWatchStatus() : null") { response ->
            if (web === view) {
                pendingPoll = false
                if (response != null && response.startsWith("{")) {
                    runCatching { JSONObject(response) }.onSuccess(onStatus)
                }
            }
        }
    }

    fun togglePlayback() {
        web?.evaluateJavascript("if (typeof labelWatchToggle === 'function') labelWatchToggle()", null)
    }

    fun leaveFullscreen() {
        val restore = restoreFullscreen ?: return
        restoreFullscreen = null
        restore()
        onFullscreen(false)
    }

    fun release(container: FrameLayout) {
        if (web?.parent === container) close()
    }

    fun close() {
        val view = web ?: return
        web = null
        pendingPoll = false
        leaveFullscreen()
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
    }
}

internal tailrec fun Context.findWatchActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findWatchActivity()
    else -> null
}
