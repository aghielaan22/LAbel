package com.aghielaan22.label

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.Manifest
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.aghielaan22.label.ui.theme.LAbelTheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    private var openPlayerFromWidget by mutableStateOf(false)
    private var sharedWatchLink by mutableStateOf<String?>(null)
    private var openPrivateAlert by mutableStateOf(false)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { PrivateAlerts.sync(this) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState?.getBoolean("widget_player_pending") == true) openPlayerFromWidget = true
        sharedWatchLink = savedInstanceState?.getString("watch_link_pending")
        handleLaunchIntent(intent)
        CrashReporter.install(this)
        enableEdgeToEdge()
        LibraryRepository.init(this)
        HomeRepository.init(this)
        HistoryRepository.init(this)
        PlaylistRepository.init(this)
        SearchHistoryRepository.init(this)
        PlaybackSettings.init(this)
        AppSettings.init(this)
        WatchPreferences.init(this)
        LastFm.init(this)
        NetworkMonitor.start(this)
        SoundEngine.init(this)
        StatsRepository.init(this)
        com.aghielaan22.label.pet.ListenPetStore.init(this)
        ListenBrainz.init(this)
        UpdateChecker.init(this)
        StudioController.init(this)
        PlayerController.connect(this)
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val watch = ViewModelProvider(this)[WatchViewModel::class.java].watch
        setContent {
            var watchMode by rememberSaveable {
                mutableStateOf(WatchPreferences.rememberMode && WatchPreferences.lastWatchMode)
            }
            LaunchedEffect(watchMode) { WatchPreferences.lastMode(watchMode) }

            val appearance = AppSettings.appearance
            val dark = appearance.appTheme.amoled || when (appearance.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            // Keep the clock and battery icons readable on the chosen theme
            val view = LocalView.current
            SideEffect {
                val insets = WindowCompat.getInsetsController(window, view)
                insets.isAppearanceLightStatusBars = !dark
                insets.isAppearanceLightNavigationBars = !dark
            }

            val video = if (watchMode) watch.player?.video else null
            val artwork = if (watchMode) video?.thumbnail else PlayerController.currentSong?.thumbnailUrl
            LAbelAppTheme(
                darkTheme = dark,
                appearance = appearance,
                artworkUrl = artwork,
                videoUri = video?.deviceUri,
                artworkOverridesAccent = watchMode
            ) {
                LAbelApp(
                    watch = watch,
                    watchMode = watchMode,
                    onWatchModeChange = { watchMode = it },
                    openPlayerFromWidget = openPlayerFromWidget,
                    onWidgetRequestHandled = { openPlayerFromWidget = false },
                    openPrivateAlert = openPrivateAlert,
                    onPrivateAlertHandled = { openPrivateAlert = false },
                    sharedWatchLink = sharedWatchLink,
                    onSharedWatchLinkHandled = { sharedWatchLink = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        if (intent.action == NowPlayingWidget.OPEN_PLAYER) {
            openPlayerFromWidget = true
            intent.action = null
        } else if (intent.action == PrivateAlerts.OPEN_SPACE) {
            openPrivateAlert = true
            intent.action = null
        } else if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = runCatching { intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() }.getOrNull()
            if (text != null && watchLink(text) != null) sharedWatchLink = text
            intent.action = null
        }
    }

    override fun onResume() {
        super.onResume()
        PrivateAlerts.sync(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("widget_player_pending", openPlayerFromWidget)
        outState.putString("watch_link_pending", sharedWatchLink)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        PlayerController.savePlayback()
        super.onStop()
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    LAbelTheme {
        Greeting("Android")
    }
}