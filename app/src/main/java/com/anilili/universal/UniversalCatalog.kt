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

@Serializable
data class CatalogEntry(
    val id: Int = 0,
    val title: String? = null,
    val name: String? = null,
    val overview: String? = null,
    val poster_path: String? = null,
    val backdrop_path: String? = null,
    val release_date: String? = null,
    val first_air_date: String? = null,
    val vote_average: Double? = null,
    val seasons: List<CatalogSeason> = emptyList(),
) {
    fun identity(kind: UniversalKind): UniversalTitle? {
        val label = (if (kind == UniversalKind.MOVIE) title else name)?.trim()
        if (id <= 0 || label.isNullOrBlank()) return null
        val date = if (kind == UniversalKind.MOVIE) release_date else first_air_date
        return UniversalTitle(id, kind, label, date?.take(4)?.toIntOrNull())
    }
}

@Serializable
data class CatalogSeason(val season_number: Int = 0, val name: String? = null, val episode_count: Int = 0)

@Serializable
data class CatalogEpisode(
    val episode_number: Int = 0,
    val name: String? = null,
    val overview: String? = null,
    val still_path: String? = null,
    val air_date: String? = null,
    val runtime: Int? = null,
)

@Serializable
data class CatalogPage(val page: Int = 1, val total_pages: Int = 1, val results: List<CatalogEntry> = emptyList())

@Serializable
data class CatalogEpisodes(val episodes: List<CatalogEpisode> = emptyList())

/** Metadata only. Uses the existing app cache and a caller-provided TMDB read token. */
class UniversalCatalog(
    client: OkHttpClient,
    private val json: Json,
    private val cache: AppCache,
    private val readToken: String,
) {
    private val http = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
    private val base = "https://api.themoviedb.org/3/".toHttpUrl()
    val configured get() = readToken.isNotBlank()

    suspend fun popular(kind: UniversalKind, page: Int = 1): CatalogPage =
        listing(kind, null, page)

    suspend fun search(kind: UniversalKind, query: String, page: Int = 1): CatalogPage {
        require(query.isNotBlank() && query.length <= 200)
        return listing(kind, query.trim(), page)
    }

    private suspend fun listing(kind: UniversalKind, query: String?, page: Int): CatalogPage {
        require(page in 1..500)
        val type = kind.apiPath()
        val url = if (query == null) base.newBuilder().addPathSegment(type).addPathSegment("popular")
            else base.newBuilder().addPathSegment("search").addPathSegment(type).addQueryParameter("query", query)
        url.addQueryParameter("page", page.toString()).addQueryParameter("include_adult", "false")
            .addQueryParameter("language", "en-US")
        val target = url.build()
        return cache.getOrFetch("universal:catalog:$target", CatalogPage.serializer(), 30 * 60 * 1000L) {
            val result = fetch(target, CatalogPage.serializer())
            result.copy(results = result.results.filter { it.identity(kind) != null })
        }
    }

    suspend fun details(title: UniversalTitle): CatalogEntry {
        val url = base.newBuilder().addPathSegment(title.kind.apiPath())
            .addPathSegment(title.tmdbId.toString()).addQueryParameter("language", "en-US").build()
        return cache.getOrFetch("universal:details:$url", CatalogEntry.serializer(), 6 * 60 * 60 * 1000L) {
            fetch(url, CatalogEntry.serializer()).also { require(it.id == title.tmdbId && it.identity(title.kind) != null) }
        }
    }

    suspend fun episodes(title: UniversalTitle, season: Int): CatalogEpisodes {
        require(title.kind == UniversalKind.SERIES && season >= 0)
        val url = base.newBuilder().addPathSegment("tv").addPathSegment(title.tmdbId.toString())
            .addPathSegment("season").addPathSegment(season.toString()).addQueryParameter("language", "en-US").build()
        return cache.getOrFetch("universal:episodes:$url", CatalogEpisodes.serializer(), 6 * 60 * 60 * 1000L) {
            val result = fetch(url, CatalogEpisodes.serializer())
            result.copy(episodes = result.episodes.filter { it.episode_number > 0 }.distinctBy { it.episode_number }.sortedBy { it.episode_number })
        }
    }

    private suspend fun <T> fetch(url: HttpUrl, serializer: kotlinx.serialization.KSerializer<T>): T =
        withContext(Dispatchers.IO) {
            check(configured) { "TMDB token not configured" }
            val req = Request.Builder().url(url).header("Authorization", "Bearer $readToken").header("Accept", "application/json").build()
            http.newCall(req).execute().use { response ->
                check(response.isSuccessful) { "TMDB request failed: HTTP ${response.code}" }
                json.decodeFromString(serializer, checkNotNull(response.body).string())
            }
        }
}

private fun UniversalKind.apiPath(): String = if (this == UniversalKind.MOVIE) "movie" else "tv"
