package com.anilili.manga

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.anilili.ui.components.glassCard
import com.anilili.ui.components.cinematicFilterChipColors
import com.anilili.ui.components.glassAtmosphere
import com.anilili.ui.components.PageTitleBar
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import com.anilili.playback.DownloadStorage
import android.text.format.Formatter

internal val LocalMangaOffline = staticCompositionLocalOf<MangaOfflineStore?> { null }

@Composable
internal fun rememberOfflineEntries(store: MangaOfflineStore): State<List<OfflineChapter>> {
    val flow = remember(store) { store.observe() }
    return flow.collectAsState(initial = store.all())
}

private fun OfflineChapter.label(): String = when (state) {
    OfflineState.QUEUED -> "Queued"
    OfflineState.DOWNLOADING -> "Downloading · $done/$total pages"
    OfflineState.PAUSED -> "Paused · $done/$total pages"
    OfflineState.FAILED -> error.ifBlank { "Failed · Retry" }
    OfflineState.COMPLETE -> "Downloaded"
}

internal fun requestOffline(context: Context, store: MangaOfflineStore, manga: MangaTitle, chapter: MangaChapter, wifi: Boolean) {
    runCatching { scheduleMangaOffline(context, store, manga, chapter, wifi) }.onFailure {
        android.widget.Toast.makeText(context, "Could not queue chapter", android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
internal fun OfflineChapterAction(manga: MangaTitle, chapter: MangaChapter, store: MangaOfflineStore, entry: OfflineChapter?, wifi: Boolean) {
    if (!eligibleOfflineChapter(chapter)) return
    val context = LocalContext.current
    when (entry?.state) {
        OfflineState.COMPLETE -> Icon(Icons.Default.CheckCircle, "Downloaded", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
        OfflineState.QUEUED, OfflineState.DOWNLOADING -> IconButton(onClick = { pauseMangaOffline(context, store, entry.key) }) { Icon(Icons.Default.Pause, "Pause download") }
        OfflineState.PAUSED, OfflineState.FAILED -> IconButton(onClick = { requestOffline(context, store, manga, chapter, wifi) }) { Icon(Icons.Default.Refresh, "Resume download") }
        null -> IconButton(onClick = { requestOffline(context, store, manga, chapter, wifi) }) { Icon(Icons.Default.Download, "Download chapter") }
    }
}

@Composable
internal fun MangaOfflineLibrary(store: MangaOfflineStore, onBrowse: () -> Unit, onRead: (OfflineChapter, List<MangaChapter>) -> Unit) {
    val context = LocalContext.current
    val device = LocalAppDeviceProfile.current
    val entries by rememberOfflineEntries(store)
    val complete = entries.filter { it.state == OfflineState.COMPLETE }
    val active = entries.filter { it.state != OfflineState.COMPLETE }
    var wifi by remember(store) { mutableStateOf(store.wifiOnly()) }
    var autoNext by remember(store) { mutableStateOf(store.autoNext()) }
    var delete by remember { mutableStateOf<OfflineChapter?>(null) }
    var deleteAll by remember { mutableStateOf(false) }
    var collapsed by remember { mutableStateOf<Set<Pair<String, String>>>(emptySet()) }
    delete?.let { row ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text(if (row.state == OfflineState.COMPLETE) "Delete chapter?" else "Cancel download?") },
            text = { Text("This removes the saved pages for Chapter ${row.number}. Reading history and journal notes are kept.") },
            confirmButton = { TextButton(onClick = { deleteMangaOffline(context, store, row.key); delete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Keep") } })
    }
    if (deleteAll) AlertDialog(onDismissRequest = { deleteAll = false }, title = { Text("Delete all manga downloads?") },
        text = { Text("Only offline files and the download queue are removed.") }, confirmButton = { TextButton(onClick = { entries.forEach { deleteMangaOffline(context, store, it.key) }; deleteAll = false }) { Text("Delete all") } },
        dismissButton = { TextButton(onClick = { deleteAll = false }) { Text("Cancel") } })
    Scaffold(modifier = Modifier.fillMaxSize().glassAtmosphere(), containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = { PageTitleBar("Downloads", subtitle = "Manga · Offline library", trailing = {
            IconButton(onClick = { deleteAll = true }, enabled = entries.isNotEmpty()) { Icon(Icons.Default.DeleteOutline, "Delete all downloads") }
        }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = device.pagePadding, end = device.pagePadding, top = 8.dp, bottom = com.anilili.ui.components.LocalAppChromeBottomInset.current + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Formatter.formatFileSize(context, entries.sumOf { it.bytes }) + " used", style = MaterialTheme.typography.titleMedium)
                    Text(Formatter.formatFileSize(context, DownloadStorage.freeBytes(context)) + " available", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Wi-Fi only", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = wifi, onCheckedChange = { wifi = it; store.setWifiOnly(it) })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Smart download next chapter", style = MaterialTheme.typography.bodyMedium)
                            Text("Only after finishing an eligible chapter", style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(checked = autoNext, onCheckedChange = { autoNext = it; store.setAutoNext(it) })
                    }
                }
            }
            item {
                OutlinedButton(onClick = onBrowse, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.MenuBook, null); Spacer(Modifier.width(8.dp)); Text("Browse Pepper & Carrot") }
                Text("Openly licensed by David Revoy and contributors · CC BY 4.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (active.isNotEmpty()) item { Text("Download queue", style = MaterialTheme.typography.titleLarge) }
            items(active, key = { "queue-" + it.key }) { row ->
                Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${row.manga.title} · Chapter ${row.number}", style = MaterialTheme.typography.titleSmall)
                            Text(row.label(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OfflineChapterAction(row.manga, row.chapter(), store, row, wifi)
                        IconButton(onClick = { delete = row }) { Icon(Icons.Default.Close, "Cancel download") }
                    }
                    if (row.total > 0) LinearProgressIndicator(progress = { (row.done.toFloat() / row.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                }
            }
            item { Text("Downloaded", style = MaterialTheme.typography.titleLarge) }
            if (complete.isEmpty()) item { Text("No offline chapters yet. Download a chapter from the chapter list.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            complete.groupBy { it.manga.sourceId to it.manga.id }.forEach { (groupKey, rows) ->
                val groupId = rows.first().key
                val expanded = groupKey !in collapsed
                item("group-" + groupId) {
                    Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp)).clickable {
                        collapsed = if (expanded) collapsed + groupKey else collapsed - groupKey
                    }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MenuBook, null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(rows.first().manga.title, style = MaterialTheme.typography.titleMedium)
                            Text(rows.first().manga.sourceId.substringAfter("engine:").replace('_', ' '), style = MaterialTheme.typography.labelSmall)
                            Text("${rows.size} chapters · " + Formatter.formatFileSize(context, rows.sumOf { it.bytes }), style = MaterialTheme.typography.labelMedium)
                        }
                        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "Show downloaded chapters")
                    }
                }
                if (expanded) items(rows, key = { "complete-" + it.key }) { row ->
                    Row(Modifier.fillMaxWidth().clickable {
                        if (store.completedFiles(row.key).isNotEmpty()) onRead(row, rows.filter { store.completedFiles(it.key).isNotEmpty() }.map { it.chapter() })
                        else android.widget.Toast.makeText(context, "Files missing. Delete and download again.", android.widget.Toast.LENGTH_SHORT).show()
                    }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, "Downloaded", tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Chapter ${row.number} · ${row.title}", style = MaterialTheme.typography.titleSmall)
                            Text("${row.total} pages · " + Formatter.formatFileSize(context, row.bytes), style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { delete = row }) { Icon(Icons.Default.DeleteOutline, "Delete downloaded chapter") }
                    }
                }
            }
        }
    }
}
