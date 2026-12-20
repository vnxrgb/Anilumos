package com.anilili.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaLibraryPreferenceTest {
    @Test fun legacySharedChoiceSeedsMangaOnce() {
        assertEquals("MAL", initialMangaLibraryPreference(null, "MAL"))
        assertEquals("ANILIST", initialMangaLibraryPreference(null, null))
    }
    @Test fun explicitMangaChoiceAlwaysWinsOverAnimeChoice() {
        assertEquals("MAL", initialMangaLibraryPreference("MAL", "ANILIST"))
        assertEquals("ANILIST", initialMangaLibraryPreference("ANILIST", "MAL"))
    }
    @Test fun bothChoicesAreBackedUp() {
        val names = SettingsStore.backupKeys.map { it.name }
        assertTrue("library_view_service" in names)
        assertTrue("manga_library_view_service" in names)
    }
}
