package com.anilili.universal

import java.net.URI
import org.junit.Assert.*
import org.junit.Test

class ArchiveMediaSourceTest {
    @Test fun acceptsOnlySelectedLicenseUrls() {
        assertTrue(ArchiveMediaSource.allowedLicense("https://creativecommons.org/publicdomain/mark/1.0/"))
        assertTrue(ArchiveMediaSource.allowedLicense("http://creativecommons.org/licenses/by/4.0"))
        assertFalse(ArchiveMediaSource.allowedLicense("https://creativecommons.org/licenses/by-nc/4.0/"))
        assertFalse(ArchiveMediaSource.allowedLicense("https://example.org/publicdomain/mark/1.0/"))
    }
    @Test fun scopedOriginsAndIdentity() {
        assertTrue(URI("https://ia123456.us.archive.org/1/items/example/movie.mp4").isReviewedHttps(setOf("*.archive.org")))
        assertFalse(URI("https://archive.org.evil.example/movie.mp4").isReviewedHttps(setOf("*.archive.org")))
        assertFalse(URI("https://evilarchive.org/movie.mp4").isReviewedHttps(setOf("*.archive.org")))
        assertFalse(ArchiveMediaSource.validIdentifier("../unsafe"))
        val episode = UniversalTitle(0, UniversalKind.SERIES, "Archived broadcast", archiveIdentifier = "archived-episode")
        assertNull(UniversalRequest(episode).episode)
        assertFalse(OpenFilmTestSource().supports(UniversalRequest(episode)))
    }
}
