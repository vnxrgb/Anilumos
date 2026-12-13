package com.anilili.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartNextDownloadsTest {
    @Test fun `only the immediately following whole episode can be scheduled`() {
        assertEquals(2.0, SmartNextDownloads.nextNumber("1") ?: -1.0, 0.0)
        assertEquals(14.0, SmartNextDownloads.nextNumber("13.0") ?: -1.0, 0.0)
    }

    @Test fun `specials and malformed episode numbers never create a replacement`() {
        listOf("0", "-1", "1.5", "NaN", "Infinity", "special", "", "2147483647").forEach {
            assertNull(SmartNextDownloads.nextNumber(it))
        }
    }
}
