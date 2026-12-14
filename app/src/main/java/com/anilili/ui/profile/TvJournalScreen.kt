package com.anilili.ui.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anilili.data.journal.JournalEntry
import com.anilili.data.journal.JournalStore
import com.anilili.data.journal.journalTitle
import com.anilili.ui.adaptive.TvSimulatorRemote
import com.anilili.ui.adaptive.TvNativeTextField
import com.anilili.ui.adaptive.focusHighlight

/** A modal TV destination isolates the journal from the parent route's floating navigation. */
@Composable
internal fun TvJournalScreen(animeId: Int? = null, animeTitle: String = "", artwork: String? = null, onBack: () -> Unit) {
    val entries by JournalStore.entries.collectAsState()
    val name by JournalStore.journalName.collectAsState()
    var draft by remember { mutableStateOf<JournalEntry?>(null) }
    var failed by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val primaryFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val editing = draft
    val animeEntries = entries.filter { !it.isManga && (animeId == null || it.animeId == animeId) }
    fun closeEditor() {
        if (draft != null) {
            draft = null
            confirmDelete = false
            failed = false
        } else onBack()
    }
    fun newNote() {
        draft = JournalEntry(animeId = animeId, animeTitle = animeTitle, artwork = artwork)
        failed = false
    }

    Dialog(
        onDismissRequest = ::closeEditor,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Box(Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    OutlinedButton(
                        onClick = ::closeEditor,
                        modifier = Modifier.focusRequester(backFocus).heightIn(min = 48.dp)
                            .focusHighlight(shape, focusedScale = 1f),
                        shape = shape,
                    ) { Text("Back") }
                    Column(Modifier.weight(1f)) {
                        Text(journalTitle(name), style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (editing != null) "Edit note" else if (animeId != null) animeTitle else "Private, on this device",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (editing == null && animeEntries.isNotEmpty()) {
                        Button(onClick = ::newNote, modifier = Modifier.focusRequester(primaryFocus)
                            .heightIn(min = 48.dp).focusHighlight(shape, focusedScale = 1f), shape = shape) {
                            Text("New note")
                        }
                    }
                }
                HorizontalDivider()
                if (editing == null) {
                    if (animeEntries.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Surface(
                                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text("No notes yet", style = MaterialTheme.typography.headlineSmall)
                                    Text("Start a journal entry or save an episode note while watching.",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                    Button(onClick = ::newNote, modifier = Modifier.focusRequester(primaryFocus)
                                        .heightIn(min = 48.dp).focusHighlight(shape, focusedScale = 1f), shape = shape) {
                                        Text("New note")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(8.dp)) {
                            items(animeEntries, key = { it.id }) { entry ->
                                Surface(modifier = Modifier.fillMaxWidth().focusHighlight(shape, focusedScale = 1f)
                                    .clickable { draft = entry; failed = false }, shape = shape,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = MaterialTheme.colorScheme.onSurface) {
                                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(entry.animeTitle.ifBlank { "Personal note" }, style = MaterialTheme.typography.titleLarge)
                                        if (entry.episode.isNotBlank()) Text("Episode " + entry.episode)
                                        Text(entry.notes.ifBlank { entry.review.ifBlank { entry.favoriteMoment } }.ifBlank { "Rating: ${entry.rating}/10" },
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp),
                        contentPadding = PaddingValues(8.dp)) {
                        item {
                            Text("Anime title", style = MaterialTheme.typography.titleMedium)
                            TvNativeTextField(editing.animeTitle, { value -> draft = draft?.copy(animeTitle = value.take(200)) }, "Anime title")
                        }
                        item {
                            Text("Notes", style = MaterialTheme.typography.titleMedium)
                            TvNativeTextField(editing.notes, { value -> draft = draft?.copy(notes = value.take(2000)) }, "My notes")
                        }
                        item {
                            Text("Rating: ${editing.rating}/10", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = { draft = draft?.let { it.copy(rating = (it.rating - 1).coerceAtLeast(0)) } },
                                    modifier = Modifier.focusHighlight(shape, focusedScale = 1f)) { Text("−") }
                                Button(onClick = { draft = draft?.let { it.copy(rating = (it.rating + 1).coerceAtMost(10)) } },
                                    modifier = Modifier.focusHighlight(shape, focusedScale = 1f)) { Text("+") }
                            }
                        }
                    }
                    if (failed) Text("Could not save the note.", color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (entries.any { it.id == editing.id }) {
                            OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.focusHighlight(shape, focusedScale = 1f)) { Text("Delete") }
                            Spacer(Modifier.width(16.dp))
                        }
                        Button(enabled = editing.hasContent(), onClick = {
                            if (JournalStore.save(editing.copy(updatedAt = System.currentTimeMillis()))) {
                                draft = null; failed = false
                            } else failed = true
                        }, modifier = Modifier.heightIn(min = 48.dp).focusHighlight(shape, focusedScale = 1f)) { Text("Save") }
                    }
                }
            }
        }
        TvSimulatorRemote()
        }
        LaunchedEffect(editing == null) {
            val target = if (editing == null) primaryFocus else backFocus
            repeat(8) {
                withFrameNanos {}
                if (runCatching { target.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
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
}
