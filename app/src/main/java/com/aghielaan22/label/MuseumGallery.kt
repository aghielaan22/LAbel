package com.aghielaan22.label

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit

internal data class GalleryPainting(val title: String, val artist: String, val url: String, val museum: String, val page: String)
internal data class MuseumWork(val title: String, val detail: String, val page: String)

internal object MuseumGallery {
    val artists = listOf(
        "Vincent van Gogh", "Pablo Picasso", "Claude Monet", "Georges Seurat", "Pierre-Auguste Renoir",
        "Katsushika Hokusai", "Utagawa Hiroshige", "Egon Schiele", "Käthe Kollwitz", "Wassily Kandinsky",
        "Aubrey Beardsley", "Alphonse Mucha", "Henri Matisse", "Ernst Ludwig Kirchner",
        "Georgia O'Keeffe", "Jean-Michel Basquiat"
    )

    fun featured(artist: String): List<MuseumWork> = when (artist) {
        "Pablo Picasso" -> listOf(
            MuseumWork("Les Demoiselles d’Avignon", "1907 · MoMA", "https://www.moma.org/collection/works/79766"),
            MuseumWork("The Tragedy", "1903 · National Gallery of Art", "https://www.nga.gov/artworks/46671-tragedy"),
            MuseumWork("Family of Saltimbanques", "1905 · National Gallery of Art", "https://www.nga.gov/artworks/46665-family-saltimbanques"),
            MuseumWork("Saltimbanque in Profile", "1905 · The Met", "https://www.metmuseum.org/art/collection/search/483408")
        )
        "Jean-Michel Basquiat" -> listOf(
            MuseumWork("Horn Players", "1983 · The Broad", "https://www.thebroad.org/art/jean-michel-basquiat/horn-players"),
            MuseumWork("Untitled", "1981 · The Broad", "https://www.thebroad.org/art/jean-michel-basquiat/untitled"),
            MuseumWork("More from Basquiat", "Artist collection · The Broad", "https://www.thebroad.org/art/jean-michel-basquiat")
        )
        else -> emptyList()
    }

    fun artistPage(artist: String): String = "https://www.artic.edu/collection".toHttpUrl().newBuilder()
        .addQueryParameter("query", artist).build().toString()

    private val http = OkHttpClient.Builder().callTimeout(7, TimeUnit.SECONDS).build()
    private const val chicago = "https://api.artic.edu/api/v1/artworks"
    private const val met = "https://collectionapi.metmuseum.org/public/collection/v1"
    private const val fields = "id,title,artist_title,image_id,is_public_domain"
    private val imageId = Regex("[a-f0-9-]{36}")

    private fun normalized(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)

    private fun byArtist(credit: String, artist: String) =
        normalized(credit).contains(normalized(artist)) ||
            normalized(credit).contains(normalized(artist.substringAfter(' ')))

    private fun read(url: HttpUrl): JSONObject {
        val request = Request.Builder().url(url).header("User-Agent", "LAbel (https://github.com/aghielaan22/LAbel)").build()
        return http.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Museum request failed" }
            JSONObject(checkNotNull(response.body).string())
        }
    }

    private fun chicagoRecords(url: HttpUrl, artist: String): List<GalleryPainting> {
        val result = read(url)
        val iiif = result.optJSONObject("config")?.optString("iiif_url")?.toHttpUrlOrNull()
            ?.takeIf { it.isHttps && it.host == "www.artic.edu" } ?: "https://www.artic.edu/iiif/2".toHttpUrl()
        val data = result.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { index ->
            val item = data.optJSONObject(index) ?: return@mapNotNull null
            val image = item.optString("image_id")
            val credit = item.optString("artist_title")
            val title = item.optString("title")
            val id = item.optInt("id")
            if (!item.optBoolean("is_public_domain") || !image.matches(imageId) ||
                !byArtist(credit, artist) || id < 1 || title.isBlank()
            ) return@mapNotNull null
            val urlValue = iiif.newBuilder().addPathSegments("$image/full/843,/0/default.jpg").build()
            GalleryPainting(title, credit, urlValue.toString(), "Art Institute of Chicago", "https://www.artic.edu/artworks/$id")
        }
    }

    private fun chicagoSearch(artist: String): List<GalleryPainting> {
        val params = JSONObject().put("q", artist)
            .put("query", JSONObject().put("term", JSONObject().put("is_public_domain", true)))
            .put("fields", fields).put("limit", 40)
        val search = "$chicago/search".toHttpUrl().newBuilder().addQueryParameter("params", params.toString()).build()
        return chicagoRecords(search, artist)
    }

    private suspend fun metSearch(artist: String): List<GalleryPainting> = coroutineScope {
        val search = "$met/search".toHttpUrl().newBuilder().addQueryParameter("q", artist)
            .addQueryParameter("artistOrCulture", "true").addQueryParameter("hasImages", "true").build()
        val ids = runInterruptible(Dispatchers.IO) { read(search).optJSONArray("objectIDs") } ?: return@coroutineScope emptyList()
        (0 until minOf(ids.length(), 8)).chunked(4).flatMap { batch ->
            batch.map { index ->
                async {
                    val id = ids.optInt(index)
                    val item = attempt { runInterruptible(Dispatchers.IO) { read("$met/objects/$id".toHttpUrl()) } }
                        ?: return@async null
                    val image = item.optString("primaryImage").ifBlank { item.optString("primaryImageSmall") }
                        .toHttpUrlOrNull()?.takeIf { it.isHttps && it.host == "images.metmuseum.org" }
                    val credit = item.optString("artistDisplayName")
                    val title = item.optString("title")
                    if (!item.optBoolean("isPublicDomain") || image == null ||
                        !byArtist(credit, artist) || title.isBlank()) return@async null
                    GalleryPainting(title, credit, image.toString(), "The Met", "https://www.metmuseum.org/art/collection/search/$id")
                }
            }.awaitAll().filterNotNull()
        }
    }

    private suspend fun <T> attempt(load: suspend () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    suspend fun cached(context: Context, artist: String): List<GalleryPainting> = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences("museum_catalog", Context.MODE_PRIVATE)
        val raw = prefs.getString(artist, null) ?: return@withContext emptyList()
        runCatching {
            val list = JSONArray(raw)
            List(list.length()) { index ->
                val item = list.getJSONObject(index)
                GalleryPainting(item.getString("title"), item.getString("artist"), item.getString("url"),
                    item.getString("museum"), item.getString("page"))
            }
        }.getOrDefault(emptyList())
    }

    suspend fun paintings(context: Context, artist: String): List<GalleryPainting> = coroutineScope {
        val chicagoResults = async { attempt { runInterruptible(Dispatchers.IO) { chicagoSearch(artist) } } }
        val direct = if (artist == "Vincent van Gogh") {
            attempt {
                runInterruptible(Dispatchers.IO) {
                    val selected = chicago.toHttpUrl().newBuilder().addQueryParameter("ids", "28560")
                        .addQueryParameter("fields", fields).build()
                    chicagoRecords(selected, artist)
                }
            }.orEmpty()
        } else emptyList()
        val chicagoPaintings = chicagoResults.await()
        val collection = (direct + chicagoPaintings.orEmpty()).distinctBy { it.url }
        val other = if (collection.size < 5) attempt { metSearch(artist) } else emptyList()
        val discovered = (collection + other.orEmpty()).distinctBy { it.page }.take(20)
        if (discovered.isEmpty() && chicagoPaintings == null && other == null) error("Museum providers are unavailable")
        if (discovered.isEmpty()) return@coroutineScope emptyList()

        withContext(Dispatchers.IO) {
            val data = JSONArray()
            discovered.forEach {
                data.put(JSONObject().put("title", it.title).put("artist", it.artist).put("url", it.url)
                    .put("museum", it.museum).put("page", it.page))
            }
            context.getSharedPreferences("museum_catalog", Context.MODE_PRIVATE)
                .edit().putString(artist, data.toString()).apply()
        }
        discovered
    }
}
