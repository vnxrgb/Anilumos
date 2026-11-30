package com.anilumos.manga.engine

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class RocksMangaPageFallbackTest {
    private val scope = SourceScope("ROCKSMANGA", setOf("rocksmanga.com"))
    private val url = "https://rocksmanga.com/chapter/fixture".toHttpUrl()

    @Test fun alternateReaderContainerSupportsLazyImages() {
        val html = """<img src="/advert.png"><div class="reading-content">
          <img data-lazy-src="/first.jpg" src="/loading.gif">
          <img data-original="/second.webp">
          <img src="/second.webp">
          <img src="https://unknown.example/third.jpg">
          <img src="http://rocksmanga.com/insecure.png">
        </div>"""
        assertEquals(listOf("https://rocksmanga.com/first.jpg", "https://rocksmanga.com/second.webp"),
            RocksMangaPageFallback.extract(html, url, scope))
    }
    @Test fun ignoresImagesOutsideReaderAndEmptyPlaceholders() {
        assertTrue(RocksMangaPageFallback.extract("<img src='/cover.jpg'>", url, scope).isEmpty())
        assertTrue(RocksMangaPageFallback.extract("<div id='ch-images'><img src='/loading.gif'></div>", url, scope).isEmpty())
    }
}
