package com.anilili.manga

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anilili.data.AppGraph
import com.anilili.data.model.ScheduleDayCount
import com.anilili.ui.random.MoodPolicy
import com.anilili.ui.schedule.MonthCalendar
import com.anilili.ui.schedule.monthGridDays
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.CancellationException

internal enum class MangaHomeTool { DISCOVER, NOTIFICATIONS, CALENDAR }

private suspend fun <T> loadTool(block: suspend () -> T): Result<T> =
    try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

internal data class MangaUpdate(val id: String, val title: String, val message: String, val seenAt: Long)
internal fun mangaUpdateMessage(oldCount: Int?, newCount: Int?, oldStatus: String?, newStatus: String): String? =
    if (oldCount != null && newCount != null && newCount > oldCount) "AniList chapter count increased: $oldCount → $newCount"
    else if (!oldStatus.isNullOrBlank() && newStatus.isNotBlank() && newStatus != oldStatus)
        "Publication status: " + newStatus.lowercase().replace('_', ' ')
    else null

/** Per-profile metadata observations, never a prediction that a provider has a new chapter. */
internal class MangaUpdateInbox(context: Context, profile: String?) {
    private val prefs = context.getSharedPreferences("manga_update_inbox_" + (profile ?: "default"), Context.MODE_PRIVATE)
    fun events(): List<MangaUpdate> = runCatching {
        val a = org.json.JSONArray(prefs.getString("events", "[]"))
        (0 until a.length()).map { i ->
            val j = a.getJSONObject(i)
            MangaUpdate(j.getString("id"), j.getString("title"), j.getString("message"), j.getLong("seenAt"))
        }
    }.getOrDefault(emptyList())
    fun unread(): Int = events().count { it.seenAt > prefs.getLong("readAt", 0L) }
    fun markRead() { prefs.edit().putLong("readAt", System.currentTimeMillis()).apply() }
    suspend fun refresh(saved: List<MangaSaved>, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("lastCheck", 0L) < 15 * 60 * 1000L) return
        val ids = saved.filter { it.bookmarked && it.title.sourceId == MangaDiscoverySource.ID }
            .mapNotNull { it.title.id.toIntOrNull()?.takeIf { n -> n > 0 } }.distinct().take(90)
        if (ids.isEmpty()) return
        val events = events().toMutableList()
        val editor = prefs.edit()
        for (batch in ids.chunked(30)) {
            val titles = decodeDiscoveryPage(AppGraph.aniList.mangaSavedUpdates(batch), 0, 30).items
            for (title in titles) {
                val key = "snapshot:" + title.id
                val previous = prefs.getString(key, null)
                val old = previous?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
                val oldCount = old?.optInt("count")?.takeIf { it > 0 }
                val message = mangaUpdateMessage(oldCount, title.knownChapterCount, old?.optString("status"), title.status)
                if (message != null) events.add(MangaUpdate(title.id, title.title, message, now))
                // Missing counts never overwrite the last known count.
                editor.putString(key, org.json.JSONObject().put("count", title.knownChapterCount ?: oldCount ?: 0)
                    .put("status", title.status.ifBlank { old?.optString("status").orEmpty() }).toString())
            }
        }
        val encoded = org.json.JSONArray()
        events.sortedByDescending { it.seenAt }.take(100).forEach {
            encoded.put(org.json.JSONObject().put("id", it.id).put("title", it.title).put("message", it.message).put("seenAt", it.seenAt))
        }
        editor.putString("events", encoded.toString()).putLong("lastCheck", now).apply()
    }
}

@Composable
internal fun MangaHomeToolSheet(
    tool: MangaHomeTool, kind: MangaKind, saved: List<MangaSaved>, inbox: MangaUpdateInbox,
    onClose: () -> Unit, onChoose: (MangaTitle) -> Unit, onInboxChanged: () -> Unit,
) {
    AlertDialog(onDismissRequest = onClose,
        title = { Text(when (tool) { MangaHomeTool.DISCOVER -> "Discover manga"; MangaHomeTool.NOTIFICATIONS -> "Notifications"; MangaHomeTool.CALENDAR -> "Publication calendar" }) },
        text = {
            when (tool) {
                MangaHomeTool.DISCOVER -> MangaMoodDiscovery(kind, onChoose)
                MangaHomeTool.NOTIFICATIONS -> MangaUpdates(saved, inbox, onChoose, onInboxChanged)
                MangaHomeTool.CALENDAR -> MangaPublicationCalendar(onChoose)
            }
        }, confirmButton = { TextButton(onClick = onClose) { Text("Close") } })
}

@Composable
private fun MangaMoodDiscovery(initialKind: MangaKind, onChoose: (MangaTitle) -> Unit) {
    var kind by remember { mutableStateOf(initialKind) }
    var mood by remember { mutableStateOf("Action") }
    var deck by remember { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(kind, mood, refresh) {
        busy = true; failed = false; deck = emptyList(); index = 0
        loadTool { MangaDiscoverySource().catalogPage("", kind, MangaOrder.POPULAR, mood, 0, 30).items }
            .onSuccess { titles -> deck = titles.filter { mood in it.genres && it.genres.none { g -> g in MoodPolicy.excludedGenres(mood) } && it.status !in setOf("NOT_YET_RELEASED", "CANCELLED") }.shuffled() }
            .onFailure { failed = true }
        busy = false
    }
    Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(MangaKind.ALL, MangaKind.MANGA, MangaKind.MANHWA, MangaKind.MANHUA)) { value ->
                FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(value.label) })
            }
        }
        Text("Discover by mood", style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(MangaDiscoverySource.GENRES) { value -> FilterChip(selected = mood == value, onClick = { mood = value }, label = { Text(value) }) }
        }
        val title = deck.getOrNull(index)
        when {
            busy -> LinearProgressIndicator(Modifier.fillMaxWidth())
            failed -> Text("Could not load recommendations.")
            title == null -> Text("No matching titles found.")
            else -> {
                MangaToolTitle(title, onChoose)
                Text(title.description.take(300), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { if (index + 1 < deck.size) index++ else refresh++ }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(if (failed) "Retry" else "Roll again") }
            Button(onClick = { title?.let(onChoose) }, enabled = title != null, modifier = Modifier.weight(1f)) { Text("Details") }
        }
    }
}

@Composable
private fun MangaUpdates(saved: List<MangaSaved>, inbox: MangaUpdateInbox, onChoose: (MangaTitle) -> Unit, onChanged: () -> Unit) {
    var events by remember(inbox) { mutableStateOf(inbox.events()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(inbox, refresh) {
        busy = true; failed = false
        loadTool { inbox.refresh(saved, force = refresh > 0) }.onFailure { failed = true }
        events = inbox.events()
        inbox.markRead(); onChanged()
        busy = false
    }
    Column(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Updates to bookmarked AniList titles. Chapter counts may be incomplete; provider availability is checked separately.", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { refresh++ }, enabled = !busy) { Text("Check for updates") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) Text("Could not refresh updates.")
        if (events.isEmpty() && !busy) Text("No recorded updates yet. Bookmark titles to follow them.")
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(events) { event ->
                val title = saved.firstOrNull { it.title.sourceId == MangaDiscoverySource.ID && it.title.id == event.id }?.title
                Column(Modifier.fillMaxWidth().then(if (title != null) Modifier.clickable { onChoose(title) } else Modifier).padding(vertical = 10.dp)) {
                    Text(event.title, style = MaterialTheme.typography.titleSmall)
                    Text(event.message, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MangaPublicationCalendar(onChoose: (MangaTitle) -> Unit) {
    val today = remember { LocalDate.now() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var titles by remember { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var truncated by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    LaunchedEffect(month, refresh) {
        busy = true; failed = false; truncated = false; titles = emptyList()
        val target = month
        fun fuzzy(date: LocalDate) = date.year * 10000 + date.monthValue * 100 + date.dayOfMonth
        loadTool {
            val collected = mutableListOf<MangaTitle>()
            for (page in 1..5) {
                val result = decodeDiscoveryPage(AppGraph.aniList.mangaPublicationMonth(
                    fuzzy(target.atDay(1).minusDays(1)), fuzzy(target.plusMonths(1).atDay(1)), page), (page - 1) * 30, 30)
                collected.addAll(result.items.filter { it.publicationDate?.startsWith(target.toString()) == true })
                if (result.nextOffset == null) break
                if (page == 5) truncated = true
            }
            collected.distinctBy { it.id }
        }.onSuccess { titles = it }.onFailure { failed = true }
        busy = false
    }
    val byDay = remember(titles) { titles.groupBy { LocalDate.parse(it.publicationDate!!) } }
    Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("First publication dates from AniList, not a chapter release schedule.", style = MaterialTheme.typography.bodySmall)
        MonthCalendar(month, monthGridDays(month, firstDay), selected, today,
            byDay.mapValues { ScheduleDayCount(it.value.size, atLeast = truncated) }, busy, firstDay,
            onStepMonth = { delta -> month = month.plusMonths(delta); selected = month.atDay(1) },
            onSelect = { date -> selected = date; if (YearMonth.from(date) != month) month = YearMonth.from(date) })
        if (failed) TextButton(onClick = { refresh++ }) { Text("Retry calendar") }
        if (truncated) Text("Showing up to 150 listings for this month.", style = MaterialTheme.typography.labelSmall)
        val entries = byDay[selected].orEmpty()
        Text(selected.toString(), style = MaterialTheme.typography.titleSmall)
        if (!busy && !failed && entries.isEmpty()) Text("No dated publications found.")
        entries.forEach { title -> MangaToolTitle(title, onChoose) }
    }
}

@Composable
private fun MangaToolTitle(title: MangaTitle, onChoose: (MangaTitle) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChoose(title) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val context = androidx.compose.ui.platform.LocalContext.current
        coil.compose.AsyncImage(model = title.catalogueArtworkCandidates(false, true).firstOrNull(),
            imageLoader = MangaNetwork.catalogueImageLoader(context), contentDescription = null,
            modifier = Modifier.width(54.dp).aspectRatio(2f / 3f), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(title.title, style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(title.kind.label, title.year?.toString(), title.averageScore?.let { "$it%" }).joinToString(" · "), style = MaterialTheme.typography.labelSmall)
        }
        Icon(Icons.Default.ChevronRight, null)
    }
}
