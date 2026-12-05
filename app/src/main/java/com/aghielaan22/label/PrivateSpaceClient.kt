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

    suspend fun listen(key: String): JSONObject = request(key, "/space/listen", JSONObject())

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
                val message = when {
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
        val jsonType = "application/json".toMediaType()

        fun hash(value: String) = MessageDigest.getInstance("SHA-256")
            .digest(value.encodeToByteArray()).hex()

        fun ByteArray.hex() = joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}
