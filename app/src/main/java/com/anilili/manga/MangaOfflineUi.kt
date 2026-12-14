package com.anilili.manga

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.BackHandler
import com.anilili.ui.components.PageSearch
import com.anilili.ui.components.PageFilterPill
import com.anilili.ui.components.PageFilterOption
import com.anilili.ui.components.PageFilterRow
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
    OfflineState.QUEUED -> error.ifBlank { "Queued" }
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
    val groups = entries.groupBy { it.manga.sourceId to it.manga.id }
    var selected by remember { mutableStateOf<Pair<String, String>?>(null) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All downloads") }
    var language by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf("Title") }
    var settings by remember { mutableStateOf(false) }
    var wifi by remember(store) { mutableStateOf(store.wifiOnly()) }
    val smart by remember(store) { store.observeSmartOptions() }.collectAsState(initial = store.smartOptions())
    var delete by remember { mutableStateOf<List<OfflineChapter>?>(null) }
    val running = entries.filter { it.state == OfflineState.QUEUED || it.state == OfflineState.DOWNLOADING }
    val paused = entries.filter { it.state == OfflineState.PAUSED }
    val failed = entries.filter { it.state == OfflineState.FAILED }
    val detail = groups[selected]
    val languages = entries.map { it.chapter().language }.distinct().sorted()
    val visible = groups.values.filter { rows ->
        rows.first().manga.title.contains(query, true) && rows.any { row ->
            (language == null || row.chapter().language == language) && when (filter) {
                "Downloaded" -> row.state == OfflineState.COMPLETE
                "Active" -> row in running
                "Paused" -> row in paused
                "Need attention" -> row in failed
                else -> true
            }
        }
    }.let { rows -> if (sort == "Size") rows.sortedByDescending { it.sumOf { row -> row.bytes } } else rows.sortedBy { it.first().manga.title.lowercase() } }
    fun size(rows: List<OfflineChapter>) = Formatter.formatFileSize(context, rows.sumOf { it.bytes })
    fun count(rows: List<OfflineChapter>) = "${rows.count { it.state == OfflineState.COMPLETE }} chapters"
    BackHandler(selected != null) { selected = null }
    LaunchedEffect(detail, selected) { if (selected != null && detail == null) selected = null }
    delete?.let { rows ->
        MangaGlassDialog(onDismissRequest = { delete = null }, title = { Text(if (rows.size == 1) "Remove chapter download?" else "Remove downloads?") },
            text = { Text("Offline files and queued downloads will be removed. Reading history and notes are kept.") },
            confirmButton = { TextButton(onClick = { rows.forEach { deleteMangaOffline(context, store, it.key) }; delete = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } })
    }
    if (settings) MangaGlassDialog(onDismissRequest = { settings = false }, title = { Text("Download settings") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(size(entries) + " used · " + Formatter.formatFileSize(context, DownloadStorage.freeBytes(context)) + " available")
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Wi-Fi only", Modifier.weight(1f)); Switch(wifi, { wifi = it; store.setWifiOnly(it) }) }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Manga Smart Downloads", Modifier.weight(1f)); Switch(smart.enabled, { store.setSmartOptions(smart.copy(enabled = it)) }) }
            Text("More controls in Settings → Downloads", style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { settings = false; delete = entries }, enabled = entries.isNotEmpty()) { Text("Remove all downloads", color = MaterialTheme.colorScheme.error) }
        } }, confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } })
    Scaffold(modifier = Modifier.fillMaxSize().glassAtmosphere(), containerColor = androidx.compose.ui.graphics.Color.Transparent,
        topBar = {
            if (detail != null) PageTitleBar(detail.first().manga.title, subtitle = count(detail) + " · " + size(detail),
                leading = { IconButton(onClick = { selected = null }) { Icon(Icons.Default.ArrowBack, "Back") } })
            else PageTitleBar("Downloads", subtitle = "${groups.size} manga · " + count(entries) + " · " + size(entries),
                trailing = { IconButton(onClick = { settings = true }) { Icon(Icons.Default.Settings, "Download settings") } })
        }) { padding ->
        val insets = PaddingValues(start = device.pagePadding, end = device.pagePadding, top = 8.dp, bottom = com.anilili.ui.components.LocalAppChromeBottomInset.current + 24.dp)
        if (detail != null) LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = insets, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(detail, key = { it.key }) { row ->
                Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp)).clickable(enabled = row.state == OfflineState.COMPLETE) {
                    if (store.completedFiles(row.key).isNotEmpty()) onRead(row, detail.filter { store.completedFiles(it.key).isNotEmpty() }.map { it.chapter() })
                    else android.widget.Toast.makeText(context, "Files missing. Delete and download again.", android.widget.Toast.LENGTH_SHORT).show()
                }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MangaArtwork(row.manga, Modifier.width(64.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val label = row.chapter().chapterNumber?.let { "Chapter $it" } ?: row.title.ifBlank { "Special chapter" }
                        Text(label, style = MaterialTheme.typography.titleSmall)
                        if (row.title.isNotBlank() && !row.title.equals(label, true) && row.title != row.number) Text(row.title, style = MaterialTheme.typography.labelMedium)
                        Text(listOf(row.chapter().language.uppercase(), row.chapter().scanlationGroups.joinToString(", ")).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelSmall)
                        Text(row.label() + " · " + size(listOf(row)), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (row.state != OfflineState.COMPLETE && row.total > 0) LinearProgressIndicator(progress = { (row.done.toFloat() / row.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        if (row.state == OfflineState.COMPLETE) Text("${row.total} pages", style = MaterialTheme.typography.labelSmall)
                        if (row.automatic) Text("Smart Download", style = MaterialTheme.typography.labelSmall)
                        store.smartStatus(row.key)?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                        if (row.state == OfflineState.COMPLETE) {
                            var kept by remember(row.key) { mutableStateOf(store.protected(row.key)) }
                            TextButton(onClick = { kept = !kept; store.setProtected(row.key, kept) }) {
                                Text(if (kept) "Protected · allow replacement" else "Keep chapter")
                            }
                        }
                    }
                    OfflineChapterAction(row.manga, row.chapter(), store, row, wifi)
                    IconButton(onClick = { delete = listOf(row) }) { Icon(Icons.Default.DeleteOutline, "Remove chapter") }
                }
            }
            item { TextButton(onClick = { delete = detail }) { Icon(Icons.Default.DeleteOutline, null); Spacer(Modifier.width(8.dp)); Text("Remove all chapters") } }
        } else LazyVerticalGrid(columns = GridCells.Adaptive(device.gridMinWidth), modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = insets, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Download queue", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge); Icon(Icons.Default.Download, null) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                        listOf("Active" to running.size, "Paused" to paused.size, "Need attention" to failed.size).forEach { (label, number) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(number.toString(), style = MaterialTheme.typography.headlineMedium); Text(label, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (running.isNotEmpty()) OutlinedButton(onClick = { running.forEach { pauseMangaOffline(context, store, it.key) } }) { Icon(Icons.Default.Pause, null); Text("Pause all") }
                        if (paused.isNotEmpty() || failed.isNotEmpty()) OutlinedButton(onClick = { (paused + failed).forEach { requestOffline(context, store, it.manga, it.chapter(), wifi) } }) { Icon(Icons.Default.PlayArrow, null); Text("Resume / retry") }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PageSearch(value = query, onValueChange = { query = it }, placeholder = "Search downloads", clearLabel = "Clear search", resultSummary = "${visible.size} manga")
                    PageFilterRow {
                        PageFilterPill(filter, listOf("All downloads", "Downloaded", "Active", "Paused", "Need attention").map { PageFilterOption(it, it) }, { filter = it ?: "All downloads" }, Modifier.weight(1f))
                        PageFilterPill(language?.uppercase() ?: "Any language", listOf(PageFilterOption(null, "Any language")) + languages.map { PageFilterOption(it, it.uppercase()) }, { language = it }, Modifier.weight(1f))
                        IconButton(onClick = { sort = if (sort == "Title") "Size" else "Title" }) { Icon(Icons.Default.Sort, "Sort by $sort") }
                    }
                    if (visible.isEmpty()) Text("No matching downloads", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(visible, key = { it.first().manga.sourceId + ":" + it.first().manga.id }) { rows ->
                val manga = rows.first().manga
                Column(Modifier.fillMaxWidth().clickable { selected = manga.sourceId to manga.id }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp))) {
                        MangaArtwork(manga, Modifier.fillMaxSize())
                        Surface(Modifier.align(Alignment.TopStart).padding(6.dp), shape = RoundedCornerShape(12.dp), color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .75f)) {
                            Text("${rows.count { it.state == OfflineState.COMPLETE }} ch", Modifier.padding(6.dp), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                        Surface(Modifier.align(Alignment.BottomStart).padding(6.dp), shape = RoundedCornerShape(12.dp), color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .75f)) {
                            Text(size(rows), Modifier.padding(6.dp), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                        IconButton(onClick = { delete = rows }, modifier = Modifier.align(Alignment.TopEnd)) { Surface(shape = RoundedCornerShape(20.dp), color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .75f)) { Icon(Icons.Default.DeleteOutline, "Remove title downloads", Modifier.padding(8.dp), tint = androidx.compose.ui.graphics.Color.White) } }
                        val pending = rows.count { it.state != OfflineState.COMPLETE }
                        if (pending > 0) Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), shape = RoundedCornerShape(12.dp), color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .75f)) { Text("↓ $pending", Modifier.padding(6.dp), color = androidx.compose.ui.graphics.Color.White) }
                    }
                    Text(manga.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
