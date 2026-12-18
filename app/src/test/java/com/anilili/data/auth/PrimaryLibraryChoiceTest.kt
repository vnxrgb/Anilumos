package com.anilili.data.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrimaryLibraryChoiceTest {
    @Test fun preferredConnectedServiceWinsWithoutChangingConnectedOrder() {
        val linked = listOf(AccountService.ANILIST, AccountService.MAL)
        assertEquals(AccountService.MAL, AccountService.selectLibraryView(linked, "MAL"))
        assertEquals(AccountService.ANILIST, linked.first())
        assertEquals(AccountService.ANILIST, AccountService.selectLibraryView(linked, "ANILIST"))
    }
    @Test fun disconnectedPreferenceFallsBack() {
        assertEquals(AccountService.ANILIST, AccountService.selectLibraryView(listOf(AccountService.ANILIST), "MAL"))
        assertNull(AccountService.selectLibraryView(emptyList(), "MAL"))
    }
}
