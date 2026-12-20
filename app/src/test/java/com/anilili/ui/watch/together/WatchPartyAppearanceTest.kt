package com.anilili.ui.watch.together

import androidx.compose.ui.graphics.Color
import com.anilili.data.settings.ThemeBackground
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WatchPartyAppearanceTest {
    @Test fun avatarsOnlyAcceptCanonicalTvCatalogueReferences() {
        val url = "https://s4.anilist.co/file/anilistcdn/character/large/b123-abc.jpg"
        val ref = partyAvatarReference(url)
        assertEquals("large/b123-abc.jpg", ref)
        assertEquals(url, partyAvatarUrl(ref))
        assertEquals("", partyAvatarReference(url.replace("s4.anilist.co", "example.org")))
        assertEquals("", partyAvatarReference("$url?tracking=1"))
        assertNull(partyAvatarUrl("large/../avatar.png"))
        assertNull(partyAvatarUrl("https://example.org/a.png"))
        assertNull(partyAvatarUrl("large/" + "x".repeat(145) + ".png"))
        assertNull(partyAvatarUrl(""))
    }

    @Test fun avatarProtocolFieldsAreOptionalForOlderPreviews() {
        val json = Json { ignoreUnknownKeys = true }
        val legacy = json.decodeFromString(PartyFrame.serializer(), """{"type":"chat","anime":1,"sequence":1,"timestamp":1}""")
        assertNull(legacy.avatar)
        assertTrue(legacy.memberAvatars.isEmpty())
        val updated = legacy.copy(avatar = "large/b123.jpg", memberAvatars = listOf("", "large/b123.jpg"))
        assertEquals(updated, json.decodeFromString(PartyFrame.serializer(), json.encodeToString(PartyFrame.serializer(), updated)))
    }

    @Test fun ambientNeverMakesTextUnreadableAndHonorsAmoled() {
        for (theme in ThemeBackground.entries) {
            val base = if (theme == ThemeBackground.LIGHT) Color.White else Color(0xFF151515)
            for (scene in listOf(Color.Black, Color.White, Color.Red, Color.Green, Color.Blue, Color.Transparent)) {
                val panel = partyPanelBackground(base, scene, 1f, theme)
                assertEquals(1f, panel.alpha, 0f)
                val foreground = partyReadableForeground(Color(0xFF888888), panel)
                assertTrue(partyContrast(foreground, panel) >= 4.5f)
                if (theme == ThemeBackground.AMOLED) assertEquals(Color.Black, panel)
                else assertEquals(base, partyPanelBackground(base, scene, 0f, theme))
            }
        }
    }

    @Test fun groupedActionsRetainEveryEventAndLeaveNoticesStaySeparate() {
        val events = listOf(
            PartyChat("1", "", "Ved paused playback", false, activity = true),
            PartyChat("2", "", "Ved resumed playback", false, activity = true),
            PartyChat("3", "", "Gian paused playback", false, activity = true),
            PartyChat("4", "", "Gian left the room", false, activity = true),
            PartyChat("5", "Ved", "hi", true),
        )
        val groups = groupPartyChat(events)
        assertEquals(listOf(2, 1, 1, 1), groups.map { it.size })
        assertEquals(events, groups.flatten())
    }
}
