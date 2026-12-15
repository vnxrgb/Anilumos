package com.anilili.ui.detail
import com.anilili.data.model.*
import org.junit.Assert.*
import org.junit.Test

class DownloadCatalogueCoverageTest {
    @Test fun requestedAudioAndEpisodeMustBePresent() {
        val ep = EpisodeItem("fixture", 1.0, null, null, false)
        val catalog = EpisodesResult(listOf(ProviderData("fixture", listOf(ep), emptyList())))
        assertTrue(catalog.coversDownloadEpisodes(Category.SUB, listOf(1.0)))
        assertFalse(catalog.coversDownloadEpisodes(Category.DUB, listOf(1.0)))
        assertFalse(catalog.coversDownloadEpisodes(Category.SUB, listOf(2.0)))
    }
}
