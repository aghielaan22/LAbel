package com.aghielaan22.label

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import android.content.ClipboardManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ScrobbleSettings() {
    var lastFmOpen by remember { mutableStateOf(false) }
    SettingsGroup("Scrobbling") {
        ListenBrainzControls(ListenBrainz)
        ListItem(
            modifier = Modifier.clickable { lastFmOpen = true },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text("Last.fm") },
            supportingContent = { Text(LastFm.username?.let { "Connected as $it" } ?: "Connect your Last.fm account") }
        )
        SwitchRow("Scrobble music videos", "Use these accounts for eligible music videos in Watch.",
            WatchPreferences.musicScrobbling, onCheckedChange = WatchPreferences::musicScrobbling)
    }
    if (lastFmOpen) LastFmDialog(LastFm) { lastFmOpen = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListenBrainzControls(account: ListenBrainzAccount, watch: Boolean = false) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var tokenInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val transparent = ListItemDefaults.colors(containerColor = Color.Transparent)

    if (account.isConnected) {
        ListItem(
            colors = transparent,
            headlineContent = { Text("Connected to ListenBrainz") },
            supportingContent = { Text("Signed in as ${account.userName}") }
        )
        SwitchRow(
            title = "Send my listens",
            description = if (watch) "Eligible music videos you’ve watched are shared when Watch scrobbling is on."
                else "A song is sent once you've heard about half of it. LAbel also shares what's playing right now.",
            checked = account.enabled
        ) { account.updateEnabled(it) }
        if (account.status.isNotEmpty()) {
            ListItem(
                colors = transparent,
                headlineContent = { Text(account.status) }
            )
        }
        TextButton(
            onClick = { account.disconnect() },
            modifier = Modifier.padding(horizontal = 8.dp)
        ) { Text("Disconnect") }
    } else {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = "Sign in or create a MusicBrainz account, then copy the user token " +
                        "from ListenBrainz settings and return here to connect.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = {
                if (!openAccountPage(context, "https://listenbrainz.org/login/musicbrainz/?login_hint=login&next=%2Fsettings%2F")) {
                    message = "Couldn't open the sign-in page."
                }
            }) { Text("Sign in to ListenBrainz") }
            TextButton(onClick = {
                if (!openAccountPage(context, "https://listenbrainz.org/login/musicbrainz/?login_hint=register&next=%2Fsettings%2F")) {
                    message = "Couldn't open MusicBrainz registration."
                }
            }) { Text("Create a MusicBrainz account") }
            FlowRow {
                TextButton(onClick = {
                    if (!openAccountPage(context, "https://listenbrainz.org/settings/")) {
                        message = "Couldn't open token settings."
                    }
                }) { Text("Get token") }
                TextButton(enabled = !busy, onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    val clip = clipboard?.primaryClip
                    val pasted = if (clip != null && clip.itemCount > 0) {
                        cleanListenBrainzToken(clip.getItemAt(0).text?.toString().orEmpty())
                    } else ""
                    if (pasted.isEmpty()) message = "Copy your ListenBrainz token first."
                    else {
                        tokenInput = pasted.take(256)
                        message = null
                    }
                }) { Text("Paste token") }
            }
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it.take(512); message = null },
                label = { Text("User token") },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )
            message?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Button(
                onClick = {
                    busy = true
                    scope.launch {
                        try {
                            message = account.connect(tokenInput)
                            if (message == null) tokenInput = ""
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy && tokenInput.isNotBlank(),
                modifier = Modifier.padding(top = 8.dp)
            ) { Text(if (busy) "Checking..." else "Connect") }
        }
    }
}

internal fun openAccountPage(context: Context, url: String): Boolean = try {
    // A null custom-tabs session asks the browser to open a tab without binding a service.
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).putExtras(Bundle().apply {
        putBinder("android.support.customtabs.extra.SESSION", null)
    })
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}
