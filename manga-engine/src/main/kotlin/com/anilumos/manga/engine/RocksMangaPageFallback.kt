package com.anilumos.manga.engine

import okhttp3.HttpUrl
import okhttp3.Request
import org.jsoup.Jsoup
import org.koitharu.kotatsu.parsers.model.MangaChapter
import org.koitharu.kotatsu.parsers.model.MangaPage
import java.io.IOException

/** Alternate static reader markup for RocksManga, used only after a parser-layout failure.
 * Never scans outside recognized reader containers, executes scripts or bypasses access errors. */
internal object RocksMangaPageFallback {
    private const val MAX_HTML = 2L * 1024 * 1024
    private val containers = listOf("#ch-images", "div.reading-content")
    fun extract(html: String, url: HttpUrl, scope: SourceScope): List<String> {
        val doc = Jsoup.parse(html, url.toString())
        for (selector in containers) {
            val container = doc.selectFirst(selector) ?: continue
            val pages = container.select("img").mapNotNull { img ->
                sequenceOf("data-src", "data-lazy-src", "data-original", "src")
                    .map { img.attr(it).trim() }.filter { it.isNotBlank() }
                    .mapNotNull { raw -> url.resolve(raw) }
                    .firstOrNull { candidate ->
                        scope.permitsImage(candidate) &&
                            !candidate.encodedPath.substringAfterLast('/').lowercase().let {
                                it.contains("placeholder") || it.contains("loading") || it.contains("spinner") || it == "blank.gif"
                            }
                    }?.toString()
            }.distinct()
            if (pages.isNotEmpty() && pages.size <= 500) return pages
        }
        return emptyList()
    }

    fun load(chapter: MangaChapter, domain: String, scope: SourceScope, session: SourceSession): List<MangaPage> {
        require(scope.sourceName == "ROCKSMANGA" && chapter.source.name == scope.sourceName)
        val url = scope.requireUrl(chapter.url, "https://$domain/")
        val request = Request.Builder().url(url).header("Accept", "text/html").build()
        session.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ProviderCompatibilityException("CHAPTER_HTTP_ERROR", "PAGE_LIST", response.code)
            val body = response.body
            if (body.contentLength() > MAX_HTML) throw IOException("Chapter metadata too large")
            val input = body.source()
            input.request(MAX_HTML + 1)
            if (input.buffer.size > MAX_HTML) throw IOException("Chapter metadata too large")
            return extract(input.readUtf8(), url, scope).map { image ->
                val id = java.util.UUID.nameUUIDFromBytes(image.toByteArray(Charsets.UTF_8)).mostSignificantBits
                MangaPage(id = id, url = image, preview = null, source = chapter.source)
            }
        }
    }
}
