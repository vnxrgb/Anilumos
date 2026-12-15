package com.anilili.data.remote

import com.anilili.data.model.Media
import com.anilili.data.model.SourcesResult
import com.anilili.data.model.StreamItem
import com.anilili.data.model.SubtitleItem
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okio.ByteString.Companion.decodeBase64

/**
 * Direct native implementations of ordinary provider catalogue and player interfaces.
 * No server, localhost process, upstream executable code, proxy or protected-media decoding.
 */
internal class AdditionalNativeProviders(client: OkHttpClient, private val json: Json) {
    private val http = client.newBuilder().callTimeout(8, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS).build()
    private val titles: (Media) -> List<String> = { media ->
        listOfNotNull(media.title.english, media.title.romaji, media.title.native)
            .filter { it.isNotBlank() }.distinct().take(3)
    }
    private val animeDunya = "https://anime-dunya.com"
    private val animeNoSub = "https://animenosub.to"
    private val pahenime = "https://pahenime.com"
    private val aniHq = "https://anihq.cc"
    private val animeSalt = "https://animesalt.cx"
    private val mmani = "https://mmani.com"

    private fun read(url: String, body: JsonObject? = null, headers: Map<String, String> = emptyMap(), form: okhttp3.FormBody? = null): String {
        require(nativeHttps(url)) { "Invalid provider URL" }
        val request = Request.Builder().url(url)
            .header("Accept", if (body == null) "text/html,application/json" else "application/json")
        headers.forEach { (name, value) -> request.header(name, value) }
        if (body != null) request.post(body.toString().toRequestBody("application/json".toMediaType()))
        if (form != null) request.post(form)
        return http.newCall(request.build()).execute().use { response ->
            check(response.isSuccessful) { "Provider HTTP ${response.code}" }
            val source = response.body?.source() ?: error("Provider returned an empty response body")
            check(!source.request(4_000_001L)) { "Provider response too large" }
            source.readUtf8()
        }
    }

    fun availability(provider: String, media: Media): EpisodeAvailability = when (provider) {
        "animedunya" -> {
            val id = media.idMal ?: error("AnimeDunya requires a MAL ID")
            EpisodeAvailability(dunyaEpisodes(read("$animeDunya/en/anime/$id"), json), emptySet())
        }
        "animenosub" -> EpisodeAvailability(noSubEpisodes(media, "sub").keys, noSubEpisodes(media, "dub").keys)
        "pahenime" -> EpisodeAvailability(paheEpisodes(media).keys, emptySet())
        "anihq" -> EpisodeAvailability(hqEpisodes(media, "sub").keys, hqEpisodes(media, "dub").keys)
        "animesalt" -> EpisodeAvailability(saltEpisodes(media).keys, emptySet())
        "mmani" -> EpisodeAvailability(mmaniEpisodes(media).keys, emptySet())
        "jkanime", "tioanime", "monoschinos", "animeflv" -> EpisodeAvailability(spanishEpisodes(provider, media).keys, emptySet())
        else -> error("Unknown additional native provider")
    }

    fun sources(provider: String, media: Media, audio: String, episode: Int): SourcesResult = when (provider) {
        "animedunya" -> {
            require(audio == "sub")
            val id = media.idMal ?: error("AnimeDunya requires a MAL ID")
            dunyaSources(read("$animeDunya/en/play/$id/$episode"), json, "$animeDunya/")
        }
        "animenosub" -> {
            val page = noSubEpisodes(media, audio)[episode] ?: error("Episode not listed")
            val urls = noSubPlayerFrames(read(page), page)
            check(urls.isNotEmpty()) { "No published player frame" }
            SourcesResult(urls.mapIndexed { index, url ->
                nativeSource(url, "embed", "AnimeNoSub", audio, page, index == 0)
            }, emptyList(), null, null)
        }
        "pahenime" -> {
            // The public player chooses its own audio; do not advertise a verified dub route.
            require(audio == "sub")
            val id = paheEpisodes(media)[episode] ?: error("Episode not listed")
            SourcesResult(listOf(nativeSource("$pahenime/player?id=${encodeNative(id)}", "embed",
                "Pahenime", audio, "$pahenime/", true)), emptyList(), null, null)
        }
        "anihq" -> {
            val page = hqEpisodes(media, audio)[episode] ?: error("Episode not listed")
            publishedPlayer(read(page), page, "AniHQ", audio)
        }
        "animesalt" -> {
            require(audio == "sub")
            val page = saltEpisodes(media)[episode] ?: error("Episode not listed")
            publishedPlayer(read(page), page, "AnimeSalt", audio)
        }
        "mmani" -> {
            require(audio == "sub")
            val page = mmaniEpisodes(media)[episode] ?: error("Episode not listed")
            publishedPlayer(read(page), page, "MMani", audio)
        }
        "jkanime", "tioanime", "monoschinos", "animeflv" -> {
            require(audio == "sub")
            val page = spanishEpisodes(provider, media)[episode] ?: error("Episode not listed")
            publishedPlayer(read(page), page, provider, audio)
        }
        else -> error("Unknown additional native provider")
    }

    private fun publishedPlayer(html: String, page: String, label: String, audio: String): SourcesResult {
        val frames = ordinaryPlayerFrames(html, page)
        check(frames.isNotEmpty()) { "No published HTTPS player frame" }
        return SourcesResult(frames.mapIndexed { index, url ->
            nativeSource(url, "embed", label, audio, page, index == 0)
        }, emptyList(), null, null)
    }


    // Only ordinary catalogue requests and explicitly published player frames.
    private fun spanishEpisodes(provider: String, media: Media): Map<Int, String> {
        val base = spanishOrigin(provider)
        val names = titles(media).map(::spanishTitle).filter { it.isNotBlank() }.toSet()
        for (query in titles(media)) {
            val q = encodeNative(query)
            val search = when (provider) {
                "jkanime" -> "$base/buscar/$q"
                "tioanime" -> "$base/directorio?q=$q"
                "monoschinos" -> "$base/buscar?q=$q"
                "animeflv" -> "$base/?s=$q"
                else -> error("Unknown Spanish provider")
            }
            val candidates = spanishSeries(read(search), base, provider, names)
            if (candidates.size != 1) continue
            val series = candidates.single()
            val page = read(series)
            val listed = spanishEpisodeLinks(page, series, provider, json).toMutableMap()
            if (provider == "jkanime") {
                val prefix = Regex("""(?:https://[A-Za-z0-9.-]+)?/ajax/episodes/\d+/""")
                    .find(page)?.value?.let { sameSite(series, it) }
                val token = Regex("""<meta\b([^>]*)>""", RegexOption.IGNORE_CASE).findAll(page)
                    .map { it.groupValues[1] }
                    .firstOrNull { NativeProviderParsers.attr(it, "name") == "csrf-token" }
                    ?.let { NativeProviderParsers.attr(it, "content") }
                // Standard published form only; fail closed if a normal request is refused.
                if (prefix != null && !token.isNullOrBlank()) {
                    val form = okhttp3.FormBody.Builder().add("_token", token).build()
                    var last = 1
                    var index = 1
                    while (index <= last) {
                        val result = json.parseToJsonElement(read(prefix + index, headers = mapOf(
                            "Referer" to series, "X-Requested-With" to "XMLHttpRequest",
                        ), form = form)) as? JsonObject ?: break
                        last = (result.text("last_page")?.toIntOrNull() ?: 1).coerceIn(1, 10)
                        for (row in (result["data"] as? JsonArray).orEmpty()) {
                            val item = row as? JsonObject ?: continue
                            val number = item.text("number")?.toIntOrNull()?.takeIf { it > 0 } ?: continue
                            val url = item.text("url")?.let { sameSite(series, it) }
                                ?: continue
                            if (spanishEpisodeNumber(url, series, provider) == number) listed[number] = url
                        }
                        index++
                    }
                }
            }
            if (provider == "monoschinos") {
                val endpoint = Regex("""<[^>]+\bdata-ajax\s*=\s*["'][^"']+["'][^>]*>""", RegexOption.IGNORE_CASE)
                    .findAll(page).map { it.value }
                    .firstOrNull { NativeProviderParsers.attr(it, "class").split(' ').contains("caplist") }
                    ?.let { NativeProviderParsers.attr(it, "data-ajax") }
                    ?.let { sameSite(series, it) }
                if (endpoint != null) {
                    val info = json.parseToJsonElement(read(endpoint)) as? JsonObject
                    val next = info?.text("paginate_url")?.let { sameSite(series, it) }
                    val perPage = info?.text("perpage")?.toIntOrNull()?.takeIf { it > 0 }
                    val count = (info?.get("eps") as? JsonArray)?.size ?: 0
                    if (next != null && perPage != null) {
                        val pages = ((count.toLong() + perPage - 1) / perPage).coerceIn(0, 10).toInt()
                        for (index in 1..pages) {
                            val sep = if (next.contains('?')) "&" else "?"
                            val result = json.parseToJsonElement(read(next + sep + "p=$index")) as? JsonObject ?: break
                            listed.putAll(spanishJsonEpisodes((result["caps"] as? JsonArray).orEmpty(), series, provider))
                        }
                    }
                }
            }
            val limit = media.episodes
            if (listed.isNotEmpty()) return listed.filterKeys { limit == null || it <= limit }
        }
        return emptyMap()
    }

    private fun hqEpisodes(media: Media, audio: String): Map<Int, String> {
        require(audio in setOf("sub", "dub"))
        val nonce = Regex("""search_actions\\?["']\s*:\s*\\?["']([A-Za-z0-9_-]+)""")
            .find(read("$aniHq/"))?.groupValues?.get(1) ?: error("AniHQ search unavailable")
        val expected = titles(media).map(::normalizedNoSubTitle).toSet()
        val ajax = "$aniHq/wp-admin/admin-ajax.php"
        val headers = mapOf("X-Requested-With" to "XMLHttpRequest", "Accept" to "application/json")
        for (query in titles(media)) {
            val q = encodeNative(query)
            val token = encodeNative(nonce)
            val root = json.parseToJsonElement(read("$ajax?action=instant_search&query=$q&nonce=$token",
                headers = headers + ("Referer" to "$aniHq/"))) as? JsonObject ?: continue
            if (root.text("success") != "true") continue
            val html = (root["data"] as? JsonObject)?.text("html").orEmpty()
            for (page in hqSeries(html, aniHq, expected, audio).take(2)) {
                val detail = read(page)
                val id = Regex("""\bpostid-(\d+)\b""").find(detail)?.groupValues?.get(1)
                    ?: Regex("""\bdata-post-id=["'](\d+)["']""").find(detail)?.groupValues?.get(1)
                    ?: continue
                val episodes = linkedMapOf<Int, String>()
                var maxPage = 1
                var current = 1
                while (current <= maxPage) {
                    val response = json.parseToJsonElement(read("$ajax?action=get_episodes&anime_id=$id&page=$current&order=desc",
                        headers = headers + ("Referer" to page))) as? JsonObject ?: error("Invalid AniHQ episodes")
                    check(response.text("success") == "true") { "AniHQ episodes unavailable" }
                    val data = response["data"] as? JsonObject ?: error("Invalid AniHQ episode data")
                    if (current == 1) maxPage = (data.text("max_episodes_page")?.toIntOrNull() ?: 1).coerceIn(1, 10)
                    episodes.putAll(hqEpisodeLinks(data, aniHq))
                    current++
                }
                if (episodes.isNotEmpty()) return episodes
            }
        }
        return emptyMap()
    }

    private fun saltEpisodes(media: Media): Map<Int, String> {
        val expected = titles(media).map(NativeProviderParsers::normalize).toSet()
        for (query in titles(media)) {
            val q = encodeNative(query)
            val html = read("$animeSalt/?s=$q")
            for (page in saltSeries(html, animeSalt, expected).take(2)) {
                val result = saltEpisodeLinks(read(page), animeSalt, titles(media))
                if (result.isNotEmpty()) return result
            }
        }
        return emptyMap()
    }

    private fun mmaniEpisodes(media: Media): Map<Int, String> {
        // Only exact AniList matches and explicitly published episode links.
        for (query in titles(media)) {
            val q = encodeNative(query)
            val html = read("$mmani/ajax.php?search&keyword=$q&page=1&limit=20")
            for (page in mmaniSeries(html, mmani, media.id).take(2)) {
                val result = mmaniEpisodeLinks(read(page), page)
                if (result.isNotEmpty()) return result
            }
        }
        return emptyMap()
    }

    private fun noSubEpisodes(media: Media, audio: String): Map<Int, String> {
        val expected = titles(media).map { normalizedNoSubTitle(it) }.toSet()
        for (query in titles(media)) {
            val html = read("$animeNoSub/?s=${encodeNative(query)}")
            val candidates = noSubSeries(html, animeNoSub, expected, audio)
            for (page in candidates.take(3)) {
                val result = noSubEpisodeLinks(read(page), animeNoSub, audio, page, media.episodes)
                if (result.isNotEmpty()) return result
            }
        }
        return emptyMap()
    }

    private fun paheEpisodes(media: Media): Map<Int, String> {
        for (query in titles(media)) {
            val request = JsonObject(mapOf("q" to JsonPrimitive(query), "page" to JsonPrimitive(1)))
            val result = json.parseToJsonElement(read("$pahenime/api/catalog/find", request)) as? JsonObject
                ?: error("Invalid Pahenime catalogue")
            val candidates = (result["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            for (candidate in candidates.filter { it.text("anilist_id")?.toIntOrNull() == media.id ||
                it.text("anilistId")?.toIntOrNull() == media.id }.take(3)) {
                val uuid = candidate.text("id") ?: continue
                if (!uuid.matches(Regex("[A-Za-z0-9-]{1,100}"))) continue
                val detail = json.parseToJsonElement(read("$pahenime/api/anime/$uuid")) as? JsonObject
                    ?: continue
                val rows = paheEpisodeIds(detail, media.id)
                if (rows.isNotEmpty()) return rows
            }
        }
        return emptyMap()
    }
}

private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun encodeNative(value: String): String = URLEncoder.encode(value, "UTF-8")
private fun nativeHttps(url: String): Boolean = runCatching {
    val uri = URI(url)
    uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.rawUserInfo == null
}.getOrDefault(false)

private fun nativeUrl(base: String, value: String): String? = runCatching {
    URI(base).resolve(NativeProviderParsers.decodeEntities(value)).toString().takeIf(::nativeHttps)
}.getOrNull()

private fun sameSite(base: String, value: String): String? =
    nativeUrl(base, value)?.takeIf { URI(it).host.equals(URI(base).host, true) }

private fun nativeSource(url: String, type: String, label: String, audio: String, referer: String, active: Boolean) =
    StreamItem(url, type, label, audio, referer, active, null, null)

/** Read plain JSON or JSON serialized as an ordinary page-data string, never encrypted payloads. */
internal fun nativePageData(page: String, key: String, json: Json): JsonElement? {
    fun find(text: String): JsonElement? {
        val pattern = Regex(""""${Regex.escape(key)}"\s*:\s*([\[{])""")
        for (match in pattern.findAll(text)) {
            val start = match.groups[1]?.range?.first ?: continue
            val stack = ArrayDeque<Char>()
            var quoted = false
            var escaped = false
            for (i in start until text.length) {
                val ch = text[i]
                if (quoted) {
                    if (escaped) escaped = false
                    else if (ch == '\\') escaped = true
                    else if (ch == '"') quoted = false
                } else when (ch) {
                    '"' -> quoted = true
                    '{' -> stack.addLast('}')
                    '[' -> stack.addLast(']')
                    '}', ']' -> {
                        if (stack.removeLastOrNull() != ch) break
                        if (stack.isEmpty()) {
                            val value = runCatching { json.parseToJsonElement(text.substring(start, i + 1)) }.getOrNull()
                            if (value != null) return value
                            break
                        }
                    }
                }
            }
        }
        return null
    }
    find(page)?.let { return it }
    // Next.js and other page renderers may serialize data as JSON string literals.
    val quotedStrings = Regex(""""(?:\\.|[^"\\])*"""")
    for (match in quotedStrings.findAll(page)) {
        if (!match.value.contains(key)) continue
        val decoded = runCatching { (json.parseToJsonElement(match.value) as? JsonPrimitive)?.contentOrNull }.getOrNull()
        if (decoded != null) find(decoded)?.let { return it }
    }
    return null
}

internal fun dunyaEpisodes(page: String, json: Json): Set<Int> =
    (nativePageData(page, "episodes", json) as? JsonArray).orEmpty().mapNotNull { row ->
        val item = row as? JsonObject ?: return@mapNotNull null
        if (item.text("streamId").isNullOrBlank()) return@mapNotNull null
        item.text("episodeNumber")?.toIntOrNull()?.takeIf { it > 0 }
    }.toSet()

internal fun dunyaSources(page: String, json: Json, base: String): SourcesResult {
    val data = nativePageData(page, "stream", json) as? JsonObject ?: error("No ordinary stream data")
    val url = data.text("source")?.let { nativeUrl(base, it) } ?: error("No HTTPS video source")
    val subs = (data["subtitles"] as? JsonArray).orEmpty().mapNotNull { row ->
        val item = row as? JsonObject ?: return@mapNotNull null
        val src = item.text("src")?.let { nativeUrl(base, it) } ?: return@mapNotNull null
        val lang = item.text("srclang") ?: "und"
        SubtitleItem(src, item.text("label") ?: lang, lang, referer = base)
    }
    return SourcesResult(listOf(nativeSource(url, "hls", "AnimeDunya", "sub", base, true)), subs, null, null)
}

internal fun normalizedNoSubTitle(title: String): String =
    NativeProviderParsers.normalize(title.replace(Regex("(?i)[\\s-]+(?:english[\\s-]+)?(?:dub|dubbed|sub|subbed)$"), ""))

private val anchors = Regex("""<a\b([^>]*)>([\s\S]*?)</a>""", RegexOption.IGNORE_CASE)
private val listItems = Regex("""<li\b([^>]*)>([\s\S]*?)</li>""", RegexOption.IGNORE_CASE)
private val episodeLabel = Regex("""<[^>]*class=["'][^"']*\bepl-num\b[^"']*["'][^>]*>([\s\S]*?)</[^>]+>""", RegexOption.IGNORE_CASE)
private val iframe = Regex("""<iframe\b([^>]*)>""", RegexOption.IGNORE_CASE)
private val option = Regex("""<option\b([^>]*)>""", RegexOption.IGNORE_CASE)

internal fun noSubSeries(html: String, base: String, expected: Set<String>, audio: String): List<String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val slug = URI(page).path.trim('/').split('/').takeIf { it.size == 2 && it[0] == "anime" }?.last()
            ?: return@mapNotNull null
        val dub = slug.endsWith("-dub", true)
        if ((audio == "dub") != dub) return@mapNotNull null
        val names = listOf(slug, NativeProviderParsers.attr(row.groupValues[1], "title"),
            NativeProviderParsers.stripTags(row.groupValues[2]))
        page.takeIf { names.any { normalizedNoSubTitle(it) in expected } }
    }.distinct().toList()

internal fun noSubEpisodeLinks(html: String, base: String, audio: String, series: String? = null, limit: Int? = null): Map<Int, String> =
    listItems.findAll(html).mapNotNull { row ->
        if (NativeProviderParsers.attr(row.groupValues[1], "data-index").toIntOrNull() == null) return@mapNotNull null
        val block = row.groupValues[2]
        val label = episodeLabel.find(block)?.groupValues?.get(1)?.let(NativeProviderParsers::stripTags)?.trim()
            ?: return@mapNotNull null
        val num = if (label.equals("movie", true)) 1 else label.toIntOrNull() ?: return@mapNotNull null
        val anchor = anchors.find(block) ?: return@mapNotNull null
        val url = sameSite(base, NativeProviderParsers.attr(anchor.groupValues[1], "href")) ?: return@mapNotNull null
        if (num <= 0 || (audio == "sub" && URI(url).path.contains(Regex("-dub(?:/|$)", RegexOption.IGNORE_CASE)))) return@mapNotNull null
        if (limit != null && num > limit) return@mapNotNull null
        if (series != null) {
            val slug = URI(series).path.trim('/').substringAfterLast('/')
            val episodeSlug = URI(url).path.trim('/').substringAfterLast('/')
            val expectedSlug = slug.removeSuffix("-dub")
            val allowed = if (audio == "dub") {
                setOf("$slug-$num", "$expectedSlug-$num-dub", "$expectedSlug-episode-$num-dub", "$slug-episode-$num")
            } else setOf("$slug-$num", "$slug-episode-$num")
            if (episodeSlug !in allowed) return@mapNotNull null
        }
        num to url
    }.toMap()

internal fun noSubPlayerFrames(html: String, base: String): List<String> {
    val frames = iframe.findAll(html).map { it.groupValues[1] }.toMutableList()
    for (row in option.findAll(html)) {
        val tag = row.groupValues[1]
        if (NativeProviderParsers.attr(tag, "data-index").isBlank()) continue
        // A server option contains base64-serialized iframe markup, not encrypted media.
        val markup = NativeProviderParsers.attr(tag, "value").decodeBase64()?.utf8() ?: continue
        frames += iframe.findAll(markup).map { it.groupValues[1] }.toList()
    }
    return frames.mapNotNull { tag ->
        val src = NativeProviderParsers.attr(tag, "src")
        if (src.isBlank()) return@mapNotNull null
        val url = nativeUrl(base, src) ?: return@mapNotNull null
        val host = URI(url).host.lowercase()
        url.takeIf { host.contains("vidmoly") || host.contains("vtbe") || host.contains("streamtape") ||
            host.contains("filemoon") || host.contains("dood") || host.endsWith(".upn.one") ||
            host == "upn.one" || host.contains("byse") }
    }.distinct()
}

internal fun paheEpisodeIds(root: JsonObject, anilistId: Int): Map<Int, String> {
    val series = root["series"] as? JsonObject ?: return emptyMap()
    if (series.text("anilist_id")?.toIntOrNull() != anilistId) return emptyMap()
    return (root["episodes"] as? JsonArray).orEmpty().mapNotNull { row ->
        val item = row as? JsonObject ?: return@mapNotNull null
        val number = (item.text("episode_number") ?: item.text("number"))?.trim()?.substringBefore(' ')?.toIntOrNull()
            ?: return@mapNotNull null
        val id = item.text("id")?.takeIf { it.matches(Regex("[A-Za-z0-9-]{1,100}")) } ?: return@mapNotNull null
        if (number > 0) number to id else null
    }.toMap()
}


internal fun ordinaryPlayerFrames(html: String, page: String): List<String> =
    iframe.findAll(html).flatMap { row ->
        sequenceOf("src", "data-src", "data-lazy-src", "data-aniturbo-src")
            .map { NativeProviderParsers.attr(row.groupValues[1], it) }
            .filter { it.isNotBlank() }
            .mapNotNull { nativeUrl(page, it) }
    }.filter { url ->
        val uri = URI(url)
        uri.path.orEmpty().contains(Regex("(?i)(?:^|/)(?:embed|player|play)(?:[/.]|$)"))
    }.distinct().toList()

internal fun hqSeries(html: String, base: String, expected: Set<String>, audio: String): List<String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val parts = URI(page).path.trim('/').split('/')
        if (parts.size != 2 || parts[0] != "anime-show") return@mapNotNull null
        val slug = parts[1]
        val suffix = if (audio == "dub") "-english-dubbed" else "-english-subbed"
        if (!slug.endsWith(suffix, true)) return@mapNotNull null
        val names = listOf(slug, NativeProviderParsers.attr(row.groupValues[1], "title"))
        page.takeIf { names.any { normalizedNoSubTitle(it) in expected } }
    }.distinct().toList()

internal fun hqEpisodeLinks(data: JsonObject, base: String): Map<Int, String> =
    (data["episodes"] as? JsonArray).orEmpty().mapNotNull { element ->
        val row = element as? JsonObject ?: return@mapNotNull null
        val num = (row.text("meta_number") ?: row.text("number"))?.toIntOrNull() ?: return@mapNotNull null
        val page = row.text("url")?.let { sameSite(base, it) } ?: return@mapNotNull null
        if (num > 0 && URI(page).path.startsWith("/watch/")) num to page else null
    }.toMap()

internal fun saltSeries(html: String, base: String, expected: Set<String>): List<String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val parts = URI(page).path.trim('/').split('/')
        if (parts.size != 2 || parts[0] != "series") return@mapNotNull null
        val names = listOf(parts[1], NativeProviderParsers.attr(row.groupValues[1], "title"),
            NativeProviderParsers.stripTags(row.groupValues[2]))
        page.takeIf { names.any { NativeProviderParsers.normalize(it) in expected } }
    }.distinct().toList()

internal fun saltEpisodeLinks(html: String, base: String, titles: List<String>): Map<Int, String> {
    val listed = anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val parts = URI(page).path.trim('/').split('/')
        if (parts.size != 2 || parts[0] != "episode") return@mapNotNull null
        val coord = Regex("""(?:^|-)(\d+)x(\d+)(?:-|$)""", RegexOption.IGNORE_CASE).find(parts[1])
            ?: return@mapNotNull null
        val season = coord.groupValues[1].toIntOrNull() ?: return@mapNotNull null
        val episode = coord.groupValues[2].toIntOrNull() ?: return@mapNotNull null
        if (episode > 0) Triple(season, episode, page) else null
    }.distinct().toList()
    val marked = titles.mapNotNull {
        Regex("""(?i)\bseason\s+(\d+)\b""").find(it)?.groupValues?.get(1)?.toIntOrNull()
    }.distinct()
    if (marked.size > 1 || titles.any { Regex("""(?i)\b(?:part|cour|final season)\b""").containsMatchIn(it) }) return emptyMap()
    val selected = marked.singleOrNull() ?: listed.map { it.first }.distinct().singleOrNull() ?: return emptyMap()
    return listed.filter { it.first == selected }.associate { it.second to it.third }
}

internal fun mmaniSeries(html: String, base: String, id: Int): List<String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        if (!URI(page).path.matches(Regex("/up/\\d+/?"))) return@mapNotNull null
        val img = Regex("""<img\b([^>]*)>""", RegexOption.IGNORE_CASE).find(row.groupValues[2])
            ?: return@mapNotNull null
        val src = NativeProviderParsers.attr(img.groupValues[1], "src")
        page.takeIf { reanimeCoverAniListId(src) == id }
    }.distinct().toList()

internal fun mmaniEpisodeLinks(html: String, series: String): Map<Int, String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(series, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val uri = URI(page)
        if (uri.path.trimEnd('/') != URI(series).path.trimEnd('/') + "/watch") return@mapNotNull null
        val episode = uri.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("slug=") }
            ?.substringAfter('=')?.toIntOrNull() ?: return@mapNotNull null
        if (episode > 0) episode to page else null
    }.toMap()


internal fun spanishOrigin(provider: String): String = when (provider) {
    "jkanime" -> "https://jkanime.net"
    "tioanime" -> "https://tioanime.com"
    "monoschinos" -> "https://monoschinos.st"
    "animeflv" -> "https://animeflv.or.at"
    else -> error("Unknown Spanish provider")
}

internal fun spanishTitle(value: String): String = NativeProviderParsers.normalize(
    value.replace(Regex("""(?i)(?:[\s-]+)(?:sub[\s-]+espa[nñ]ol|subtitulado|espa[nñ]ol)$"""), ""),
)

internal fun spanishSeries(html: String, base: String, provider: String, expected: Set<String>): List<String> =
    anchors.findAll(html).mapNotNull { row ->
        val page = sameSite(base, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        val parts = URI(page).path.trim('/').split('/')
        val slug = if (provider == "jkanime") {
            parts.singleOrNull()?.takeIf { it.isNotBlank() && it !in setOf("buscar", "directorio", "login", "registro") }
        } else parts.takeIf { it.size == 2 && it.first() == "anime" }?.last()
        if (slug == null || Regex("""(?i)(?:^|[-\s])(?:latino|doblado|dub)(?:$|[-\s])""").containsMatchIn(slug)) return@mapNotNull null
        page.takeIf { spanishTitle(slug) in expected }
    }.distinct().toList()

internal fun spanishEpisodeNumber(url: String, series: String, provider: String): Int? {
    if (sameSite(series, url) == null) return null
    val slug = URI(series).path.trim('/').substringAfterLast('/')
    val path = URI(url).path.trim('/')
    val clean = Regex.escape(slug.removeSuffix("-sub-espanol"))
    val match = when (provider) {
        "jkanime" -> Regex("^" + Regex.escape(slug) + """/(\d+)$""").matchEntire(path)
        "tioanime" -> Regex("^ver/$clean-(\\d+)$").matchEntire(path)
        "monoschinos" -> Regex("^ver/$clean-episodio-(\\d+)$").matchEntire(path)
        "animeflv" -> Regex("""^\d{4}/\d{2}/\d{2}/$clean-episodio-(\d+)$""").matchEntire(path)
        else -> null
    }
    return match?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }
}

internal fun spanishJsonEpisodes(rows: List<JsonElement>, series: String, provider: String): Map<Int, String> =
    rows.mapNotNull { element ->
        val item = element as? JsonObject ?: return@mapNotNull null
        val number = (item.text("number") ?: item.text("episodio"))?.toIntOrNull() ?: return@mapNotNull null
        val url = (item.text("permalink") ?: item.text("url"))?.let { sameSite(series, it) } ?: return@mapNotNull null
        if (spanishEpisodeNumber(url, series, provider) == number) number to url else null
    }.toMap()

internal fun spanishEpisodeLinks(html: String, series: String, provider: String, json: Json): Map<Int, String> {
    val results = anchors.findAll(html).mapNotNull { row ->
        val url = sameSite(series, NativeProviderParsers.attr(row.groupValues[1], "href")) ?: return@mapNotNull null
        spanishEpisodeNumber(url, series, provider)?.let { it to url }
    }.toMap().toMutableMap()
    if (provider == "animeflv") {
        val script = Regex("""<script\b([^>]*)>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        for (tag in script.findAll(html)) {
            if ("animeflv-episodes-data" !in NativeProviderParsers.attr(tag.groupValues[1], "class").split(' ')) continue
            val rows = runCatching { json.parseToJsonElement(tag.groupValues[2]) as? JsonArray }.getOrNull()
            results.putAll(spanishJsonEpisodes(rows.orEmpty(), series, provider))
        }
    }
    return results
}
