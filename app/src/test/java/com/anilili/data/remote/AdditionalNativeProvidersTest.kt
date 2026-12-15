package com.anilili.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdditionalNativeProvidersTest {
    @Test fun dunyaCatalogueAndOrdinaryMedia() {
        val page = """<script>window.data={"episodes":[{"episodeNumber":1,"streamId":"fixture"},{"episodeNumber":2,"streamId":null}]}</script>"""
        assertEquals(setOf(1), dunyaEpisodes(page, Json))
        val playback = """{"stream":{"source":"https://example.test/master.m3u8","subtitles":[{"src":"https://example.test/en.vtt","srclang":"en"}]}}"""
        assertEquals("https://example.test/master.m3u8", dunyaSources(playback, Json, "https://example.test/").streams.single().url)
        assertEquals("en", dunyaSources(playback, Json, "https://example.test/").subtitles.single().language)
        val serialized = kotlinx.serialization.json.JsonPrimitive(page).toString()
        assertEquals(setOf(1), dunyaEpisodes(serialized, Json))
    }

    @Test fun paheRejectsWrongIdentityAndPreservesSparseEpisodeNumbers() {
        val root = Json.parseToJsonElement("""{"series":{"anilist_id":42},"episodes":[{"id":"fixture-1","episode_number":1},{"id":"fixture-3","episode_number":3}]}""") as JsonObject
        assertEquals(mapOf(1 to "fixture-1", 3 to "fixture-3"), paheEpisodeIds(root, 42))
        assertTrue(paheEpisodeIds(root, 43).isEmpty())
    }

    @Test fun noSubMatchesOnlyRequestedTitleAndAudio() {
        val html = """<a href="/anime/example-title/">Example Title</a><a href="/anime/example-title-dub/">Example Title Dub</a><a href="/anime/example-title-season-2/">Example Title Season 2</a>"""
        val base = "https://example.test"
        assertEquals(listOf("$base/anime/example-title/"), noSubSeries(html, base, setOf("exampletitle"), "sub"))
        assertEquals(listOf("$base/anime/example-title-dub/"), noSubSeries(html, base, setOf("exampletitle"), "dub"))
        val episodes = """<li data-index="0"><a href="/watch/example-1/"><span class="epl-num">1</span></a></li>"""
        assertEquals(mapOf(1 to "$base/watch/example-1/"), noSubEpisodeLinks(episodes, base, "sub"))
    }
}
