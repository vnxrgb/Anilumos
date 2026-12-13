package com.anilili.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class SmartNextDownloadsTest {
    @Test fun `prefetch starts at sixty percent for every supported window size`() {
        listOf(1, 2, 3, 5).forEach { count ->
            val options = SmartNextDownloads.Options(count = count)
            assertEquals((4 until 4 + count).map(Int::toDouble), SmartNextDownloads.upcomingNumbers(4.0, options.count))
            assertFalse(SmartNextDownloads.shouldPrefetch(719_999L, 1_200_000L))
            assertTrue(SmartNextDownloads.shouldPrefetch(720_000L, 1_200_000L))
            assertTrue(SmartNextDownloads.shouldPrefetch(900_000L, 1_200_000L))
        }
    }

    @Test fun `invalid playback clocks never start prefetch`() {
        assertFalse(SmartNextDownloads.shouldPrefetch(10_000L, 0L))
        assertFalse(SmartNextDownloads.shouldPrefetch(-1L, 1_200_000L))
        assertFalse(SmartNextDownloads.shouldPrefetch(50_000L, 50_000L))
    }

    @Test fun `only the immediately following whole episode can be scheduled`() {
        assertEquals(2.0, SmartNextDownloads.nextNumber("1") ?: -1.0, 0.0)
        assertEquals(14.0, SmartNextDownloads.nextNumber("13.0") ?: -1.0, 0.0)
    }

    @Test fun `specials and malformed episode numbers never create a replacement`() {
        listOf("0", "-1", "1.5", "NaN", "Infinity", "special", "", "2147483647").forEach {
            assertNull(SmartNextDownloads.nextNumber(it))
        }
    }
    private fun episode(category: String = "sub", variant: String = "ssub",
        saved: Int = 0, pending: Boolean = false, automatic: Boolean = true,
        state: EpisodeDownloadState = EpisodeDownloadState.COMPLETED,
        bytes: Long = 100L * 1024 * 1024, total: Long? = null
    ) = EpisodeDownload(
        id = "test", uri = "https://example.invalid/video",
        metadata = EpisodeDownloadMetadata(anilistId = 1, seriesTitle = "Test",
            episodeNumber = "2", provider = "test", category = category,
            variant = variant, automaticNext = automatic),
        state = state, percent = null, bytesDownloaded = bytes, contentLength = total,
        updatedAtMs = 0, subtitleTotal = 2, subtitleDownloaded = saved,
        subtitlesPending = pending,
    )

    @Test fun `soft sub replacement needs saved subtitles and a completed video`() {
        assertFalse(SmartNextDownloads.readyForReplacement(episode(), true))
        assertFalse(SmartNextDownloads.readyForReplacement(episode(saved = 1, pending = true), true))
        assertFalse(SmartNextDownloads.readyForReplacement(episode(saved = 1, state = EpisodeDownloadState.DOWNLOADING), true))
        assertTrue(SmartNextDownloads.readyForReplacement(episode(saved = 1), true))
        assertTrue(SmartNextDownloads.readyForReplacement(episode(variant = "hsub"), true))
        assertTrue(SmartNextDownloads.readyForReplacement(episode(category = "dub", variant = "dub"), true))
        assertTrue(SmartNextDownloads.readyForReplacement(episode(), false))
    }

    @Test fun `allowance counts automatic reservations but not manual episodes`() {
        val gib = 1024L * 1024 * 1024
        assertTrue(SmartNextDownloads.hasBudget(listOf(episode(automatic = false, bytes = gib)), gib / 2, 1))
        assertFalse(SmartNextDownloads.hasBudget(listOf(episode(state = EpisodeDownloadState.QUEUED,
            total = gib * 3 / 4)), gib / 2, 1))
        assertTrue(SmartNextDownloads.hasBudget(listOf(episode(bytes = gib / 4)), gib / 2, 1))
    }
}
