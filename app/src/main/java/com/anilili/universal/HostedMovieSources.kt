package com.anilili.universal

import com.anilili.BuildConfig
import com.anilili.data.cache.AppCache
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.serializer
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** TMDB ID mapping via an operator-controlled metadata proxy; no TMDB token in the APK. */
internal class UniversalTmdbMapping(
    private val proxy: HttpUrl?,
    private val useWikidata: Boolean = false,
    private val cache: AppCache? = null,
) {
    private val client = OkHttpClient.Builder().followRedirects(false)
        .followSslRedirects(false).callTimeout(8, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(request: UniversalRequest): Int? {
        if (request.title.archiveIdentifier != null) return null
        if (request.title.tmdbId > 0) return request.title.tmdbId
        val imdb = request.title.imdbId ?: return null
        if (proxy == null && !useWikidata) return null
        val fetch: suspend () -> Int = {
            val fromProxy = proxy?.let { endpoint ->
                attempt {
                    val url = endpoint.newBuilder().addQueryParameter("path", "find/$imdb")
                        .addQueryParameter("external_source", "imdb_id").build()
                    val payload = get(url, "application/json") ?: return@attempt null
                    val result = json.decodeFromString(TmdbFindResponse.serializer(), payload)
                    val items = if (request.title.kind == UniversalKind.MOVIE) result.movie_results else result.tv_results
                    items.map { it.id }.filter { it > 0 }.distinct().singleOrNull()
                }
            }
            fromProxy ?: (if (useWikidata) attempt {
                val query = wikidataIdQuery(imdb, request.title.kind)
                val url = "https://query.wikidata.org/sparql".toHttpUrl().newBuilder()
                    .addQueryParameter("query", query).addQueryParameter("format", "json").build()
                val body = get(url, "application/sparql-results+json") ?: return@attempt null
                parseWikidataTmdbId(body)
            } else null) ?: 0
        }
        val key = "universal:tmdb-map:v1:${request.title.kind}:$imdb"
        val resolved = cache?.getOrFetch(key, Int.serializer(), 7 * 24 * 60 * 60 * 1000L,
            cacheIf = { it > 0 }, fetch = fetch) ?: fetch()
        return resolved.takeIf { it > 0 }
    }

    private suspend fun get(url: HttpUrl, accept: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("Accept", accept)
            .header("User-Agent", "AniLumos Universal Media (https://github.com/vnxrgb/Anilumos)")
            .build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val input = response.body?.source() ?: return@use null
            if (input.request(256 * 1024L + 1L)) return@use null
            input.readUtf8()
        }
    }

    private suspend fun attempt(block: suspend () -> Int?): Int? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        fun configured(cache: AppCache): UniversalTmdbMapping {
            val url = BuildConfig.UNIVERSAL_TMDB_PROXY.trim().toHttpUrlOrNull()
                ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() &&
                    it.fragment == null && it.query == null && it.port == 443 }
            return UniversalTmdbMapping(url, useWikidata = true, cache = cache)
        }
    }
}

/** Exact IMDb external-ID match only; never guess from similar title names. Wikidata CC0. */
internal fun wikidataIdQuery(imdb: String, kind: UniversalKind): String {
    require(imdb.matches(Regex("tt[0-9]{5,12}")))
    val property = if (kind == UniversalKind.MOVIE) "P4947" else "P4983"
    return "SELECT DISTINCT ?tmdb WHERE { ?item wdt:P345 \"$imdb\" ; wdt:$property ?tmdb . } LIMIT 3"
}

@Serializable
private data class WikidataResults(val results: WikidataBindings = WikidataBindings())
@Serializable
private data class WikidataBindings(val bindings: List<WikidataBinding> = emptyList())
@Serializable
private data class WikidataBinding(val tmdb: WikidataValue? = null)
@Serializable
private data class WikidataValue(val value: String = "")

internal fun parseWikidataTmdbId(payload: String): Int? {
    val json = Json { ignoreUnknownKeys = true }
    val bindings = json.decodeFromString(WikidataResults.serializer(), payload).results.bindings
    return bindings.mapNotNull { it.tmdb?.value?.toIntOrNull()?.takeIf { id -> id > 0 } }
        .distinct().singleOrNull()
}

@Serializable
private data class TmdbFindResponse(
    val movie_results: List<TmdbMatch> = emptyList(),
    val tv_results: List<TmdbMatch> = emptyList(),
)
@Serializable
private data class TmdbMatch(val id: Int = 0)

/**
 * Provider-side hosted player adapters. Public URL conventions, implemented independently.
 * They are web players, not HLS URLs. Do not extract protected media, bypass authentication,
 * or inject provider cookies. Availability and rights must be verified by the operator.
 */
internal enum class HostedMovieProvider(val label: String, val domain: String) {
    MODIPLAY("ModiPlay", "rozgarlelo.modiplay.xyz"),
    NXSHA("Nxsha", "nxsha.space"),
    PRIMESRC("PrimeSrc", "primesrc.me"),
    YTHD("YTHD", "ythd.org"),
    VIXSRC("VixSrc", "vixsrc.to"),
    VIDCORE("VidCore", "vidcore.io"),
    VIDROCK("VidRock", "vidrock.net");

    fun playerUri(id: Int, request: UniversalRequest): URI {
        require(id > 0 && request.title.archiveIdentifier == null)
        val movie = request.title.kind == UniversalKind.MOVIE
        val kind = if (movie) "movie" else "tv"
        val season = request.season
        val episode = request.episode
        val path = when (this) {
            MODIPLAY -> if (movie) "/embed/tmdb/movie?id=$id" else "/embed/tmdb/tv?id=$id&s=$season&e=$episode"
            PRIMESRC -> if (movie) "/embed/movie?tmdb=$id" else "/embed/tv?tmdb=$id&season=$season&episode=$episode"
            YTHD -> if (movie) "/embed/$id" else "/embed/$id/$season-$episode"
            else -> if (movie) "/embed/$kind/$id" else "/embed/$kind/$id/$season/$episode"
        }
        return URI("https://$domain$path")
    }
}

internal class HostedMovieSources(
    private val mapping: UniversalTmdbMapping,
) : UniversalSource {
    override val id = "hosted-movie-tv"
    override val reviewedHosts = HostedMovieProvider.entries.map { it.domain }.toSet()
    override fun supports(request: UniversalRequest) = request.title.archiveIdentifier == null &&
        (request.title.imdbId != null || request.title.tmdbId > 0) &&
        !(request.title.kind == UniversalKind.MOVIE && request.title.tmdbId == 10378)
    override fun streams(request: UniversalRequest): Flow<UniversalStream> = flow {
        if (!supports(request)) return@flow
        val tmdb = mapping.resolve(request) ?: return@flow
        HostedMovieProvider.entries.forEach { provider ->
            emit(UniversalStream(provider.playerUri(tmdb, request), UniversalFormat.EMBED,
                attribution = provider.label, downloadsAllowed = false))
        }
    }
}
