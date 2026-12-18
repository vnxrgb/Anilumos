package com.anilili.universal

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.*
import org.junit.Test

class NativeMediaSourceTest {
    private val hosts = setOf("media.example.org")
    private val source = NativeMediaSource("https://api.example.org/authorized/".toHttpUrl(), hosts)
    private val movie = UniversalTitle(0, UniversalKind.MOVIE, "Movie", imdbId = "tt1234567")
    private val series = UniversalTitle(0, UniversalKind.SERIES, "Series", imdbId = "tt7654321")

    @Test fun mapsMovieAndEpisodeToSeparateResources() {
        assertEquals("/authorized/stream/movie/tt1234567.json", source.resource(UniversalRequest(movie)).encodedPath)
        assertEquals("tt7654321:2:3.json", source.resource(UniversalRequest(series, 2, 3)).pathSegments.last())
        assertFalse(source.supports(UniversalRequest(UniversalTitle(1, UniversalKind.MOVIE, "TMDB only"))))
    }

    @Test fun acceptsReviewedDirectStreamsAndFiltersUnsafeCandidates() {
        val result = decodeNativeStreams("""{"streams":[
            {"url":"https://media.example.org/video.m3u8","name":"Authorized","subtitles":[{"url":"https://media.example.org/en.vtt","lang":"en"},{"url":"https://other.example.org/evil.vtt","lang":"en"}]},
            {"url":"https://media.example.org/video.m3u8"},
            {"url":"https://media.example.org/embed/movie/123"},
            {"url":"https://media.example.org.evil.example/video.mp4"},
            {"url":"http://media.example.org/video.mp4"},
            {"url":"https://media.example.org/headers.mp4","behaviorHints":{"proxyHeaders":{"request":{"Cookie":"fixture"}}}},
            {"url":"https://media.example.org/web.mp4","behaviorHints":{"notWebReady":true}},
            {"infoHash":"fixture"},
            {"url":"https://media.example.org/video.mpd"}
        ]}""", hosts)
        assertEquals(listOf(UniversalFormat.HLS, UniversalFormat.DASH), result.map { it.format })
        assertEquals(1, result.first().subtitles.size)
        assertTrue(result.none { it.downloadsAllowed })
    }
}
