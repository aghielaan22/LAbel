package com.aghielaan22.label

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

internal val ListenBrainz = ListenBrainzAccount("label_scrobble")
internal val WatchListenBrainz = ListenBrainzAccount("watch_scrobble") { WatchPreferences.musicScrobbling }

internal class ListenBrainzAccount(
    private val prefsName: String,
    private val maySubmit: () -> Boolean = { true }
) {

    private companion object {
        private const val BASE = "https://api.listenbrainz.org/1"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER = "user"
        private const val KEY_PENDING = "pending"
        private const val MAX_PENDING = 300
    }
    private var userAgent = "LAbel (https://github.com/aghielaan22/LAbel)"

    private val client = OkHttpClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val api = Mutex()
    private var nextRequestAt = 0L
    private var session = 0
    private val jsonType = "application/json".toMediaType()
    private var prefs: SharedPreferences? = null

    var enabled by mutableStateOf(false)
        private set

    private var token by mutableStateOf("")

    var userName by mutableStateOf<String?>(null)
        private set

    var status by mutableStateOf("")
        private set

    val isConnected: Boolean get() = userName != null && token.isNotBlank()

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        if (!version.isNullOrBlank()) userAgent = "LAbel/$version (https://github.com/aghielaan22/LAbel)"
        prefs = p
        enabled = p.getBoolean(KEY_ENABLED, false)
        token = p.getString(KEY_TOKEN, "") ?: ""
        userName = p.getString(KEY_USER, null)
        if (enabled && isConnected) retryPending()
    }

    /** Checks a token with ListenBrainz. Returns an error message, or null on success. */
    suspend fun connect(newToken: String): String? = api.withLock {
        val t = cleanListenBrainzToken(newToken)
        if (t.isEmpty()) return@withLock "Paste your user token first."
        if (!t.matches(Regex("[A-Za-z0-9_-]{8,256}"))) {
            return@withLock "Copy just the user token from ListenBrainz settings."
        }
        try {
            val startingSession = session
            waitForRequest()
            val request = request("/validate-token", t).get().build()
            val (code, json) = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    response.code to if (response.isSuccessful) {
                        JSONObject(response.body?.string().orEmpty())
                    } else null
                }
            }
            if (startingSession != session) return@withLock "The account changed. Try connecting again."
            if (code == 401 || code == 403) return@withLock "That token wasn't accepted."
            if (json == null) return@withLock "ListenBrainz returned error ${code}. Try again."
            val name = json.optString("user_name")
            if (!json.optBoolean("valid") || name.isBlank()) return@withLock "That token wasn't accepted."

            val editor = prefs?.edit()
            if (!name.equals(userName, ignoreCase = true)) editor?.remove(KEY_PENDING)
            session++
            token = t
            userName = name
            enabled = true
            status = ""
            editor?.putString(KEY_TOKEN, t)?.putString(KEY_USER, name)
                ?.putBoolean(KEY_ENABLED, true)?.apply()
            retryPending()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Couldn't reach ListenBrainz. Check your connection."
        }
    }

    fun disconnect() {
        session++
        token = ""
        userName = null
        enabled = false
        status = ""
        prefs?.edit()?.clear()?.apply()
    }

    fun updateEnabled(value: Boolean) {
        if (enabled == value) return
        session++
        enabled = value
        prefs?.edit()?.putBoolean(KEY_ENABLED, value)?.apply()
        if (value) retryPending()
    }

    fun submitNowPlaying(song: Song) {
        if (!enabled || !isConnected || !maySubmit()) return
        val revision = session
        scope.launch { api.withLock { post(revision, "playing_now", listOf(payload(song, null))) } }
    }

    fun submitListen(song: Song, listenedAtSeconds: Long) {
        if (!enabled || !isConnected || !maySubmit()) return
        val revision = session
        scope.launch {
            api.withLock {
                val item = payload(song, listenedAtSeconds)
                val code = post(revision, "single", listOf(item))
                if (!isCurrent(revision)) return@withLock
                when {
                    code in 200..299 -> {
                        status = "Last sent: ${song.title}"
                        flushPending(revision)
                    }
                    retryable(code) -> {
                        addPending(item)
                        status = "Waiting to retry scrobbling"
                    }
                    else -> status = "ListenBrainz refused a listen (code ${code})"
                }
            }
        }
    }

    fun retryPending() {
        if (!enabled || !isConnected || !maySubmit()) return
        val revision = session
        scope.launch { api.withLock { flushPending(revision) } }
    }

    private fun isCurrent(revision: Int) = revision == session && enabled && isConnected && maySubmit()

    private fun request(path: String, authorization: String) = Request.Builder()
        .url(BASE + path)
        .header("Authorization", "Token $authorization")
        .header("User-Agent", userAgent)

    private suspend fun waitForRequest() {
        delay((nextRequestAt - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        nextRequestAt = SystemClock.elapsedRealtime() + 1_100
    }

    // ---- Internals ----

    private fun payload(song: Song, listenedAt: Long?): JSONObject {
        val info = JSONObject().apply {
            put("media_player", "LAbel")
            put("submission_client", "LAbel")
            put("music_service", "youtube.com")
            put("origin_url", song.id)
        }
        val metadata = JSONObject().apply {
            put("artist_name", song.artist.removeSuffix(" - Topic"))
            put("track_name", song.title)
            put("additional_info", info)
        }
        return JSONObject().apply {
            if (listenedAt != null) put("listened_at", listenedAt)
            put("track_metadata", metadata)
        }
    }

    private suspend fun post(revision: Int, listenType: String, items: List<JSONObject>): Int {
        if (!isCurrent(revision)) return 0
        waitForRequest()
        if (!isCurrent(revision)) return 0
        val body = JSONObject().put("listen_type", listenType).put("payload", JSONArray(items))
        val request = request("/submit-listens", token)
            .post(body.toString().toRequestBody(jsonType))
            .build()
        return try {
            val (code, retryAfter) = withContext(Dispatchers.IO) {
                client.newCall(request).execute().use { response ->
                    response.code to response.header("X-RateLimit-Reset-In")?.toLongOrNull()
                }
            }
            if (code == 429 && retryAfter != null) {
                nextRequestAt = maxOf(nextRequestAt, SystemClock.elapsedRealtime() + retryAfter.coerceIn(0, 600) * 1_000)
            }
            code
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    private fun retryable(code: Int) = code == 0 || code == 429 || code >= 500

    private fun addPending(item: JSONObject) {
        val p = prefs ?: return
        val array = try {
            JSONArray(p.getString(KEY_PENDING, "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
        array.put(item)
        val trimmed = JSONArray()
        val start = maxOf(0, array.length() - MAX_PENDING)
        for (i in start until array.length()) trimmed.put(array.get(i))
        p.edit().putString(KEY_PENDING, trimmed.toString()).apply()
    }

    private suspend fun flushPending(revision: Int) {
        if (!isCurrent(revision)) return
        val p = prefs ?: return
        val array = try {
            JSONArray(p.getString(KEY_PENDING, "[]"))
        } catch (e: Exception) {
            return
        }
        if (array.length() == 0) return

        val batch = (0 until minOf(array.length(), 100)).map { array.getJSONObject(it) }
        val code = post(revision, "import", batch)
        if (isCurrent(revision) && code in 200..299) {
            val rest = JSONArray()
            for (i in batch.size until array.length()) rest.put(array.get(i))
            p.edit().putString(KEY_PENDING, rest.toString()).apply()
        }
    }
}

internal fun cleanListenBrainzToken(value: String): String {
    val stripped = value.filterNot { it.category == CharCategory.FORMAT }.trim()
    val token = stripped.replaceFirst(Regex("""^Token\s+""", RegexOption.IGNORE_CASE), "")
    return token.trim().trim('"', 39.toChar(), '`').trim()
}
