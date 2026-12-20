package com.aghielaan22.label

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

internal val LastFm = LastFmAccount("lastfm_private")
internal val WatchLastFm = LastFmAccount("watch_lastfm_private")

internal class LastFmAccount(private val prefsName: String) {
    private data class Session(val key: String, val secret: String, val sessionKey: String, val username: String)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val client = OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).build()
    private var prefs: android.content.SharedPreferences? = null
    @Volatile private var session: Session? = null
    var username by mutableStateOf<String?>(null)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val data = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        prefs = data
        val user = data.getString("user", null) ?: return
        val key = data.getString("key", null) ?: return
        val secret = data.getString("secret", null) ?: return
        val sessionKey = data.getString("session", null) ?: return
        session = Session(key, secret, sessionKey, user)
        username = user
    }

    suspend fun token(key: String, secret: String): String = runInterruptible(Dispatchers.IO) {
        request(key, secret, mapOf("method" to "auth.getToken"), post = false).getString("token")
    }

    suspend fun connect(key: String, secret: String, token: String) {
        val signedIn = runInterruptible(Dispatchers.IO) {
            val reply = request(key, secret, mapOf("method" to "auth.getSession", "token" to token), post = false)
                .getJSONObject("session")
            Session(key, secret, reply.getString("key"), reply.getString("name"))
        }
        prefs?.edit()?.putString("user", signedIn.username)?.putString("key", key)?.putString("secret", secret)
            ?.putString("session", signedIn.sessionKey)?.apply()
        session = signedIn
        username = signedIn.username
    }

    fun disconnect() {
        session = null
        username = null
        prefs?.edit()?.clear()?.apply()
    }

    fun scrobble(song: Song, startedAt: Long) {
        val current = session ?: return
        val artist = song.artist.trim().removeSuffix(" - Topic")
        if (artist.isBlank() || artist == "Unknown artist" || song.title.isBlank()) return
        scope.launch {
            if (session !== current) return@launch
            watchRequest {
                request(current.key, current.secret, mapOf(
                    "method" to "track.scrobble", "artist" to artist, "track" to song.title,
                    "timestamp" to startedAt.toString(), "sk" to current.sessionKey
                ), post = true)
            }
        }
    }

    private fun request(key: String, secret: String, params: Map<String, String>, post: Boolean): JSONObject {
        require(key.matches(Regex("[a-fA-F0-9]{32}")) && secret.matches(Regex("[a-fA-F0-9]{32}")))
        val data = (params + ("api_key" to key)).toSortedMap()
        val digest = MessageDigest.getInstance("MD5").digest(
            (data.entries.joinToString("") { it.key + it.value } + secret).toByteArray(Charsets.UTF_8)
        ).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val all = data + mapOf("api_sig" to digest, "format" to "json")
        val base = okhttp3.HttpUrl.Builder().scheme("https").host("ws.audioscrobbler.com")
            .addPathSegment("2.0").addPathSegment("")
        val req = if (post) {
            val form = FormBody.Builder()
            all.forEach { (name, value) -> form.add(name, value) }
            Request.Builder().url(base.build()).post(form.build()).build()
        } else {
            all.forEach { (name, value) -> base.addQueryParameter(name, value) }
            Request.Builder().url(base.build()).build()
        }
        return client.newCall(req).execute().use { response ->
            val json = JSONObject(response.body.string())
            if (!response.isSuccessful || json.has("error")) {
                throw IllegalStateException("Last.fm could not complete the request.")
            }
            json
        }
    }
}
