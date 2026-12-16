package com.anilili.manga

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anilili.data.model.Media
import com.anilili.data.model.MediaTitle
import com.anilili.data.model.CoverImage
import com.anilili.ui.random.RandomAnimeState
import com.anilili.ui.random.MangaDiscoverCardStack
import com.anilili.ui.random.LandscapeDiscoverInfo
import com.anilili.ui.random.LandscapeDiscoverLayout
import com.anilili.ui.random.DiscoverWideHeader
import com.anilili.ui.random.DiscoverWideActions
import com.anilili.ui.random.SwipeHint
import com.anilili.ui.random.DiceSource
import com.anilili.ui.dialogs.CoverScreenWithDialogWindow
import com.anilili.ui.dialogs.rememberPopupBackdrop
import com.anilili.ui.dialogs.popupGlass
import com.anilili.ui.components.PageTitleBar
import com.anilili.ui.components.glassCard
import com.anilili.ui.components.glassAtmosphere
import com.anilili.ui.components.cinematicFilterChipColors
import com.anilili.ui.adaptive.LocalAppDeviceProfile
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
    if (tool == MangaHomeTool.NOTIFICATIONS) {
        MangaGlassDialog(onDismissRequest = onClose, title = { Text("Notifications") },
            text = { MangaUpdates(saved, inbox, onChoose, onInboxChanged) },
            confirmButton = { TextButton(onClick = onClose) { Text("Close") } })
        return
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        CoverScreenWithDialogWindow()
        if (tool == MangaHomeTool.DISCOVER) MangaMoodDiscovery(kind, onChoose, onClose)
        else MangaPublicationCalendar(onChoose, onClose)
    }
}

/** Presentation-only adapter for the shared swipe stack. No anime list or watch API is involved. */
private fun MangaTitle.discoveryCard(): Media = Media(
    id = id.toInt(), title = MediaTitle(english = title), description = description,
    coverImage = CoverImage(large = catalogueImage(coverUrl), extraLarge = catalogueImage(largeCoverUrl)),
    bannerImage = catalogueImage(bannerUrl), format = kind.label, seasonYear = year,
    averageScore = averageScore, genres = genres,
)

@Composable
private fun MangaMoodDiscovery(initialKind: MangaKind, onChoose: (MangaTitle) -> Unit, onClose: () -> Unit) {
    var kind by remember { mutableStateOf(initialKind) }
    var mood by remember { mutableStateOf(DiceSource.MOODS.first()) }
    var deck by remember { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(kind, mood, refresh) {
        busy = true; failed = false; deck = emptyList(); index = 0
        val genre = mood.moodGenre
        loadTool { MangaDiscoverySource().catalogPage("", kind, MangaOrder.POPULAR, genre, 0, 30).items }
            .onSuccess { titles -> deck = titles.filter { it.id.toIntOrNull() != null &&
                (genre == null || (genre in it.genres && it.genres.none { g -> g in MoodPolicy.excludedGenres(genre) })) &&
                it.status !in setOf("NOT_YET_RELEASED", "CANCELLED") }.shuffled() }
            .onFailure { failed = true }
        busy = false
    }
    val title = deck.getOrNull(index)
    val next = deck.getOrNull(index + 1)
    val skip = { if (!busy) { if (index + 1 < deck.size) index++ else refresh++ } }
    val backdrop = rememberPopupBackdrop()
    val loader = MangaNetwork.catalogueImageLoader(LocalContext.current)
    val device = LocalAppDeviceProfile.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = !device.isTv && configuration.screenWidthDp > configuration.screenHeightDp
    val filters: @Composable (Boolean) -> Unit = { landscape ->
        val colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Black.copy(alpha = .32f), labelColor = Color.White.copy(alpha = .85f),
            selectedContainerColor = if (landscape) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = .20f),
            selectedLabelColor = if (landscape) MaterialTheme.colorScheme.onPrimary else Color.White,
        )
        LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (landscape) 6.dp else 8.dp), contentPadding = PaddingValues(horizontal = if (landscape) 0.dp else 20.dp)) {
            items(listOf(MangaKind.ALL, MangaKind.MANGA, MangaKind.MANHWA, MangaKind.MANHUA)) { value ->
                FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(value.label) }, shape = CircleShape, colors = colors,
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = kind == value, borderColor = Color.White.copy(alpha = if (landscape) .85f else .22f), selectedBorderColor = if (landscape) Color.Transparent else Color.White.copy(alpha = .48f)))
            }
        }
        Text("Discover by mood", modifier = Modifier.fillMaxWidth().padding(horizontal = if (landscape) 0.dp else 24.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .8f))
        LazyRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (landscape) 6.dp else 8.dp), contentPadding = PaddingValues(horizontal = if (landscape) 0.dp else 20.dp)) {
            items(listOf(DiceSource.ANYWHERE) + DiceSource.MOODS) { value ->
                FilterChip(selected = mood == value, onClick = { mood = value }, label = { Text(value.label) }, shape = CircleShape, colors = colors,
                    border = FilterChipDefaults.filterChipBorder(enabled = true, selected = mood == value, borderColor = Color.White.copy(alpha = if (landscape) .85f else .22f), selectedBorderColor = if (landscape) Color.Transparent else Color.White.copy(alpha = .48f)))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (backdrop != null) Modifier.popupGlass(backdrop) else Modifier)
        .background(Color.Black.copy(alpha = if (wide) { if (backdrop != null) .65f else .88f } else { if (backdrop != null) .38f else .35f }))
        .windowInsetsPadding(WindowInsets.safeDrawing)) {
        val landscape = maxWidth > maxHeight
        val card: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier, contentAlignment = Alignment.Center) {
                if (!busy && title == null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (failed) "Could not load recommendations" else "No matching manga", color = Color.White)
                    TextButton(onClick = skip, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) { Text("Try again") }
                } else MangaDiscoverCardStack(
                    RandomAnimeState(pick = title?.discoveryCard(), upNext = next?.discoveryCard(), rolling = busy),
                    loader, skip, { id -> deck.firstOrNull { it.id == id.toString() }?.let(onChoose) },
                    Modifier.fillMaxSize(), posterOnly = landscape
                )
            }
        }
        if (landscape) {
            LandscapeDiscoverLayout(
                header = { DiscoverWideHeader("Discover manga", onClose) },
                poster = card,
                information = { filters(true); title?.let { LandscapeDiscoverInfo(it.discoveryCard()) } },
                actions = {
                    DiscoverWideActions("Read", if (failed || title == null) "Retry" else "Skip", !busy, title != null && !busy,
                        onSkip = skip, onOpen = { title?.let(onChoose) })
                },
            )
        } else {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                com.anilili.ui.random.DiscoverPortraitHeader("Discover manga", onClose)
                filters(false)
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val height = com.anilili.ui.random.discoverPortraitCardHeight(maxWidth, maxHeight, device.isTablet)
                    card(Modifier.size(height / 1.5f, height))
                }
                SwipeHint(isTv = false, readAction = true)
            }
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
private fun MangaPublicationCalendar(onChoose: (MangaTitle) -> Unit, onClose: () -> Unit) {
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
    val device = LocalAppDeviceProfile.current
    val entries = byDay[selected].orEmpty()
    Scaffold(modifier = Modifier.fillMaxSize().glassAtmosphere(), containerColor = MaterialTheme.colorScheme.background,
        topBar = { PageTitleBar("Publication calendar", leading = { IconButton(onClick = onClose) { Icon(Icons.Default.ArrowBack, "Back") } },
            trailing = { IconButton(onClick = { refresh++ }, enabled = !busy) { Icon(Icons.Default.Refresh, "Refresh calendar") } }) }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val split = device.isTablet && maxWidth >= 900.dp && maxWidth > maxHeight
            val calendar: @Composable () -> Unit = {
                Text("First publication dates from AniList · not chapter release dates", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                MonthCalendar(month, monthGridDays(month, firstDay), selected, today,
                    byDay.mapValues { ScheduleDayCount(it.value.size, atLeast = truncated) }, busy, firstDay,
                    onStepMonth = { delta -> month = month.plusMonths(delta); selected = month.atDay(1) },
                    onSelect = { date -> selected = date; if (YearMonth.from(date) != month) month = YearMonth.from(date) })
            }
            val dayEntries: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                if (failed) item { TextButton(onClick = { refresh++ }) { Text("Could not load calendar · Retry") } }
                if (truncated) item { Text("Showing up to 150 listings for this month.", style = MaterialTheme.typography.labelSmall) }
                item { Text(selected.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.getDefault())), style = MaterialTheme.typography.titleMedium) }
                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (!busy && !failed && entries.isEmpty()) item { Text("No dated publications found.") }
                items(entries, key = { it.id }) { title -> MangaToolTitle(title, onChoose) }
            }
            if (split) {
                Row(Modifier.widthIn(max = 1280.dp).fillMaxSize().padding(horizontal = device.pagePadding), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(.46f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { calendar() }
                    LazyColumn(Modifier.weight(.54f).fillMaxHeight(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = dayEntries)
                }
            } else {
                LazyColumn(Modifier.widthIn(max = 820.dp).fillMaxSize(), contentPadding = PaddingValues(start = device.pagePadding, end = device.pagePadding, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { calendar() } }
                    dayEntries()
                }
            }
        }
    }
}

@Composable
private fun MangaToolTitle(title: MangaTitle, onChoose: (MangaTitle) -> Unit) {
    Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp)).clickable { onChoose(title) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val context = androidx.compose.ui.platform.LocalContext.current
        coil.compose.AsyncImage(model = title.catalogueArtworkCandidates(false, true).firstOrNull(),
            imageLoader = MangaNetwork.catalogueImageLoader(context), contentDescription = null,
            modifier = Modifier.width(64.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(title.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(title.kind.label, title.year?.toString(), title.averageScore?.let { "$it%" }).joinToString(" · "), style = MaterialTheme.typography.labelSmall)
        }
        Icon(Icons.Default.ChevronRight, null)
    }
}
