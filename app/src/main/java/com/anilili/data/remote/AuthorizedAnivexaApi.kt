package com.anilili.data.remote

import com.anilili.BuildConfig
import com.anilili.data.model.SourcesResult
import com.anilili.data.model.StreamItem
import com.anilili.data.model.SubtitleItem
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Optional client for an authorized Anivexa-compatible HTTPS service. It consumes ordinary
 * playback URLs only: no extractor, key material, custom decryption or challenge handling.
 * Never register these routes in an unconfigured build.
 */
internal class AuthorizedAnivexaApi(private val json: Json) {
    private val client = OkHttpClient.Builder()
        .callTimeout(8, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private suspend fun request(path: String): JsonObject = runInterruptible(Dispatchers.IO) {
        val base = baseUrl ?: error("Authorized Anivexa API is not configured")
        client.newCall(Request.Builder().url("$base/$path").header("Accept", "application/json").build())
            .execute().use { response ->
                if (!response.isSuccessful) throw IOException("Authorized API HTTP ${response.code}")
                val body = response.body ?: throw IOException("Empty API response")
                val source = body.source()
                if (source.request(MAX_BYTES + 1L)) throw IOException("API response too large")
                json.parseToJsonElement(source.readUtf8()) as? JsonObject
                    ?: throw IOException("Invalid API object")
            }
    }

    suspend fun availability(provider: String, id: Int): EpisodeAvailability {
        require(provider in enabledProviders && id > 0)
        return parseAuthorizedAvailability(request("episodes/$provider/$id"), provider)
    }

    suspend fun sources(provider: String, id: Int, audio: String, episode: Int): SourcesResult {
        require(provider in enabledProviders && id > 0 && episode > 0 && audio in setOf("sub", "dub"))
        val catalogue = request("episodes/$provider/$id")
        val path = authorizedEpisodePath(catalogue, provider, id, audio, episode)
            ?: error("Authorized API episode identity not found")
        return parseAuthorizedSources(request(path), id, audio, episode)
    }

    companion object {
        private const val MAX_BYTES = 2_000_000L
        private val baseUrl = BuildConfig.AUTHORIZED_ANIVEXA_API_URL.trim().trimEnd('/')
            .takeIf { authorizedHttps(it) && URI(it).rawQuery == null && URI(it).rawFragment == null }
        val enabledProviders = if (baseUrl == null) emptyList() else listOf(
            "anihq", "animenosub", "pahenime", "animesalt", "animedunya", "mmani",
        )
    }
}

private fun JsonObject.field(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.items(name: String): List<JsonObject> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

internal fun authorizedHttps(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
}.getOrDefault(false)

private fun authorizedEpisodes(root: JsonObject, provider: String, audio: String): List<JsonObject> {
    val record = root[provider] as? JsonObject ?: return emptyList()
    val episodes = record["episodes"] as? JsonObject ?: return emptyList()
    return episodes.items(audio)
}

internal fun parseAuthorizedAvailability(root: JsonObject, provider: String): EpisodeAvailability {
    fun numbers(audio: String) = authorizedEpisodes(root, provider, audio).mapNotNull {
        it.field("number")?.toIntOrNull()?.takeIf { n -> n > 0 }
    }.toSet()
    return EpisodeAvailability(numbers("sub"), numbers("dub"))
}

/** Match the provider's published episode id, including nonnumeric server-side episode slugs. */
internal fun authorizedEpisodePath(root: JsonObject, provider: String, id: Int, audio: String, episode: Int): String? {
    if (!provider.matches(Regex("[a-z0-9]+")) || audio !in setOf("sub", "dub")) return null
    val prefix = "watch/$provider/$id/$audio/$provider-"
    return authorizedEpisodes(root, provider, audio).firstNotNullOfOrNull { item ->
        if (item.field("number")?.toIntOrNull() != episode) return@firstNotNullOfOrNull null
        val path = item.field("id")?.trimStart('/') ?: return@firstNotNullOfOrNull null
        val suffix = path.removePrefix(prefix)
        path.takeIf { it.startsWith(prefix) && suffix.matches(Regex("[A-Za-z0-9]+(?:[.-][A-Za-z0-9]+)*")) }
    }
}

internal fun parseAuthorizedSources(root: JsonObject, id: Int, audio: String, episode: Int): SourcesResult {
    require(root.field("anilistId")?.toIntOrNull() == id &&
        root.field("audio") == audio && root.field("episode")?.toDoubleOrNull() == episode.toDouble()) {
        "Authorized API playback identity mismatch"
    }
    val subtitles = mutableListOf<SubtitleItem>()
    val streams = root.items("streams").mapNotNull { item ->
        val url = item.field("url")?.takeIf(::authorizedHttps) ?: return@mapNotNull null
        val type = item.field("type")?.lowercase() ?: return@mapNotNull null
        if (type !in setOf("hls", "dash", "mp4") ||
            item.field("playlistKey")?.isNotBlank() == true ||
            item.field("audio")?.let { it != audio } == true) return@mapNotNull null
        val referer = item.field("referer")?.takeIf(::authorizedHttps)
        item.items("subtitles").forEach { sub ->
            val subUrl = sub.field("url")?.takeIf(::authorizedHttps) ?: return@forEach
            val lang = sub.field("srclang") ?: sub.field("language") ?: "und"
            subtitles += SubtitleItem(subUrl, sub.field("label") ?: lang, lang, referer = referer)
        }
        StreamItem(url, type, item.field("quality"), audio, referer, streamsActive(item), null, null)
    }.distinctBy { it.url }
    if (streams.isEmpty()) throw IOException("No standard authorized media sources returned")
    return SourcesResult(streams, subtitles.distinctBy { it.url }, null, null)
}

private fun streamsActive(item: JsonObject): Boolean = item.field("isActive") == "true"
