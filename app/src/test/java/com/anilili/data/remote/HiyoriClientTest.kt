package com.anilili.data.remote

import com.anilili.data.model.SourceVariant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class HiyoriClientTest {
    private fun obj(value: String) = Json.parseToJsonElement(value) as JsonObject

    @Test fun onlyMatchingPublishedIdsAreRetained() {
        val root = obj("""{"mappings":{"anilistId":42},"providers":{"kiwi":{"episodes":{"sub":[
            {"id":"watch/kiwi/42/sub/fixture-1","number":1},
            {"id":"watch/kiwi/43/sub/fixture-2","number":2},
            {"id":"watch/kiwi/42/dub/fixture-3","number":3},
            {"id":"https://example.test/watch","number":4}
        ],"dub":[]}}}}""")
        val rows = hiyoriEpisodes(root, 42).provider("kiwi")!!.sub
        assertEquals(listOf(1.0), rows.map { it.number })
        assertEquals("hiyori:watch/kiwi/42/sub/fixture-1", rows.single().pipeId)
        assertTrue(hiyoriEpisodes(root, 43).isEmpty)
    }

    @Test fun subtitlesAndSkipWindowsArePreserved() {
        val root = obj("""{"streams":[{"url":"https://example.test/fixture.m3u8","type":"hls","quality":"720p"},
            {"url":"http://example.test/no","type":"hls"}],
            "subtitles":[{"file":"https://example.test/en.vtt","label":"English","language":"en"}],
            "intro":{"start":0,"end":90},"outro":{"start":1200,"end":1290}}""")
        val result = hiyoriSources(root,"kiwi",SourceVariant.SOFT_SUB)
        assertEquals(1,result.streams.size)
        assertEquals("en",result.subtitles.single().language)
        assertEquals(90.0,result.skip!!.introEnd!!,0.0)
        assertTrue(runCatching { hiyoriSources(root,"kiwi",SourceVariant.HARD_SUB) }.isFailure)
    }

    @Test fun independentBackendRejectsCrossTitleAndAudioIds() {
        assertTrue(hiyoriPath("watch/kiwi/42/sub/fixture-1","kiwi",42,"sub"))
        assertFalse(hiyoriPath("watch/kiwi/42/sub/fixture-1","kiwi",43,"sub"))
        assertFalse(hiyoriPath("watch/kiwi/42/sub/fixture-1","kiwi",42,"dub"))
    }

    @Test fun noFallbackForAccessRefusalOrRateLimit() {
        assertTrue(hiyoriTemporaryFailure(SocketTimeoutException()))
        assertTrue(hiyoriTemporaryFailure(MiruroCatalogApi.ApiRefusal(503,"fixture")))
        assertFalse(hiyoriTemporaryFailure(MiruroCatalogApi.ApiRefusal(403,"fixture")))
        assertFalse(hiyoriTemporaryFailure(MiruroCatalogApi.ApiRefusal(429,"fixture")))
        assertFalse(hiyoriTemporaryFailure(IOException("HTTP 401")))
        assertFalse(hiyoriPath("watch/kiwi/42/sub/../evil","kiwi",42,"sub"))
    }
}
