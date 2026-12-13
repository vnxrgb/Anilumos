package com.anilili.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class SmartDownloadsTest {
    private val gb = 1024L * 1024 * 1024
    private val options = SmartDownloadOptions(enabled = true, count = 3, storageGb = 5)

    @Test fun budgetCountsExistingAndReservedBytes() {
        assertEquals(2, SmartDownloads.slots(options, 3 * gb, gb, 10 * gb))
        assertEquals(0, SmartDownloads.slots(options, 5 * gb, gb, 10 * gb))
    }

    @Test fun budgetKeepsFreeSpaceHeadroom() {
        assertEquals(0, SmartDownloads.slots(options, 0, gb, DownloadStorage.HEADROOM_BYTES))
        assertEquals(1, SmartDownloads.slots(options, 0, gb, DownloadStorage.HEADROOM_BYTES + gb))
    }

    @Test fun countCapsEvenLargeDisks() {
        assertEquals(3, SmartDownloads.slots(options, 0, gb, 20 * gb))
        assertEquals(1, SmartDownloads.slots(options.copy(count = 1), 0, gb, 20 * gb))
    }
}
