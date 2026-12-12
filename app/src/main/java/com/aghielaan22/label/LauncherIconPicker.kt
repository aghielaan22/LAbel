package com.aghielaan22.label

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private enum class LauncherIcon(val label: String, val preview: Int) {
    Original("Original", R.drawable.ic_label_launcher_foreground),
    Pixel("Pixel Beat", R.drawable.launcher_pixel_art),
    Impressionist("Painted Night", R.drawable.launcher_impressionist_art),
    Retro("Test Press", R.drawable.launcher_retro_art),
    Bauhaus("Cut & Paste", R.drawable.launcher_bauhaus_art),
    Neon("Acid Dial", R.drawable.launcher_neon_art),
    AfterHours("After Hours", R.drawable.launcher_afterhours_art),
    Ink("Risograph", R.drawable.launcher_ink_art),
    Chrome("Ghost Press", R.drawable.launcher_chrome_art),
    Doodle("Doodle Lab", R.drawable.launcher_doodle_art);

    fun component(context: Context) = ComponentName(context, "${MainActivity::class.java.name.substringBeforeLast('.')}.Launcher$name")
}

private fun currentIcon(context: Context): LauncherIcon {
    val manager = context.packageManager
    return LauncherIcon.entries.firstOrNull {
        manager.getComponentEnabledSetting(it.component(context)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } ?: LauncherIcon.Original
}

private fun setIcon(context: Context, target: LauncherIcon) {
    val manager = context.packageManager
    val flags = PackageManager.DONT_KILL_APP
    val desired = listOf(target) + LauncherIcon.entries.filterNot { it == target }
    val changes = desired.mapNotNull { icon ->
        val component = icon.component(context)
        val state = when {
            icon == target && icon == LauncherIcon.Original -> PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            icon == target -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        val previous = manager.getComponentEnabledSetting(component)
        if (previous == state || (previous == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                icon != LauncherIcon.Original && state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        ) null else component to state
    }
    if (changes.isEmpty()) return
    if (Build.VERSION.SDK_INT >= 33) {
        manager.setComponentEnabledSettings(changes.map { (component, state) ->
            PackageManager.ComponentEnabledSetting(component, state, flags)
        })
    } else {
        // Enable the chosen entry first so a launcher can always open the app during the switch.
        changes.forEach { (component, state) -> manager.setComponentEnabledSetting(component, state, flags) }
    }
}

@Composable
internal fun LauncherIconPicker() {
    val context = LocalContext.current
    var selection by remember { mutableStateOf(currentIcon(context)) }
    var error by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("App icon", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(LauncherIcon.entries, key = { it.name }) { icon ->
                FilterChip(selected = selection == icon, onClick = {
                    error = runCatching { setIcon(context, icon) }.isFailure
                    if (!error) selection = icon
                }, label = {
                    Column(
                        Modifier.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val scale = if (icon == LauncherIcon.Original) 1f else 1.5f
                        Image(
                            painter = painterResource(icon.preview),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(14.dp))
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                        )
                        Text(icon.label)
                    }
                })
            }
        }
        if (error) {
            Text("Couldn't change the launcher icon. Try again.", color = MaterialTheme.colorScheme.error)
        } else {
            Text("Your launcher may take a moment to refresh.", style = MaterialTheme.typography.bodySmall)
        }
    }
}
