package com.anilili.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartDownloadManualRemovalTest {
    @Test fun removedEpisodeDoesNotSuppressOtherEpisodesOrAudioCategories() {
        val removed = EpisodeDownloads.idFor(123, "sub", "4")
        val suppressed = setOf(removed)
        assertTrue(SmartNextDownloads.isSuppressed(removed, suppressed))
        assertFalse(SmartNextDownloads.isSuppressed(EpisodeDownloads.idFor(123, "sub", "5"), suppressed))
        assertFalse(SmartNextDownloads.isSuppressed(EpisodeDownloads.idFor(123, "dub", "4"), suppressed))
        assertFalse(SmartNextDownloads.isSuppressed(EpisodeDownloads.idFor(456, "sub", "4"), suppressed))
        assertFalse(SmartNextDownloads.isSuppressed(removed, suppressed - removed))
    }
}
