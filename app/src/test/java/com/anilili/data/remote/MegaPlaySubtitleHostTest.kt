package com.anilili.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MegaPlaySubtitleHostTest {
    private val origin = "https://metadata.example"
    private val subtitle = "https://subtitles.example/anime/0123456789abcdef0123456789abcdef/abcdef0123456789abcdef0123456789/subtitles/en.vtt?x=1%2F2"

    @Test
    fun `preserves the advertised subtitle host path and query`() {
        assertEquals(subtitle, megaPlaySubtitleUrl(subtitle, origin))
    }

    @Test
    fun `resolves relative references against metadata origin`() {
        assertEquals("https://metadata.example/subs/en.vtt", megaPlaySubtitleUrl("/subs/en.vtt", origin))
        assertEquals("https://subtitles.example/en.vtt", megaPlaySubtitleUrl("//subtitles.example/en.vtt", origin))
    }

    @Test
    fun `rejects malformed and unsupported references`() {
        assertNull(megaPlaySubtitleUrl("", origin))
        assertNull(megaPlaySubtitleUrl("file:///tmp/sub.vtt", origin))
        assertNull(megaPlaySubtitleUrl("https://[bad", origin))
    }
}
