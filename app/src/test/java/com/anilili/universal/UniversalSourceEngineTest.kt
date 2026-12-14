package com.anilili.universal

import java.net.URI
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class UniversalSourceEngineTest {
    private val movie = UniversalRequest(UniversalTitle(1, UniversalKind.MOVIE, "Fixture"))
    private fun stream(url: String) = UniversalStream(
        URI(url), UniversalFormat.MP4, 720, attribution = "Synthetic test fixture"
    )
    private fun source(name: String, results: Flow<UniversalStream>) = object : UniversalSource {
        override val id = name
        override val reviewedHosts = setOf("media.example.org")
        override fun supports(request: UniversalRequest) = true
        override fun streams(request: UniversalRequest) = results
    }

    @Test fun validatesMovieAndEpisodeIdentity() {
        val tv = UniversalTitle(2, UniversalKind.SERIES, "Fixture series")
        assertEquals(2, UniversalRequest(tv, 1, 2).episode)
        assertTrue(runCatching { UniversalRequest(tv) }.isFailure)
        assertTrue(runCatching { movie.copy(season = 1, episode = 1) }.isFailure)
        assertTrue(runCatching { UniversalRequest(tv, 1, 0) }.isFailure)
    }

    @Test fun deduplicatesAndRejectsUnreviewedUrls() = runBlocking {
        val good = stream("https://media.example.org/movie.mp4")
        val events = UniversalSourceEngine(listOf(source("fixture", flowOf(
            good, good, stream("http://media.example.org/movie.mp4"),
            stream("https://media.example.org.evil.example/movie.mp4"),
            stream("https://media.example.org@evil.example/movie.mp4")
        )))).resolve(movie).toList()
        assertEquals(listOf(good), events.filterIsInstance<UniversalEvent.Found>().map { it.stream })
        assertEquals(1, events.filterIsInstance<UniversalEvent.Finished>().size)
    }

    @Test fun oneFailureDoesNotHideAnotherSourcesResult() = runBlocking {
        val bad = source("failure", flow { error("fixture failure") })
        val good = source("working", flowOf(stream("https://media.example.org/ok.mp4")))
        val events = UniversalSourceEngine(listOf(bad, good)).resolve(movie).toList()
        assertEquals(1, events.filterIsInstance<UniversalEvent.Found>().size)
        assertEquals(listOf(UniversalEvent.Failed("failure", SourceFailure.UNAVAILABLE)),
            events.filterIsInstance<UniversalEvent.Failed>())
    }

    @Test fun slowSourceTimesOut() = runBlocking {
        val slow = source("slow", flow { delay(5_000); emit(stream("https://media.example.org/slow.mp4")) })
        val events = UniversalSourceEngine(listOf(slow), timeoutMs = 30).resolve(movie).toList()
        assertEquals(listOf(UniversalEvent.Failed("slow", SourceFailure.TIMEOUT)),
            events.filterIsInstance<UniversalEvent.Failed>())
    }
}
