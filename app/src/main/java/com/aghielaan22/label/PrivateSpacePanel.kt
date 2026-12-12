package com.aghielaan22.label

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun rememberPrivateSpaceClient(): PrivateSpaceClient? {
    val context = LocalContext.current.applicationContext
    val relayUrl = StudioController.baseUrl() ?: return null
    val relayKey = StudioController.serverKey
    return remember(context, relayUrl, relayKey) { PrivateSpaceClient(context, relayUrl, relayKey) }
}

@Composable
internal fun PrivateSpacePanel() {
    val client = rememberPrivateSpaceClient() ?: return
    key(client.relayUrl, client.relayKey) { PrivateSpaceContent(client) }
}

@Composable
private fun PrivateSpaceContent(client: PrivateSpaceClient) {
    val app = LocalContext.current.applicationContext
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var initializing by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryKey by remember { mutableStateOf<String?>(null) }
    var space by remember { mutableStateOf<PrivateSpace?>(null) }
    var showKey by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    var inviteInput by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    suspend fun runAction(action: suspend () -> Unit) {
        busy = true
        error = null
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.localizedMessage ?: "Couldn't complete that Private Space action."
        } finally {
            busy = false
        }
    }

    fun launchAction(action: suspend () -> Unit) {
        if (!busy) scope.launch { runAction(action) }
    }

    LaunchedEffect(client) {
        runAction {
            recoveryKey = client.savedKey()
            space = recoveryKey?.let { client.load(it) }
        }
        initializing = false
    }

    LaunchedEffect(client, recoveryKey, space?.hasPartner) {
        if (recoveryKey != null && space?.hasPartner == true) PrivateAlerts.sync(app)
    }

    SettingsGroup("Private Space for Two") {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val signedInKey = recoveryKey
            val currentSpace = space
            when {
                initializing -> Text("Opening Private Space…")

                signedInKey == null -> {
                    Text(
                        "Create an account on this Studio relay, or restore yours with your recovery key.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(enabled = !busy, onClick = {
                        launchAction {
                            val newKey = client.newKey()
                            space = client.load(newKey)
                            client.saveKey(newKey)
                            recoveryKey = newKey
                            showKey = true
                        }
                    }) { Text("Create account") }
                    OutlinedTextField(
                        value = recoveryInput,
                        onValueChange = { recoveryInput = it.take(80) },
                        label = { Text("Recovery key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val restoredKey = client.normalizeKey(recoveryInput)
                    OutlinedButton(enabled = !busy && restoredKey != null, onClick = {
                        val key = restoredKey ?: return@OutlinedButton
                        launchAction {
                            space = client.load(key)
                            client.saveKey(key)
                            recoveryKey = key
                            recoveryInput = ""
                        }
                    }) { Text("Sign in") }
                }

                currentSpace == null -> {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("Space name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(enabled = !busy && name.isNotBlank(), onClick = {
                        launchAction { space = client.create(signedInKey, name) }
                    }) { Text("Create a space") }
                    OutlinedTextField(
                        value = inviteInput,
                        onValueChange = { inviteInput = it.take(60) },
                        label = { Text("Partner invite code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(enabled = !busy && inviteInput.isNotBlank(), onClick = {
                        launchAction {
                            space = client.join(signedInKey, inviteInput)
                            inviteInput = ""
                        }
                    }) { Text("Join your partner") }
                }

                else -> {
                    Text(currentSpace.name, style = MaterialTheme.typography.titleLarge)
                    if (currentSpace.hasPartner) {
                        val publicStudioActive = StudioController.active && !StudioController.isPrivateSession
                        if (publicStudioActive) Text("Leave your current Studio before listening here.")
                        Button(enabled = !busy && !publicStudioActive, onClick = {
                            launchAction {
                                val session = client.listen(signedInKey)
                                StudioController.openPrivateStudio(
                                    session.getString("code"),
                                    session.getBoolean("isHost"),
                                    client,
                                    signedInKey
                                )
                            }
                        }) { Text("Listen together") }
                    } else if (currentSpace.isOwner) {
                        Text("Waiting for your partner to join.")
                        currentSpace.invite?.let { invite ->
                            OutlinedButton(enabled = !busy, onClick = {
                                clipboard.setText(AnnotatedString(invite))
                                StudioController.showNotice("Partner invite copied.")
                            }) { Text("Copy partner invite") }
                        }
                        OutlinedButton(enabled = !busy, onClick = {
                            launchAction { space = client.invite(signedInKey) }
                        }) { Text(if (currentSpace.invite == null) "Create partner invite" else "Generate a new invite") }
                        Text("The code can be used once and expires after 24 hours.")
                    }
                }
            }

            if (signedInKey != null && !initializing) {
                TextButton(enabled = !busy, onClick = {
                    launchAction { space = client.load(signedInKey) }
                }) { Text("Refresh space") }
                TextButton(enabled = !busy, onClick = { showKey = true }) { Text("Show recovery key") }
                TextButton(enabled = !busy, onClick = { confirmSignOut = true }) { Text("Sign out") }
            }
            if (busy && !initializing) Text("Connecting…")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }

    val mediaKey = recoveryKey
    if (mediaKey != null && space != null) {
        key(client, mediaKey) {
            if (space?.hasPartner == true) {
                SavedStudiosPanel(client, mediaKey)
                SpaceMixtapePanel(client, mediaKey)
                SpacePairPanel(client, mediaKey)
            }
            SpaceMediaPanel(client, mediaKey)
        }
    }

    if (showKey) recoveryKey?.let { secret ->
        AlertDialog(
            onDismissRequest = { showKey = false },
            title = { Text("Your recovery key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Save this in a password manager. It gives access to your account on this relay.")
                    SelectionContainer { Text(secret) }
                }
            },
            confirmButton = { TextButton(onClick = { showKey = false }) { Text("Done") } }
        )
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out of Private Space?") },
            text = { Text("You’ll need your recovery key to reopen your space on this relay.") },
            dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    launchAction {
                        recoveryKey?.let { PrivateAlerts.unregister(app, client, it) }
                        client.forgetKey()
                        space = null
                        recoveryKey = null
                    }
                }) { Text("Sign out") }
            }
        )
    }
}
