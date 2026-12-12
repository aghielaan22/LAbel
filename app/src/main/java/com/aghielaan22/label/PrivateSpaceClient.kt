package com.aghielaan22.label

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

internal const val SPACE_MEDIA_BYTES = 1024 * 1024

internal data class SpaceMediaItem(val id: String, val title: String)
internal data class SpaceMedia(
    val photos: List<SpaceMediaItem>,
    val voices: List<SpaceMediaItem>,
    val cover: String?
)

internal data class SpaceMixtapeTrack(
    val id: String,
    val videoId: String,
    val song: Song,
    val note: String
)

internal data class SavedStudio(
    val id: String, val title: String, val note: String, val createdAt: Long, val tracks: List<Song>
)

internal data class PairDj(val tracks: List<SpaceMixtapeTrack>, val yourTurn: Boolean)
internal data class PairBlend(val mine: List<String>, val partner: List<String>)
internal data class DuetTake(
    val id: String,
    val song: Song,
    val name: String,
    val cueMs: Long,
    val replyTo: String?,
    val mine: Boolean
)

internal data class PrivateSpace(
    val name: String,
    val isOwner: Boolean,
    val hasPartner: Boolean,
    val invite: String?
)

internal class PrivateSpaceClient(
    context: Context,
    val relayUrl: String,
    val relayKey: String
) {
    private val accountFile = AtomicFile(File(context.noBackupFilesDir, "space-" + hash(relayUrl)))
    private val validKey = Regex("[0-9a-f]{64}")

    suspend fun savedKey(): String? = withContext(Dispatchers.IO) {
        if (!accountFile.baseFile.exists() && !File(accountFile.baseFile.path + ".bak").exists()) null
        else accountFile.readFully().decodeToString().takeIf(validKey::matches)
    }

    fun newKey(): String = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()

    suspend fun saveKey(key: String) = withContext(Dispatchers.IO) {
        val output = accountFile.startWrite()
        try {
            output.write(key.encodeToByteArray())
            accountFile.finishWrite(output)
        } catch (e: IOException) {
            accountFile.failWrite(output)
            throw e
        }
    }

    suspend fun forgetKey() = withContext(Dispatchers.IO) {
        accountFile.delete()
        if (accountFile.baseFile.exists()) throw IOException("Couldn't remove the saved key.")
    }

    fun normalizeKey(input: String): String? = input.trim().lowercase().takeIf(validKey::matches)

    suspend fun load(key: String): PrivateSpace? = request(key, "/space").space()

    suspend fun create(key: String, name: String): PrivateSpace =
        requireNotNull(request(key, "/space/create", JSONObject().put("name", name)).space())

    suspend fun join(key: String, code: String): PrivateSpace =
        requireNotNull(request(key, "/space/join", JSONObject().put("code", code)).space())

    suspend fun invite(key: String): PrivateSpace =
        requireNotNull(request(key, "/space/invite", JSONObject()).space())

    suspend fun registerAlerts(key: String, device: String, token: String?): Boolean =
        request(key, "/space/push", JSONObject().put("device", device).put("token", token ?: JSONObject.NULL))
            .optBoolean("enabled")

    suspend fun listen(key: String): JSONObject = request(key, "/space/listen", JSONObject())

    suspend fun mixtape(key: String): List<SpaceMixtapeTrack> =
        request(key, "/space/mixtape").mixtape()

    suspend fun saveMixtapeTrack(
        key: String,
        song: Song,
        note: String
    ): List<SpaceMixtapeTrack> {
        val videoId = YouTubeArtworkKey.fromUrl(song.id)
            ?: throw IOException("Choose a YouTube song from the player.")
        val input = JSONObject()
            .put("videoId", videoId)
            .put("title", song.title.take(200))
            .put("artist", song.artist.take(200))
            .put("note", note)
        return request(key, "/space/mixtape", input).mixtape()
    }

    suspend fun removeMixtapeTrack(key: String, id: String): List<SpaceMixtapeTrack> =
        withContext(Dispatchers.IO) {
            val url = (relayUrl + "/space/mixtape").toHttpUrl()
                .newBuilder().addPathSegment(id).build()
            JSONObject(exchange(key, url.toString(), "DELETE").decodeToString()).mixtape()
        }

    suspend fun pairDj(key: String, pick: Song? = null, clearAfter: String? = null): PairDj {
        val input = when {
            pick != null -> pick.pairTrack()
            clearAfter != null -> JSONObject().put("reset", true).put("lastId", clearAfter)
            else -> null
        }
        val result = request(key, "/space/pair/dj", input)
        return PairDj(result.mixtape(), result.getBoolean("yourTurn"))
    }

    suspend fun pairBlend(key: String, artists: List<String>? = null): PairBlend {
        val result = request(key, "/space/pair/blend", artists?.let { JSONObject().put("artists", JSONArray(it)) })
        fun names(field: String) = result.getJSONArray(field).let { array ->
            List(array.length()) { array.getString(it) }
        }
        return PairBlend(names("mine"), names("partner"))
    }

    suspend fun duetTakes(key: String): List<DuetTake> = request(key, "/space/pair/duet").takes()

    suspend fun uploadDuet(
        key: String, song: Song, cueMs: Long, replyTo: String?, name: String, audio: ByteArray
    ): List<DuetTake> = withContext(Dispatchers.IO) {
        val track = song.pairTrack()
        val url = (relayUrl + "/space/pair/duet").toHttpUrl().newBuilder()
            .addQueryParameter("videoId", track.getString("videoId"))
            .addQueryParameter("title", track.getString("title"))
            .addQueryParameter("artist", track.getString("artist"))
            .addQueryParameter("cueMs", cueMs.toString())
            .addQueryParameter("name", name)
            .apply { if (replyTo != null) addQueryParameter("replyTo", replyTo) }
            .build()
        val body = audio.toRequestBody("audio/mp4".toMediaType())
        JSONObject(exchange(key, url.toString(), "POST", body).decodeToString()).takes()
    }

    suspend fun readDuet(key: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        exchange(key, duetUrl(id))
    }

    suspend fun deleteDuet(key: String, id: String): List<DuetTake> = withContext(Dispatchers.IO) {
        JSONObject(exchange(key, duetUrl(id), "DELETE").decodeToString()).takes()
    }

    private fun duetUrl(id: String): String =
        (relayUrl + "/space/pair/duet").toHttpUrl().newBuilder().addPathSegment(id).build().toString()

    private fun Song.pairTrack(): JSONObject = JSONObject()
        .put("videoId", YouTubeArtworkKey.fromUrl(id) ?: throw IOException("Choose a YouTube song first."))
        .put("title", title.take(200))
        .put("artist", artist.take(200))

    private fun JSONObject.takes(): List<DuetTake> {
        val array = getJSONArray("takes")
        return List(array.length()) { index ->
            val take = array.getJSONObject(index)
            DuetTake(
                take.getString("id"), take.pairSong(), take.getString("name"), take.getLong("cueMs"),
                if (take.isNull("replyTo")) null else take.getString("replyTo"), take.getBoolean("mine")
            )
        }
    }

    private fun JSONObject.pairSong(): Song {
        val id = getString("videoId")
        if (!youtubeVideoId.matches(id)) throw IOException("The relay sent an invalid song.")
        return Song(
            "https://www.youtube.com/watch?v=$id", getString("title"), getString("artist"),
            "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        )
    }

    suspend fun media(key: String): SpaceMedia = request(key, "/space/media").media()

    suspend fun uploadMedia(
        key: String,
        kind: String,
        title: String,
        bytes: ByteArray
    ): SpaceMedia = withContext(Dispatchers.IO) {
        val url = (relayUrl + "/space/media/" + kind).toHttpUrl().newBuilder()
            .addQueryParameter("title", title).build().toString()
        val type = if (kind == "photo") "image/jpeg" else "audio/mp4"
        val body = bytes.toRequestBody(type.toMediaType())
        JSONObject(exchange(key, url, "POST", body).decodeToString()).media()
    }

    suspend fun readMedia(key: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        exchange(key, relayUrl + "/space/media/file/" + id)
    }

    suspend fun deleteMedia(key: String, id: String): SpaceMedia = withContext(Dispatchers.IO) {
        JSONObject(exchange(key, relayUrl + "/space/media/file/" + id, "DELETE").decodeToString()).media()
    }

    suspend fun arrangePhotos(key: String, ids: List<String>, cover: String?): SpaceMedia =
        withContext(Dispatchers.IO) {
            val body = JSONObject().put("ids", JSONArray(ids)).put("cover", cover)
                .toString().toRequestBody(jsonType)
            JSONObject(exchange(key, relayUrl + "/space/media/photo-order", "PUT", body)
                .decodeToString()).media()
        }

    suspend fun studios(key: String): List<SavedStudio> = request(key, "/space/sessions").savedStudios()

    suspend fun saveStudio(key: String, code: String, title: String, note: String): SavedStudio =
        request(key, "/space/sessions", JSONObject().put("code", code).put("title", title).put("note", note))
            .getJSONObject("session").savedStudio()

    suspend fun removeStudio(key: String, id: String): List<SavedStudio> = withContext(Dispatchers.IO) {
        val url = (relayUrl + "/space/sessions").toHttpUrl().newBuilder().addPathSegment(id).build()
        JSONObject(exchange(key, url.toString(), "DELETE").decodeToString()).savedStudios()
    }

    private fun JSONObject.savedStudios(): List<SavedStudio> {
        val entries = getJSONArray("sessions")
        return List(entries.length()) { entries.getJSONObject(it).savedStudio() }
    }

    private fun JSONObject.savedStudio() = SavedStudio(
        getString("id"), getString("title"), getString("note"), getLong("createdAt"), parseSongs(getJSONArray("tracks"))
    )

    private suspend fun request(key: String, path: String, input: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val body = input?.toString()?.toRequestBody(jsonType)
            val method = if (body == null) "GET" else "POST"
            JSONObject(exchange(key, relayUrl + path, method, body).decodeToString())
        }

    private fun exchange(key: String, url: String, method: String = "GET", body: RequestBody? = null): ByteArray {
        val builder = Request.Builder().url(url).method(method, body)
            .header("Authorization", "Bearer $key")
        if (relayKey.isNotBlank()) builder.header("X-Studio-Key", relayKey)
        return http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                val error = runCatching {
                    JSONObject(response.body?.string().orEmpty()).optString("error").takeIf { it.isNotBlank() }
                }.getOrNull()
                val missingMedia = response.code == 404 && url.contains("/space/media") &&
                    (error == null || error == "Private Space action not found.")
                val missingMixtape = response.code == 404 && url.contains("/space/mixtape") &&
                    (error == null || error == "Private Space action not found.")
                val missingSessions = response.code == 404 && url.contains("/space/sessions") &&
                    (error == null || error == "Private Space action not found.")
                val message = when {
                    missingSessions -> "Deploy the 1.2.2 Studio relay to save sessions."
                    missingMixtape -> "Update your Studio relay to use Our Mixtape."
                    missingMedia -> "Deploy the Photo Wall and Recordings update to your Studio relay."
                    error != null -> error
                    response.code == 404 -> "Update your Studio relay to enable Private Space."
                    else -> "Private Space couldn't connect. Check your relay settings."
                }
                throw IOException(message)
            }
            val source = response.body?.source() ?: throw IOException("The relay sent an empty response.")
            if (source.request(SPACE_MEDIA_BYTES.toLong() + 1)) throw IOException("The file is too large.")
            source.readByteArray()
        }
    }

    private fun JSONObject.mixtape(): List<SpaceMixtapeTrack> {
        val tracks = getJSONArray("tracks")
        return List(tracks.length()) { index ->
            val track = tracks.getJSONObject(index)
            SpaceMixtapeTrack(
                track.getString("id"), track.getString("videoId"), track.pairSong(), track.getString("note")
            )
        }
    }

    private fun JSONObject.media(): SpaceMedia = SpaceMedia(
        photos = getJSONArray("photos").mediaItems(),
        voices = getJSONArray("voices").mediaItems(),
        cover = if (isNull("cover")) null else getString("cover")
    )

    private fun JSONArray.mediaItems() = (0 until length()).map { index ->
        val item = getJSONObject(index)
        SpaceMediaItem(item.getString("id"), item.getString("title"))
    }

    private fun JSONObject.space(): PrivateSpace? =
        optJSONObject("space")?.let {
            PrivateSpace(
                it.getString("name"),
                it.getBoolean("isOwner"),
                it.getBoolean("hasPartner"),
                it.optString("invite").takeIf { _ -> !it.isNull("invite") }
            )
        }

    private companion object {
        val http = OkHttpClient.Builder().followRedirects(false).build()
        val youtubeVideoId = Regex("[A-Za-z0-9_-]{11}")
        val jsonType = "application/json".toMediaType()

        fun hash(value: String) = MessageDigest.getInstance("SHA-256")
            .digest(value.encodeToByteArray()).hex()

        fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}
