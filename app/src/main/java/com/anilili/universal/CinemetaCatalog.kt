package com.anilili.universal

import com.anilili.data.cache.AppCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Native metadata-only client for Stremio's published Cinemeta catalog contract. */
class CinemetaCatalog(private val cache: AppCache) {
    private val roots = listOf("https://v3-cinemeta.strem.io/", "https://cinemeta.strem.io/").map { it.toHttpUrl() }
    private val client = OkHttpClient.Builder().followRedirects(false)
        .followSslRedirects(false).callTimeout(20, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    suspend fun browse(kind: UniversalKind, query: String, page: Int): List<CinemaItem> {
        require(page in 1..100)
        val extra = buildList {
            if (query.isNotBlank()) add("search=" + java.net.URLEncoder.encode(query.trim().take(120), "UTF-8").replace("+", "%20"))
            if (page > 1) add("skip=" + ((page - 1) * 100))
        }.joinToString("&")
        val paths = roots.map { root ->
            val path = root.newBuilder().addPathSegment("catalog").addPathSegment(kind.apiType())
            if (extra.isBlank()) path.addPathSegment("top.json")
            else path.addPathSegment("top").addEncodedPathSegment("$extra.json")
            path.build()
        }
        val result = runCatching {
            withFallback(paths, "catalog", CinemaList.serializer(), 30 * 60 * 1000L)
                .metas.filter { it.identity(kind) != null }.distinctBy { it.id }
        }
        if (result.isSuccess && result.getOrThrow().isNotEmpty()) return result.getOrThrow()
        if (query.isNotBlank() || page > 1) return result.getOrThrow()
        // The upstream "top" endpoint intermittently fails while its search catalog is healthy.
        // Populate discovery from several stable, broad title searches rather than a blank screen.
        val candidates = listOf("the", "a", "love", "man")
        val entries = mutableListOf<CinemaItem>()
        for (term in candidates) {
            val searchPaths = roots.map { root ->
                root.newBuilder().addPathSegment("catalog").addPathSegment(kind.apiType())
                    .addPathSegment("top").addEncodedPathSegment("search=$term.json").build()
            }
            try {
                entries += withFallback(searchPaths, "discovery", CinemaList.serializer(), 30 * 60 * 1000L)
                    .metas.filter { it.identity(kind) != null }
                if (entries.distinctBy { it.id }.size >= 36) break
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
        val distinct = entries.distinctBy { it.id }
        if (distinct.isNotEmpty()) return distinct
        return result.getOrThrow()
    }

    suspend fun details(title: UniversalTitle): CinemaItem {
        val id = requireNotNull(title.imdbId)
        val urls = roots.map { root ->
            root.newBuilder().addPathSegment("meta").addPathSegment(title.kind.apiType())
                .addPathSegment("$id.json").build()
        }
        val result = withFallback(urls, "detail", CinemaDetail.serializer(), 6 * 60 * 60 * 1000L)
        require(result.meta.id == id && result.meta.identity(title.kind) != null)
        return result.meta
    }

    private suspend fun <T> withFallback(
        urls: List<HttpUrl>, type: String, serializer: kotlinx.serialization.KSerializer<T>, ttl: Long,
    ): T {
        var last: Exception? = null
        for (url in urls) {
            try {
                return cache.getOrFetch("universal:cinemeta:$type:$url", serializer, ttl) {
                    fetch(url, serializer)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("Catalog unavailable")
    }

    private suspend fun <T> fetch(url: HttpUrl, serializer: kotlinx.serialization.KSerializer<T>): T =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).header("Accept", "application/json")
                .header("User-Agent", "AniLumos/1.0 (Android)")
                .build()
            client.newCall(req).execute().use { response ->
                check(response.isSuccessful) { "Catalog request failed: HTTP ${response.code}" }
                json.decodeFromString(serializer, checkNotNull(response.body).string())
            }
        }
}

@Serializable
data class CinemaItem(
    val id: String = "",
    val type: String = "",
    val name: String = "",
    val poster: String? = null,
    val background: String? = null,
    val description: String? = null,
    val releaseInfo: String? = null,
    val genres: List<String> = emptyList(),
    val videos: List<CinemaEpisode> = emptyList(),
) {
    fun identity(kind: UniversalKind): UniversalTitle? {
        if (type != kind.apiType() || !id.matches(Regex("tt[0-9]{5,12}")) || name.isBlank() ||
            genres.any { it.equals("Adult", true) }) return null
        return UniversalTitle(0, kind, name, releaseInfo?.take(4)?.toIntOrNull(), imdbId = id)
    }

    fun seasons(): List<Int> = videos.filter { it.season >= 0 && it.episode > 0 }.map { it.season }.distinct().sorted()

    fun episodes(season: Int): List<CinemaEpisode> = videos.filter { it.season == season && it.episode > 0 }
        .distinctBy { it.episode }.sortedBy { it.episode }
}
@Serializable
data class CinemaEpisode(
    val season: Int = -1,
    val episode: Int = 0,
    val title: String? = null,
    val overview: String? = null,
    val thumbnail: String? = null,
    val released: String? = null,
    val runtime: Int? = null,
)
@Serializable
data class CinemaList(val metas: List<CinemaItem> = emptyList())
@Serializable
data class CinemaDetail(val meta: CinemaItem)
private fun UniversalKind.apiType() = if (this == UniversalKind.MOVIE) "movie" else "series"
