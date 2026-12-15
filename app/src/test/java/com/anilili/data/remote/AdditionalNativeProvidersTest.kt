package com.anilili.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdditionalNativeProvidersTest {
    @Test fun hqSeparatesExplicitAudioAndRejectsWrongTitle() {
        val base = "https://example.test"
        val html = """<a href="/anime-show/example-english-subbed/">Example</a><a href="/anime-show/example-english-dubbed/">Example</a><a href="/anime-show/example-season-2-english-subbed/">Other</a>"""
        assertEquals(listOf("$base/anime-show/example-english-subbed/"), hqSeries(html, base, setOf("example"), "sub"))
        assertEquals(listOf("$base/anime-show/example-english-dubbed/"), hqSeries(html, base, setOf("example"), "dub"))
    }

    @Test fun saltDoesNotGuessBetweenSeasons() {
        val base = "https://example.test"
        val html = """<a href="/episode/example-1x1/">One</a><a href="/episode/example-2x1/">Two</a>"""
        assertTrue(saltEpisodeLinks(html, base, listOf("Example")).isEmpty())
        assertEquals(mapOf(1 to "$base/episode/example-2x1/"), saltEpisodeLinks(html, base, listOf("Example Season 2")))
    }

    @Test fun mmaniRequiresExactCoverIdentityAndActualEpisodeLinks() {
        val base = "https://example.test"
        val html = """<a href="/up/7"><img src="https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx42-fixture.jpg"></a>"""
        assertEquals(listOf("$base/up/7"), mmaniSeries(html, base, 42))
        assertTrue(mmaniSeries(html, base, 43).isEmpty())
        val links = """<a href="/up/7/watch/?slug=01">One</a><a href="/up/8/watch/?slug=02">Other</a>"""
        assertEquals(mapOf(1 to "$base/up/7/watch/?slug=01"), mmaniEpisodeLinks(links, "$base/up/7"))
    }

    @Test fun publishedPlayerFramesIgnoreNonPlayerAndInsecureUrls() {
        val html = """<iframe src="https://example.test/embed/fixture"></iframe><iframe src="http://example.test/embed/bad"></iframe><iframe src="https://example.test/ad"></iframe>"""
        assertEquals(listOf("https://example.test/embed/fixture"), ordinaryPlayerFrames(html, "https://example.test/watch/1"))
    }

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

    // Exercise the production adapter from catalogue to source, with synthetic HTTPS responses.
    // No provider fallback, external network, copyrighted media or live-site assumptions.
    private val fixtureMedia = com.anilili.data.model.Media(
        id = 42, idMal = 84, episodes = 2,
        title = com.anilili.data.model.MediaTitle(english = "Example"),
    )

    private fun fixtureProvider(
        route: (okhttp3.Request) -> String?,
    ): AdditionalNativeProviders {
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = route(request) ?: error("Unexpected fixture request: " + request.url.encodedPath)
            okhttp3.Response.Builder()
                .request(request)
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(okhttp3.ResponseBody.create(null, body))
                .build()
        }.build()
        return AdditionalNativeProviders(client, Json { ignoreUnknownKeys = true })
    }

    private fun verifyFixture(
        name: String,
        provider: AdditionalNativeProviders,
        expectedUrl: String,
        audio: String = "sub",
    ) {
        val catalogue = provider.availability(name, fixtureMedia)
        assertEquals(setOf(1), if (audio == "dub") catalogue.dub else catalogue.sub)
        val result = provider.sources(name, fixtureMedia, audio, 1)
        assertEquals(listOf(expectedUrl), result.streams.map { it.url })
    }

    @Test fun dunyaCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/en/anime/84" -> """{"episodes":[{"episodeNumber":1,"streamId":"fixture"}]}"""
                "/en/play/84/1" -> """{"stream":{"source":"https://example.test/one.m3u8","subtitles":[{"src":"https://example.test/en.vtt","srclang":"en"}]}}"""
                else -> null
            }
        }
        verifyFixture("animedunya", provider, "https://example.test/one.m3u8")
        assertEquals("en", provider.sources("animedunya", fixtureMedia, "sub", 1).subtitles.single().language)
    }

    @Test fun noSubRejectsUnrelatedRowsAndOutOfRangeEpisodes() {
        val base = "https://example.test"
        val html = """<li data-index="0"><a href="/watch/example-dub-1/"><span class="epl-num">1</span></a></li>
            <li data-index="1"><a href="/watch/unrelated-dub-2/"><span class="epl-num">2</span></a></li>
            <li data-index="2"><a href="/watch/example-dub-1164/"><span class="epl-num">1164</span></a></li>
            <li data-index="3"><a href="/watch/example-2/"><span class="epl-num">2</span></a></li>"""
        assertEquals(mapOf(1 to "$base/watch/example-dub-1/"),
            noSubEpisodeLinks(html, base, "dub", "$base/anime/example-dub/", 12))
    }

    @Test fun noSubCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/" -> """<a href="/anime/example/">Example</a>"""
                "/anime/example/" -> """<li data-index="0"><a href="/watch/example-1/"><span class="epl-num">1</span></a></li>"""
                "/watch/example-1/" -> """<iframe src="https://vidmoly.example.test/embed/fixture"></iframe>"""
                else -> null
            }
        }
        verifyFixture("animenosub", provider, "https://vidmoly.example.test/embed/fixture")
    }

    @Test fun pahenimeCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/api/catalog/find" -> """{"data":[{"anilist_id":42,"id":"fixture"}]}"""
                "/api/anime/fixture" -> """{"series":{"anilist_id":42},"episodes":[{"id":"fixture-1","episode_number":1}]}"""
                else -> null
            }
        }
        verifyFixture("pahenime", provider, "https://pahenime.com/player?id=fixture-1")
    }

    @Test fun hqCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/" -> """"search_actions":"fixture""""
                "/wp-admin/admin-ajax.php" -> when (req.url.queryParameter("action")) {
                    "instant_search" -> """{"success":true,"data":{"html":"<a href='/anime-show/example-english-subbed/'>Example</a>"}}"""
                    "get_episodes" -> """{"success":true,"data":{"max_episodes_page":1,"episodes":[{"meta_number":1,"url":"/watch/example-1/"}]}}"""
                    else -> null
                }
                "/anime-show/example-english-subbed/" -> """<body class="postid-7"></body>"""
                "/watch/example-1/" -> """<iframe src="https://example.test/embed/fixture"></iframe>"""
                else -> null
            }
        }
        verifyFixture("anihq", provider, "https://example.test/embed/fixture")
    }

    @Test fun saltCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/" -> """<a href="/series/example/">Example</a>"""
                "/series/example/" -> """<a href="/episode/example-1x1/">One</a>"""
                "/episode/example-1x1/" -> """<iframe src="https://example.test/embed/fixture"></iframe>"""
                else -> null
            }
        }
        verifyFixture("animesalt", provider, "https://example.test/embed/fixture")
    }

    @Test fun mmaniCatalogueToSourceFixture() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/ajax.php" -> """<a href="/up/7"><img src="https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx42-fixture.jpg"></a>"""
                "/up/7" -> """<a href="/up/7/watch/?slug=01">One</a>"""
                "/up/7/watch/" -> """<iframe src="https://example.test/embed/fixture"></iframe>"""
                else -> null
            }
        }
        verifyFixture("mmani", provider, "https://example.test/embed/fixture")
    }


    @Test fun spanishCatalogueToSourceFixtures() {
        val cases = listOf(
            Triple("jkanime", "/example/", "/example/1/"),
            Triple("tioanime", "/anime/example", "/ver/example-1"),
            Triple("monoschinos", "/anime/example-sub-espanol", "/ver/example-episodio-1"),
            Triple("animeflv", "/anime/example/", "/2026/01/01/example-episodio-1/"),
        )
        for ((name, series, episode) in cases) {
            val provider = fixtureProvider { req ->
                when (req.url.encodedPath) {
                    series -> if (name == "animeflv")
                        """<script class="animeflv-episodes-data">[{"number":1,"permalink":"$episode"}]</script>"""
                    else """<a href="$episode">Episode 1</a>"""
                    episode -> """<iframe src="https://example.test/embed/fixture"></iframe>"""
                    else -> """<a href="$series">Example</a>"""
                }
            }
            verifyFixture(name, provider, "https://example.test/embed/fixture")
            assertTrue(provider.availability(name, fixtureMedia).dub.isEmpty())
        }
    }

    @Test fun spanishWrongSeasonAndExternalLinksAreRejected() {
        val base = "https://example.test"
        val series = "$base/anime/example"
        val page = """<a href="/ver/example-1">One</a><a href="/ver/example-season-2-2">Wrong season</a><a href="https://elsewhere.test/ver/example-3">Wrong host</a>"""
        assertEquals(mapOf(1 to "$base/ver/example-1"), spanishEpisodeLinks(page, series, "tioanime", Json))
        assertEquals(emptyList<String>(), spanishSeries("""<a href="/anime/example-season-2">Example</a>""", base, "tioanime", setOf("example")))
    }

    @Test fun jkAnimePaginatedCatalogueUsesOnlyPublishedEpisodeNumbers() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/buscar/Example" -> """<a href="/example/">Example</a>"""
                "/example/" -> """<a href="/example/1/">Latest episode</a><meta name="csrf-token" content="fixture"><script>var endpoint = "/ajax/episodes/7/";</script>"""
                "/ajax/episodes/7/1" -> {
                    assertEquals("POST", req.method)
                    """{"last_page":2,"data":[{"number":1,"url":"/example/1/"}]}"""
                }
                "/ajax/episodes/7/2" -> """{"last_page":2,"data":[{"number":2,"url":"/example/2/"},{"number":3,"url":"/other/3/"}]}"""
                "/example/2/" -> """<iframe src="https://example.test/embed/two"></iframe>"""
                else -> null
            }
        }
        assertEquals(setOf(1, 2), provider.availability("jkanime", fixtureMedia).sub)
        assertEquals("https://example.test/embed/two", provider.sources("jkanime", fixtureMedia, "sub", 2).streams.single().url)
    }

    @Test fun monosChinosPaginatedCatalogueKeepsEpisodeIdentity() {
        val provider = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/buscar" -> """<a href="/anime/example-sub-espanol">Example</a>"""
                "/anime/example-sub-espanol" -> """<div class="caplist" data-ajax="/catalogue/7"></div>"""
                "/catalogue/7" -> """{"paginate_url":"/catalogue/pages/7","perpage":1,"eps":[1,2]}"""
                "/catalogue/pages/7" -> when (req.url.queryParameter("p")) {
                    "1" -> """{"caps":[{"episodio":1,"url":"/ver/example-episodio-1"}]}"""
                    "2" -> """{"caps":[{"episodio":2,"url":"/ver/example-episodio-2"},{"episodio":3,"url":"/ver/unrelated-episodio-3"}]}"""
                    else -> null
                }
                "/ver/example-episodio-2" -> """<iframe data-src="https://example.test/player/two"></iframe>"""
                else -> null
            }
        }
        assertEquals(setOf(1, 2), provider.availability("monoschinos", fixtureMedia).sub)
        assertEquals("https://example.test/player/two", provider.sources("monoschinos", fixtureMedia, "sub", 2).streams.single().url)
    }

    @Test fun spanishSourceDoesNotInventDubOrMissingEpisode() {
        for (name in listOf("jkanime", "tioanime", "monoschinos", "animeflv")) {
            val provider = fixtureProvider { error("A dub must be rejected before any request") }
            assertTrue(runCatching { provider.sources(name, fixtureMedia, "dub", 1) }.exceptionOrNull() is IllegalArgumentException)
        }
        val tio = fixtureProvider { req ->
            when (req.url.encodedPath) {
                "/directorio" -> """<a href="/anime/example">Example</a>"""
                "/anime/example" -> """<a href="/ver/example-1">Episode 1</a>"""
                "/ver/example-1" -> """<iframe src="http://example.test/embed/insecure"></iframe><iframe src="https://example.test/ad"></iframe>"""
                else -> null
            }
        }
        assertEquals(setOf(1), tio.availability("tioanime", fixtureMedia).sub)
        assertTrue(runCatching { tio.sources("tioanime", fixtureMedia, "sub", 2) }.exceptionOrNull()?.message == "Episode not listed")
        assertTrue(runCatching { tio.sources("tioanime", fixtureMedia, "sub", 1) }.exceptionOrNull()?.message == "No published HTTPS player frame")
    }

    @Test fun animeFlvJsonDoesNotTrustAnEpisodeNumberThatDisagreesWithItsUrl() {
        val series = "https://example.test/anime/example/"
        val html = """<script class="animeflv-episodes-data">[
            {"number":1,"permalink":"/2026/01/01/example-episodio-1/"},
            {"number":2,"permalink":"/2026/01/01/example-episodio-3/"},
            {"number":3,"permalink":"https://other.test/2026/01/01/example-episodio-3/"},
            {"number":4,"permalink":"/2026/01/01/example-season-2-episodio-4/"}
        ]</script>"""
        assertEquals(mapOf(1 to "https://example.test/2026/01/01/example-episodio-1/"),
            spanishEpisodeLinks(html, series, "animeflv", Json))
    }
}
