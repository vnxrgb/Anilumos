package com.anilili.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Test

class AuthorizedAnivexaApiTest {
    private fun obj(value: String) = Json.parseToJsonElement(value) as JsonObject

    @Test fun `catalogue preserves exact episode numbers and provider episode identity`() {
        val root = obj("""{"animesalt":{"episodes":{"sub":[{"number":3,"id":"watch/animesalt/42/sub/animesalt-season-2-ep-3"},{"number":7,"id":"https://example.test/other"}],"dub":[]}}}""")
        assertEquals(setOf(3, 7), parseAuthorizedAvailability(root, "animesalt").sub)
        assertEquals("watch/animesalt/42/sub/animesalt-season-2-ep-3", authorizedEpisodePath(root, "animesalt", 42, "sub", 3))
        assertNull(authorizedEpisodePath(root, "animesalt", 42, "sub", 7))
        assertNull(authorizedEpisodePath(root, "animesalt", 43, "sub", 3))
    }

    @Test fun `standard streams and subtitle metadata are accepted without custom extraction`() {
        val root = obj("""{"anilistId":42,"audio":"sub","episode":3,"streams":[{"url":"https://example.test/master.m3u8","type":"hls","subtitles":[{"url":"https://example.test/en.vtt","srclang":"en","label":"English"}]}]}""")
        val result = parseAuthorizedSources(root, 42, "sub", 3)
        assertEquals(1, result.streams.size)
        assertEquals("en", result.subtitles.single().language)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `mismatched title is rejected`() {
        parseAuthorizedSources(obj("""{"anilistId":43,"audio":"sub","episode":3,"streams":[]}"""), 42, "sub", 3)
    }

    @Test fun `non HTTPS and credentials in URLs are rejected`() {
        assertFalse(authorizedHttps("http://example.test/video"))
        assertFalse(authorizedHttps("https://user@example.test/video"))
        assertFalse(authorizedHttps("file:///tmp/video"))
    }
}
