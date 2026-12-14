package com.anilili.ui.profile

import androidx.compose.runtime.Composable
import com.anilili.ui.journal.JournalContext
import com.anilili.ui.journal.JournalOverlay

/** TV uses the same journal library, editor, sharing and persistence as mobile. */
@Composable
internal fun TvJournalScreen(animeId: Int? = null, animeTitle: String = "", artwork: String? = null, onBack: () -> Unit) {
    JournalOverlay(
        visible = true,
        anime = JournalContext(animeId = animeId, title = animeTitle, artwork = artwork),
        openRequest = 1,
        showShortcut = false,
        onClosed = onBack,
    )
}
