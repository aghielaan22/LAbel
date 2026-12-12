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
import androidx.compose.ui.platform.LocalUriHandler
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ScrobbleSettings() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val browser = LocalUriHandler.current
    var tokenInput by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val transparent = ListItemDefaults.colors(containerColor = Color.Transparent)

    SettingsGroup("Scrobbling") {
        if (ListenBrainz.isConnected) {
            ListItem(
                colors = transparent,
                headlineContent = { Text("Connected to ListenBrainz") },
                supportingContent = { Text("Signed in as ${ListenBrainz.userName}") }
            )
            SwitchRow(
                title = "Send my listens",
                description = "A song is sent once you've heard about half of it. " +
                        "LAbel also shares what's playing right now.",
                checked = ListenBrainz.enabled
            ) { ListenBrainz.updateEnabled(it) }
            if (ListenBrainz.status.isNotEmpty()) {
                ListItem(
                    colors = transparent,
                    headlineContent = { Text(ListenBrainz.status) }
                )
            }
            TextButton(
                onClick = { ListenBrainz.disconnect() },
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
                    runCatching { browser.openUri("https://listenbrainz.org/login/musicbrainz/?login_hint=login&next=%2Fsettings%2F") }
                        .onFailure { message = "Couldn't open the sign-in page." }
                }) { Text("Sign in to ListenBrainz") }
                TextButton(onClick = {
                    runCatching { browser.openUri("https://listenbrainz.org/login/musicbrainz/?login_hint=register&next=%2Fsettings%2F") }
                        .onFailure { message = "Couldn't open MusicBrainz registration." }
                }) { Text("Create a MusicBrainz account") }
                Row {
                    TextButton(onClick = {
                        runCatching { browser.openUri("https://listenbrainz.org/settings/") }
                            .onFailure { message = "Couldn't open token settings." }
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
                                message = ListenBrainz.connect(tokenInput)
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
}