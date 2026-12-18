package com.anilili.universal

import com.anilili.BuildConfig
import java.net.URI
import java.util.Locale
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

/**
 * Compiled-in client for an operator-authorized, Stremio-compatible direct HTTP
 * stream resource. No add-on installation, manifest execution, embed scraping,
 * torrent handling or remote executable code. The endpoint must be public to the
 * intended clients; never embed private credentials in BuildConfig.
 */
class NativeMediaSource(
    private val base: HttpUrl,
    override val reviewedHosts: Set<String>,
) : UniversalSource {
    override val id = "native-movie-tv"
    init {
        require(base.isHttps && base.username.isEmpty() && base.password.isEmpty())
        require(base.query == null && base.fragment == null && base.port == 443)
        require(reviewedHosts.isNotEmpty())
    }

    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .callTimeout(10, TimeUnit.SECONDS).build()

    override fun supports(request: UniversalRequest) =
        request.title.archiveIdentifier == null && request.title.imdbId != null

    internal fun resource(request: UniversalRequest): HttpUrl {
        require(supports(request))
        val imdb = requireNotNull(request.title.imdbId)
        val series = request.title.kind == UniversalKind.SERIES
        val id = if (series) "$imdb:${request.season}:${request.episode}" else imdb
        return base.newBuilder().addPathSegment("stream")
            .addPathSegment(if (series) "series" else "movie")
            .addPathSegment("$id.json").build()
    }

    override fun streams(request: UniversalRequest): Flow<UniversalStream> = flow {
        if (!supports(request)) return@flow
        val results = withContext(Dispatchers.IO) {
            val req = Request.Builder().url(resource(request))
                .header("Accept", "application/json").build()
            client.newCall(req).execute().use { response ->
                check(response.isSuccessful) { "Source request failed: HTTP ${response.code}" }
                val body = checkNotNull(response.body)
                val input = body.source()
                val limit = 1024L * 1024L
                check(!input.request(limit + 1)) { "Source response too large" }
                decodeNativeStreams(input.readUtf8(), reviewedHosts)
            }
        }
        for (stream in results) emit(stream)
    }
}

@Serializable
private data class NativeResponse(val streams: List<NativeCandidate> = emptyList())

@Serializable
private data class NativeCandidate(
    val url: String? = null,
    val name: String? = null,
    val title: String? = null,
    val mimeType: String? = null,
    val subtitles: List<NativeCaption> = emptyList(),
    val behaviorHints: NativeHints? = null,
)

@Serializable
private data class NativeHints(val notWebReady: Boolean = false, val proxyHeaders: kotlinx.serialization.json.JsonElement? = null)

@Serializable
private data class NativeCaption(val url: String = "", val lang: String = "")

internal fun decodeNativeStreams(payload: String, hosts: Set<String>): List<UniversalStream> {
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    val reviewed = hosts.map { it.lowercase(Locale.ROOT) }.toSet()
    return json.decodeFromString(NativeResponse.serializer(), payload).streams.take(100).mapNotNull { candidate ->
        // Only native streams that do not require proxy headers or a web session.
        if (candidate.behaviorHints?.notWebReady == true || candidate.behaviorHints?.proxyHeaders != null) return@mapNotNull null
        val uri = candidate.url?.let { runCatching { URI(it) }.getOrNull() } ?: return@mapNotNull null
        if (!uri.isReviewedHttps(reviewed)) return@mapNotNull null
        // Media URLs may use extensionless signed paths. Honor a declared MIME type
        // instead of silently rejecting a legitimate native HLS/DASH/MP4 response.
        val path = uri.path.orEmpty().lowercase(Locale.ROOT)
        val declaredType = candidate.mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        val format = when {
            declaredType in setOf("application/vnd.apple.mpegurl", "application/x-mpegurl") ->
                UniversalFormat.HLS
            declaredType == "application/dash+xml" -> UniversalFormat.DASH
            declaredType == "video/mp4" -> UniversalFormat.MP4
            path.endsWith(".m3u8") -> UniversalFormat.HLS
            path.endsWith(".mpd") -> UniversalFormat.DASH
            path.endsWith(".mp4") -> UniversalFormat.MP4
            else -> return@mapNotNull null
        }
        val subtitles = candidate.subtitles.take(40).mapNotNull caption@{ caption ->
            val sub = runCatching { URI(caption.url) }.getOrNull() ?: return@caption null
            if (!sub.isReviewedHttps(reviewed)) return@caption null
            val mime = when {
                sub.path.orEmpty().endsWith(".vtt", true) -> "text/vtt"
                sub.path.orEmpty().endsWith(".srt", true) -> "application/x-subrip"
                else -> return@caption null
            }
            UniversalSubtitle(sub, caption.lang.take(32).ifBlank { "und" }, mime)
        }
        val label = candidate.name?.trim()?.take(100)?.ifBlank { null } ?: "Movie & TV source"
        UniversalStream(uri, format, subtitles = subtitles, attribution = label, downloadsAllowed = false)
    }.distinctBy { it.uri }
}

internal object NativeMediaSources {
    fun configured(): List<NativeMediaSource> {
        val endpoint = BuildConfig.UNIVERSAL_STREAM_ENDPOINT.trim().toHttpUrlOrNull()
            ?: return emptyList()
        val hosts = BuildConfig.UNIVERSAL_MEDIA_HOSTS.split(',')
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.matches(Regex("(?:\\*\\.)?[a-z0-9-]+(?:\\.[a-z0-9-]+)+")) }
            .toSet()
        return runCatching { listOf(NativeMediaSource(endpoint, hosts)) }.getOrDefault(emptyList())
    }
}
