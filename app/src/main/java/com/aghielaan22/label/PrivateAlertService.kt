package com.aghielaan22.label

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume

internal object PrivateAlerts {
    const val OPEN_SPACE = "com.aghielaan22.label.OPEN_PRIVATE_SPACE"
    private const val CHANNEL = "private_space_alerts"
    private const val DEVICE = "device"
    private const val ENABLED = "registered"
    private const val CHAT_NOTIFICATION = 7201
    private const val INVITE_NOTIFICATION = 7202
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val registration = Mutex()

    private fun preferences(context: Context) =
        context.getSharedPreferences("label_private_push", Context.MODE_PRIVATE)

    private fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED) &&
            context.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

    fun sync(context: Context, freshToken: String? = null) {
        val app = context.applicationContext
        scope.launch {
            registration.withLock {
                try {
                    if (FirebaseApp.getApps(app).isEmpty()) return@withLock
                    StudioController.init(app)
                    val base = StudioController.baseUrl() ?: return@withLock
                    val client = PrivateSpaceClient(app, base, StudioController.serverKey)
                    val key = client.savedKey() ?: return@withLock
                    val prefs = preferences(app)
                    val device = prefs.getString(DEVICE, null) ?: UUID.randomUUID().toString().also {
                        prefs.edit().putString(DEVICE, it).apply()
                    }
                    val allowed = canNotify(app)
                    val token = if (allowed) freshToken ?: withTimeoutOrNull(10_000L) { currentToken() } else null
                    if (token == null && allowed) return@withLock
                    val enabled = client.registerAlerts(key, device, token)
                    prefs.edit().putBoolean(ENABLED, enabled).apply()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // A later foreground launch can register again.
                }
            }
        }
    }

    suspend fun unregister(context: Context, client: PrivateSpaceClient, key: String) {
        registration.withLock {
            val prefs = preferences(context)
            val device = prefs.getString(DEVICE, null)
            prefs.edit().remove(DEVICE).putBoolean(ENABLED, false).apply()
            clearChat(context)
            context.getSystemService(NotificationManager::class.java)?.cancel(INVITE_NOTIFICATION)
            if (device == null) return@withLock
            try {
                client.registerAlerts(key, device, null)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore any in-flight notifications for this device after local sign-out.
            }
        }
    }

    private suspend fun currentToken(): String? = suspendCancellableCoroutine { continuation ->
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (continuation.isActive) continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }

    fun clearChat(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(CHAT_NOTIFICATION)
    }

    fun show(context: Context, data: Map<String, String>) {
        val prefs = preferences(context)
        if (!prefs.getBoolean(ENABLED, false) || prefs.getString(DEVICE, null) != data["device"] ||
            !canNotify(context)
        ) return
        val chat = when (data["kind"]) {
            "chat" -> true
            "listen" -> false
            else -> return
        }
        if (chat && StudioChat.readingChat && StudioController.isPrivateSession) return

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Private Space", NotificationManager.IMPORTANCE_HIGH)
        )
        val id = if (chat) CHAT_NOTIFICATION else INVITE_NOTIFICATION
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).setAction(OPEN_SPACE)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        manager.notify(
            id, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_label_tile)
                .setContentTitle(if (chat) "Private Space" else "Listen together")
                .setContentText(if (chat) "Your partner sent a message." else "Your partner wants to listen with you.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open).setAutoCancel(true).build()
        )
    }
}

class PrivateAlertService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        PrivateAlerts.sync(this, token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        PrivateAlerts.show(this, message.data)
    }
}
