package com.anilili.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anilili.data.journal.JournalEntry
import com.anilili.data.journal.JournalStore
import com.anilili.data.journal.journalTitle
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import com.anilili.ui.adaptive.TvNativeTextField
import com.anilili.ui.adaptive.focusHighlight

/** Remote-first local notes; no floating overlay, file picker or share intent. */
@Composable
internal fun TvJournalScreen(animeId: Int? = null, animeTitle: String = "", artwork: String? = null, onBack: () -> Unit) {
    val device = LocalAppDeviceProfile.current
    val entries by JournalStore.entries.collectAsState()
    val name by JournalStore.journalName.collectAsState()
    var draft by remember { mutableStateOf<JournalEntry?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    BackHandler { if (draft != null) { draft = null; confirmDelete = false; failed = false } else onBack() }
    val editing = draft
    Column(Modifier.fillMaxSize().padding(horizontal = device.pagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = { if (editing != null) { draft = null; failed = false } else onBack() }) { Text("Back") }
            Text(journalTitle(name), style = MaterialTheme.typography.headlineMedium)
            if (editing == null) Button(onClick = { draft = JournalEntry(animeId = animeId, animeTitle = animeTitle, artwork = artwork); failed = false }) { Text("New note") }
        }
        Text("Private, on this device", style = MaterialTheme.typography.bodyMedium)
        if (editing == null) {
            val animeEntries = entries.filter { !it.isManga && (animeId == null || it.animeId == animeId) }
            if (animeEntries.isEmpty()) Text("No notes yet. Add a note or save an episode note while watching.")
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(8.dp)) {
                items(animeEntries, key = { it.id }) { entry ->
                    Surface(modifier = Modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f)
                        .clickable { draft = entry; failed = false }, shape = shape,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(entry.animeTitle.ifBlank { "Personal note" }, style = MaterialTheme.typography.titleLarge)
                            if (entry.episode.isNotBlank()) Text("Episode " + entry.episode)
                            Text(entry.notes.ifBlank { entry.review.ifBlank { entry.favoriteMoment } }.ifBlank { "Rating: ${entry.rating}/10" },
                                maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text("Anime title")
                    TvNativeTextField(editing.animeTitle, { draft = editing.copy(animeTitle = it.take(200)) }, "Anime title")
                }
                item {
                    Text("Notes")
                    TvNativeTextField(editing.notes, { draft = editing.copy(notes = it.take(2000)) }, "My notes")
                }
                item {
                    Text("Rating: ${editing.rating}/10")
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { draft = editing.copy(rating = (editing.rating - 1).coerceAtLeast(0)) }) { Text("−") }
                        Button(onClick = { draft = editing.copy(rating = (editing.rating + 1).coerceAtMost(10)) }) { Text("+") }
                    }
                }
                item {
                    if (failed) Text("Could not save the note.", color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(enabled = editing.hasContent(), onClick = {
                            if (JournalStore.save(editing.copy(updatedAt = System.currentTimeMillis()))) {
                                draft = null; failed = false
                            } else failed = true
                        }) { Text("Save") }
                        if (entries.any { it.id == editing.id }) OutlinedButton(onClick = { confirmDelete = true }) { Text("Delete") }
                    }
                }
            }
        }
    }
    if (confirmDelete && editing != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete note?") },
        confirmButton = { TextButton(onClick = {
            confirmDelete = false
            if (JournalStore.delete(setOf(editing.id)) != null) draft = null else failed = true
        }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}
