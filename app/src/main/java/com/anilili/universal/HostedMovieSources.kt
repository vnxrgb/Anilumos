package com.anilili.universal

import com.anilili.BuildConfig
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
internal class UniversalTmdbMapping(private val proxy: HttpUrl?) {
    private val client = OkHttpClient.Builder().followRedirects(false)
        .followSslRedirects(false).callTimeout(8, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun resolve(request: UniversalRequest): Int? {
        if (request.title.archiveIdentifier != null) return null
        if (request.title.tmdbId > 0) return request.title.tmdbId
        val imdb = request.title.imdbId ?: return null
        val endpoint = proxy ?: return null
        val url = endpoint.newBuilder().addQueryParameter("path", "find/$imdb")
            .addQueryParameter("external_source", "imdb_id").build()
        return withContext(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).header("Accept", "application/json").build())
                .execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val input = response.body?.source() ?: return@use null
                    if (input.request(256 * 1024L + 1L)) return@use null
                    val mapping = json.decodeFromString(TmdbFindResponse.serializer(), input.readUtf8())
                    val items = if (request.title.kind == UniversalKind.MOVIE) mapping.movie_results else mapping.tv_results
                    items.map { it.id }.filter { it > 0 }.distinct().singleOrNull()
                }
        }
    }

    companion object {
        fun configured(): UniversalTmdbMapping {
            val url = BuildConfig.UNIVERSAL_TMDB_PROXY.trim().toHttpUrlOrNull()
                ?.takeIf { it.isHttps && it.username.isEmpty() && it.password.isEmpty() &&
                    it.fragment == null && it.query == null && it.port == 443 }
            return UniversalTmdbMapping(url)
        }
    }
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
