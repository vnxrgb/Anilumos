package com.anilili.data.remote

import com.anilili.data.ProviderCatalog
import com.anilili.data.model.*
import com.anilili.diagnostics.DiagnosticsLog
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Optional secondary HTTP API using the service owner's documented interface.
 * No protected protocol implementation, challenge retries, or credentials shared with Miruro.
 */
class HiyoriClient(
    private val json: Json,
    client: OkHttpClient = OkHttpClient(),
) {
    private val http = client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .retryOnConnectionFailure(false)
        .build()
    @Volatile private var cached: Pair<Int, Pair<Long, EpisodesResult>>? = null

    private suspend fun read(path: String): JsonObject = runInterruptible(Dispatchers.IO) {
        val req = Request.Builder().url("https://api.hiyori.tv/$path")
            .header("Accept", "application/json").build()
        http.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Secondary API HTTP " + response.code)
            val source = response.body?.source() ?: throw IOException("Secondary API empty response")
            if (source.request(2_000_001L)) throw IOException("Secondary API response too large")
            json.parseToJsonElement(source.readUtf8()) as? JsonObject
                ?: throw IOException("Secondary API invalid response")
        }
    }

    suspend fun getEpisodes(id: Int): EpisodesResult {
        require(id > 0)
        cached?.takeIf { it.first == id && System.nanoTime() - it.second.first < 60_000_000_000L }
            ?.let { return it.second.second }
        return hiyoriEpisodes(read("episodes/$id"), id).also {
            if (!it.isEmpty) cached = id to (System.nanoTime() to it)
            DiagnosticsLog.event("Secondary catalogue id=$id providers=" + it.providerNames.joinToString())
        }
    }

    suspend fun getSources(id: String, provider: String, variant: SourceVariant, anilistId: Int): SourcesResult {
        val path = id.takeIf { it.startsWith(ID_PREFIX) }?.removePrefix(ID_PREFIX)
            ?: throw IOException("Invalid secondary episode ID")
        val audio = variant.category.api
        if (!hiyoriPath(path, provider, anilistId, audio)) throw IOException("Secondary episode identity mismatch")
        return hiyoriSources(read(path), provider, variant).also {
            DiagnosticsLog.event("Secondary source resolved provider=$provider id=$anilistId streams=" + it.streams.size + " subtitles=" + it.subtitles.size)
        }
    }

    companion object {
        const val ID_PREFIX = "hiyori:"
    }
}

internal fun hiyoriTemporaryFailure(e: IOException): Boolean {
    if (e is MiruroCatalogApi.ApiRefusal) return e.status in 500..599
    // Don't turn certificate errors, access refusals or rate limits into alternate routes.
    if (e is javax.net.ssl.SSLException) return false
    if (Regex("""(?i)(?:HTTP|status)\s*(?:code\s*)?4\d\d""").containsMatchIn(e.message.orEmpty())) return false
    return e is java.net.SocketTimeoutException || e is java.net.ConnectException ||
        e is java.net.UnknownHostException || e is java.io.InterruptedIOException ||
        e.message.orEmpty().contains("budget", ignoreCase = true) ||
        e.message.orEmpty().startsWith("Miruro has no ")
}

private fun JsonObject.hText(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.hArray(key: String): List<JsonElement> = (get(key) as? JsonArray).orEmpty()

internal fun hiyoriPath(path: String, provider: String, id: Int, audio: String): Boolean {
    val parts = path.split('/')
    return parts.size == 5 && parts[0] == "watch" && parts[1] == provider &&
        parts[2] == id.toString() && parts[3] == audio &&
        parts[4].matches(Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,199}")) &&
        ".." !in parts[4]
}

internal fun hiyoriEpisodes(root: JsonObject, id: Int): EpisodesResult {
    val mappings = root["mappings"] as? JsonObject
    if (mappings?.hText("anilistId")?.toIntOrNull() != id) return EpisodesResult(emptyList())
    val known = ProviderCatalog.selectableProviders(hideAdult = true)
        .filter { ProviderCatalog.sourceOf(it) == ProviderCatalog.Source.MIRURO }.toSet()
    val providers = root["providers"] as? JsonObject ?: return EpisodesResult(emptyList())
    return EpisodesResult(providers.mapNotNull { (provider, element) ->
        if (provider !in known) return@mapNotNull null
        val episodes = (element as? JsonObject)?.get("episodes") as? JsonObject ?: return@mapNotNull null
        fun rows(audio: String): List<EpisodeItem> = episodes.hArray(audio).mapNotNull { entry ->
            val row = entry as? JsonObject ?: return@mapNotNull null
            val path = row.hText("id") ?: return@mapNotNull null
            if (!hiyoriPath(path, provider, id, audio)) return@mapNotNull null
            val number = row.hText("number")?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 } ?: return@mapNotNull null
            EpisodeItem(HiyoriClient.ID_PREFIX + path, number, row.hText("title"),
                row.hText("image")?.takeIf(::hiyoriHttps), row.hText("filler") == "true",
                airDate = row.hText("airDate"), overview = row.hText("description"))
        }.distinctBy { it.number }.sortedBy { it.number }
        val sub = rows("sub")
        val dub = rows("dub")
        ProviderData(provider, sub, dub).takeIf { sub.isNotEmpty() || dub.isNotEmpty() }
    }.sortedBy { ProviderCatalog.sortKey(it.name) })
}

private fun hiyoriHttps(value: String): Boolean = runCatching {
    val uri = URI(value)
    uri.scheme == "https" && uri.userInfo == null && !uri.host.isNullOrBlank()
}.getOrDefault(false)

internal fun hiyoriSources(root: JsonObject, provider: String, variant: SourceVariant): SourcesResult {
    val subtitles = root.hArray("subtitles").mapNotNull { entry ->
        val row = entry as? JsonObject ?: return@mapNotNull null
        val url = (row.hText("file") ?: row.hText("url"))?.takeIf(::hiyoriHttps) ?: return@mapNotNull null
        val label = row.hText("label") ?: row.hText("language") ?: "Unknown"
        SubtitleItem(url, label, row.hText("language") ?: label)
    }.distinctBy { it.url }
    // The documented API exposes sub/dub only; do not fabricate an exact subtitle variant.
    if (variant == SourceVariant.SOFT_SUB && subtitles.isEmpty()) throw IOException("Secondary soft subtitle tracks absent")
    if (variant == SourceVariant.HARD_SUB && (provider != "kiwi" || subtitles.isNotEmpty())) {
        throw IOException("Secondary hard subtitle variant not confirmed")
    }
    val streams = root.hArray("streams").mapNotNull { entry ->
        val row = entry as? JsonObject ?: return@mapNotNull null
        val url = row.hText("url")?.takeIf(::hiyoriHttps) ?: return@mapNotNull null
        val type = row.hText("type")?.lowercase()?.takeIf { it in setOf("hls", "mp4", "dash", "embed") }
            ?: return@mapNotNull null
        StreamItem(url, type, row.hText("quality"), variant.category.api,
            row.hText("referer")?.takeIf(::hiyoriHttps), true, null, null)
    }.distinctBy { it.url }
    if (streams.isEmpty()) throw IOException("Secondary API returned no supported sources")
    fun segment(name: String): Pair<Double?, Double?> {
        val row = root[name] as? JsonObject
        val start = row?.hText("start")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
        val end = row?.hText("end")?.toDoubleOrNull()?.takeIf { it.isFinite() && start != null && it > start }
        return if (end == null) null to null else start to end
    }
    val intro = segment("intro")
    val outro = segment("outro")
    val skip = SkipTimes(intro.first, intro.second, outro.first, outro.second).takeIf { it.hasUsableWindow() }
    return SourcesResult(streams, subtitles, skip, null)
}
