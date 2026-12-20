package com.anilili.manga

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anilili.data.AppGraph
import com.anilili.data.auth.AccountService
import com.anilili.data.auth.AuthManager
import com.anilili.data.auth.MalAuthManager
import com.anilili.data.profiles.Profiles
import com.anilili.data.remote.MalClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*

internal data class MangaAccountEntry(val title: MangaTitle, val status: String, val progress: Int, val score: Double)
internal data class MangaAccountIdentity(val name: String, val avatar: String?)
internal data class MangaAccountList(val entries: List<MangaAccountEntry>, val unmatched: Int = 0, val identity: MangaAccountIdentity? = null)
private fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.number(key: String) = (get(key) as? JsonPrimitive)?.intOrNull
private fun JsonObject.decimal(key: String) = (get(key) as? JsonPrimitive)?.doubleOrNull
private fun malToAniStatus(status: String?) = when (status) {
    "reading" -> "CURRENT"; "completed" -> "COMPLETED"; "on_hold" -> "PAUSED"; "dropped" -> "DROPPED"; else -> "PLANNING"
}
private fun aniToMalStatus(status: String) = when (status) {
    "CURRENT" -> "reading"; "COMPLETED" -> "completed"; "PAUSED" -> "on_hold"; "DROPPED" -> "dropped"; else -> "plan_to_read"
}
internal fun completedMangaChapter(number: String?): Int? = number?.trim()?.toDoubleOrNull()
    ?.takeIf { it.isFinite() && it in 1.0..100000.0 && it % 1.0 == 0.0 }?.toInt()

/** Only exact catalogue identities may write to account lists. Provider IDs never reach list APIs. */
internal class MangaAccountTracking(private val service: AccountService, private val profile: String?) {
    private val mal = MalClient(AppGraph.httpClient, Json { ignoreUnknownKeys = true })
    private val aniToken = AuthManager.current()
    private val session = service.syncSession()
    private var accountId: Int? = null
    private var accountIdentity: MangaAccountIdentity? = null
    private val chapterWrites = Mutex()
    private fun checkSession() {
        check(service in AccountService.linked && session != null && session == service.syncSession() && Profiles.activeId.value == profile) { "Account changed" }
        if (service == AccountService.ANILIST) check(aniToken != null && aniToken == AuthManager.current()) { "Account changed" }
    }
    private suspend fun viewerId(): Int {
        checkSession()
        val id = if (service == AccountService.ANILIST) {
            val viewer = AppGraph.aniList.viewer() ?: error("Login required")
            accountIdentity = MangaAccountIdentity(viewer.name, viewer.avatar?.large)
            viewer.id
        } else {
            val viewer = mal.viewer()
            accountIdentity = MangaAccountIdentity(viewer.name, viewer.picture)
            viewer.id
        }
        checkSession()
        check(accountId == null || accountId == id) { "Account changed" }
        accountId = id
        return id
    }
    private fun decode(media: JsonObject): MangaTitle? = decodeDiscoveryPage(buildJsonObject { put("media", JsonArray(listOf(media))) }, 0, 30).items.firstOrNull()
    suspend fun load(): MangaAccountList {
        val viewer = viewerId()
        if (service == AccountService.ANILIST) {
            val rows = AppGraph.aniList.mangaAccountList(viewer)
            checkSession()
            val entries = rows.mapNotNull { item ->
                val row = item as? JsonObject ?: return@mapNotNull null
                val title = (row["media"] as? JsonObject)?.let(::decode) ?: return@mapNotNull null
                MangaAccountEntry(title, row.string("status") ?: "PLANNING", row.number("progress")?.coerceAtLeast(0) ?: 0, row.decimal("score") ?: 0.0)
            }.distinctBy { it.title.id }
            return MangaAccountList(entries, identity = accountIdentity)
        }
        val rows = mal.mangaList()
        checkSession()
        val byId = rows.mapNotNull { row -> (row["node"] as? JsonObject)?.number("id")?.let { it to row } }.toMap()
        val mapped = mutableListOf<MangaAccountEntry>()
        for (batch in byId.keys.filter { it > 0 }.chunked(30)) {
            checkSession()
            val titles = decodeDiscoveryPage(AppGraph.aniList.mangaByMalIds(batch), 0, 30).items
            for (title in titles) {
                val status = (byId[title.malId]?.get("list_status") as? JsonObject) ?: continue
                mapped += MangaAccountEntry(title, malToAniStatus(status.string("status")), status.number("num_chapters_read")?.coerceAtLeast(0) ?: 0, status.decimal("score") ?: 0.0)
            }
        }
        checkSession()
        return MangaAccountList(mapped.distinctBy { it.title.id }, (byId.size - mapped.mapNotNull { it.title.malId }.distinct().size).coerceAtLeast(0), accountIdentity)
    }
    suspend fun entry(title: MangaTitle): MangaAccountEntry? {
        if (title.sourceId != MangaDiscoverySource.ID) return null
        viewerId()
        val row = if (service == AccountService.ANILIST) AppGraph.aniList.mangaAccountEntry(title.id.toIntOrNull() ?: return null)
            else mal.mangaStatus(title.malId ?: return null)
        checkSession()
        row ?: return null
        val status = row.string("status") ?: return null
        return MangaAccountEntry(title, if (service == AccountService.MAL) malToAniStatus(status) else status,
            row.number(if (service == AccountService.MAL) "num_chapters_read" else "progress")?.coerceAtLeast(0) ?: 0,
            row.decimal("score") ?: 0.0)
    }

    suspend fun save(title: MangaTitle, status: String, progress: Int, score: Int?) {
        require(title.sourceId == MangaDiscoverySource.ID)
        val id = title.id.toIntOrNull()?.takeIf { it > 0 } ?: error("No exact catalogue identity")
        viewerId()
        checkSession()
        if (service == AccountService.ANILIST) AppGraph.aniList.saveMangaAccountEntry(id, status, progress, score)
        else {
            val malId = title.malId ?: error("No exact MAL manga mapping")
            mal.saveMangaStatus(malId, aniToMalStatus(status), progress, score)
        }
    }
    /** Explicit list edits mirror to both accounts; status-only edits preserve each count. */
    suspend fun saveLinked(title: MangaTitle, status: String, progress: Int?, score: Int?) {
        checkSession()
        val trackers = AccountService.linked.map { target ->
            target to if (target == service) this else MangaAccountTracking(target, profile)
        }
        val failures = mutableListOf<String>()
        for ((target, tracker) in trackers) {
            try {
                require(target != AccountService.MAL || status != "REPEATING") { "Rereading is not supported by this MAL editor" }
                val count = progress ?: tracker.entry(title)?.progress ?: 0
                tracker.save(title, status, count, score)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (trackers.size == 1) throw e
                failures += target.label
            }
        }
        check(failures.isEmpty()) { "List update incomplete: ${failures.joinToString(", ")}" }
    }

    /** A completed whole chapter may create/advance a reading entry. Never overwrite
     * ratings, paused/dropped/completed statuses, or already-higher progress. */
    suspend fun finishChapter(title: MangaTitle, number: String?) {
        val completed = completedMangaChapter(number) ?: return
        if (title.sourceId != MangaDiscoverySource.ID) return
        val id = title.id.toIntOrNull()?.takeIf { it > 0 } ?: return
        val malId = title.malId?.takeIf { it > 0 }
        if (service == AccountService.MAL && malId == null) return
        // Serialise chapter reads/writes so rapid chapter turns cannot
        // apply an earlier count after a later one completes.
        chapterWrites.withLock {
            viewerId()
            val row = if (service == AccountService.MAL) mal.mangaStatus(requireNotNull(malId))
                else AppGraph.aniList.mangaAccountEntry(id)
            checkSession()
            val status = row?.let {
                val raw = it.string("status") ?: error("Missing manga status")
                if (service == AccountService.MAL) {
                    check(raw in setOf("reading", "completed", "on_hold", "dropped", "plan_to_read"))
                    malToAniStatus(raw)
                } else raw
            }
            val progress = row?.let {
                it.number(if (service == AccountService.MAL) "num_chapters_read" else "progress")
                    ?.takeIf { value -> value >= 0 } ?: error("Missing manga progress")
            } ?: 0
            val next = mangaChapterUpdate(status, progress, completed, title.knownChapterCount, title.status == "FINISHED")
                ?: return@withLock
            save(title, next.status, next.progress, null)
        }
    }
}

@Composable
internal fun MangaAccountDialog(service: AccountService, tracking: MangaAccountTracking, selected: MangaTitle?, onDismiss: () -> Unit, onOpen: (MangaTitle) -> Unit, onImport: (List<MangaTitle>) -> Unit, onSaved: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<MangaAccountList?>(null) }
    var editing by remember { mutableStateOf<MangaTitle?>(selected) }
    var busy by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(tracking, reload) {
        busy = true; failed = false
        try { entries = if (selected != null) MangaAccountList(listOfNotNull(tracking.entry(selected))) else tracking.load() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
        busy = false
    }
    val title = editing
    val row = entries?.entries?.firstOrNull { it.title.id == title?.id }
    var status by remember(title, row) { mutableStateOf(row?.status ?: "PLANNING") }
    var progress by remember(title, row) { mutableStateOf((row?.progress ?: 0).toString()) }
    var rating by remember(title, row) { mutableStateOf("") }
    val statuses = listOf("CURRENT" to "Reading", "COMPLETED" to "Completed", "PLANNING" to "Plan to read", "PAUSED" to "On hold", "DROPPED" to "Dropped") + if (service == AccountService.ANILIST) listOf("REPEATING" to "Rereading") else emptyList()
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text(service.label + " manga list") }, text = {
        Column(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) TextButton(onClick = { reload++ }) { Text("Sync failed · Retry") }
            if (title != null) Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title.title, style = MaterialTheme.typography.titleMedium)
                if (service == AccountService.MAL && title.malId == null) Text("This title has no exact MyAnimeList ID.")
                statuses.forEach { (key, label) -> Row {
                    RadioButton(selected = status == key, onClick = { status = key })
                    TextButton(onClick = { status = key }) { Text(label) }
                } }
                OutlinedTextField(progress, { progress = it.filter(Char::isDigit).take(6) }, label = { Text("Chapters read") }, singleLine = true)
                OutlinedTextField(rating, { rating = it.filter(Char::isDigit).take(2) }, label = { Text("Rating 0–10 (blank keeps existing)") }, singleLine = true, supportingText = { Text("Current: " + (row?.score ?: 0.0)) })
            } else {
                val data = entries
                if (data != null) {
                    Text("${data.entries.size} matched titles · ${data.unmatched} unmatched")
                    TextButton(onClick = { onImport(data.entries.map { it.title }) }) { Text("Import to local My List") }
                }
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    items(data?.entries.orEmpty()) { entry ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { onOpen(entry.title) }, modifier = Modifier.weight(1f)) { Text(entry.title.title + " · " + entry.progress + " ch") }
                            TextButton(onClick = { editing = entry.title }) { Text("Edit") }
                        }
                    }
                }
            }
        }
    }, confirmButton = {
        if (title == null) TextButton(onClick = onDismiss) { Text("Close") }
        else Button(enabled = !busy && !failed && progress.toIntOrNull() != null && (rating.isBlank() || rating.toIntOrNull()?.let { it in 0..10 } == true) && (service != AccountService.MAL || title.malId != null) && status in statuses.map { it.first }, onClick = {
            scope.launch {
                busy = true; failed = false
                try { tracking.saveLinked(title, status, progress.toInt(), rating.toIntOrNull()); onSaved(); onDismiss() }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { failed = true }
                finally { busy = false }
            }
        }) { Text("Save") }
    }, dismissButton = { if (title != null) TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") } })
}
