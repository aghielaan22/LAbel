package com.aghielaan22.label

import android.content.pm.ActivityInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

internal fun watchFullscreenOrientation(preference: WatchFullscreenOrientation, aspectRatio: Float?): Int? =
    when (preference) {
        WatchFullscreenOrientation.Portrait -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        WatchFullscreenOrientation.Landscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        WatchFullscreenOrientation.MatchVideo ->
            if (aspectRatio != null && aspectRatio > 1f) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        WatchFullscreenOrientation.Device -> null
    }

@Composable
internal fun WatchFullscreenDialog(aspectRatio: Float?, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val activity = LocalContext.current.findWatchActivity()
    val orientation = watchFullscreenOrientation(WatchPreferences.fullscreenOrientation, aspectRatio)
    DisposableEffect(activity, orientation) {
        val previous = activity?.requestedOrientation
        if (activity != null && orientation != null && orientation != previous) {
            activity.requestedOrientation = orientation
        }
        onDispose {
            if (activity != null && previous != null && orientation != null && activity.requestedOrientation == orientation) {
                activity.requestedOrientation = previous
            }
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val view = LocalView.current
        val window = (view.parent as? DialogWindowProvider)?.window
        DisposableEffect(window, view) {
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val behavior = controller?.systemBarsBehavior
            val status = WindowInsetsCompat.Type.statusBars()
            val navigation = WindowInsetsCompat.Type.navigationBars()
            val insets = ViewCompat.getRootWindowInsets(view)
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(status or navigation)
            onDispose {
                if (behavior != null) controller.systemBarsBehavior = behavior
                if (insets?.isVisible(status) != false) controller?.show(status)
                if (insets?.isVisible(navigation) != false) controller?.show(navigation)
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) { content() }
    }
}
