package com.anilili.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.anilili.data.profiles.Profiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.util.Locale

internal fun normalizedMangaName(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKC)
    .lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

internal fun titleMatches(reference: MangaTitle, candidate: MangaTitle): Boolean {
    val names = (listOf(reference.title) + reference.alternativeTitles).map(::normalizedMangaName).filter { it.isNotBlank() }.toSet()
    if ((listOf(candidate.title) + candidate.alternativeTitles).map(::normalizedMangaName).none { it in names }) return false
    if (reference.year != null && candidate.year != null && reference.year != candidate.year) return false
    if (reference.kind != MangaKind.OTHER && candidate.kind != MangaKind.OTHER && reference.kind != candidate.kind) return false
    if (reference.authors.isNotEmpty() && candidate.authors.isNotEmpty() &&
        reference.authors.map(::normalizedMangaName).intersect(candidate.authors.map(::normalizedMangaName).toSet()).isEmpty()) return false
    return true
}

data class MangaTitleMatch(val title: MangaTitle, val count: Int)

internal suspend fun matchProviderTitle(source: MangaSource, reference: MangaTitle): MangaTitleMatch? {
    val queries = (listOf(reference.title) + if (MangaProviderPolicy.isCurated(source.id)) reference.alternativeTitles else emptyList())
        .filter { it.isNotBlank() }.distinctBy(::normalizedMangaName).take(2)
    var candidate: MangaTitle? = null
    for (query in queries) {
        val candidates = source.search(query, 20).filter { titleMatches(reference, it) }.distinctBy { it.id }
        if (candidates.size > 1) return null
        if (candidates.size == 1) { candidate = candidates.single(); break }
    }
    val selected = candidate ?: return null
    val prepared = source.prepareTitle(selected)
    if (!titleMatches(reference, prepared)) return null
    val chapters = source.chapters(prepared.id, "und")
    return if (chapters.isEmpty()) null else MangaTitleMatch(prepared, chapters.distinctBy { it.chapterNumber ?: it.id }.size)
}

private data class TitleProviderMatch(val source: MangaSource, val title: MangaTitle, val count: Int, val cached: Boolean = false)

internal const val TITLE_PROVIDER_BATCH = 100
internal const val TITLE_PROVIDER_CONCURRENCY = 4

@Composable
internal fun MangaTitleProviders(title: MangaTitle, onChoose: (MangaTitle) -> Unit) {
    val state = LocalMangaProviderState.current
    val context = LocalContext.current
    val profile by Profiles.activeId.collectAsState()
    val cache = remember(context, profile) { MangaTitleMatchCache(context.getSharedPreferences("manga_title_matches_" + (profile ?: "default"), android.content.Context.MODE_PRIVATE)) }
    var filter by remember(title.id) { mutableStateOf("all") }
    var batch by remember(title.id, filter, state.languages) { mutableIntStateOf(0) }
    var refresh by remember(title.id, filter, state.languages) { mutableIntStateOf(0) }
    var matches by remember(title.id, filter, state.languages) { mutableStateOf<List<TitleProviderMatch>>(emptyList()) }
    var checked by remember(title.id, filter, state.languages) { mutableStateOf<Set<String>>(emptySet()) }
    var busy by remember(title.id, filter, state.languages) { mutableStateOf(false) }
    val all = state.sources.values.toList()
    val locales = all.map { it.languageKey() }.filter { it.isNotBlank() }.distinct().sortedBy(::languageName)
    val eligible = MangaProviderPolicy.order(all.filter { providerLanguageMatches(it.languageKey(), filter, state.languages) },
        state.pinned, state.status.toMap(), cache.last(title))
    // The first batch automatically checks all selected, language-matching providers up to the cap.
    // Requests are staggered and concurrency is bounded; no provider scans from the catalogue.
    LaunchedEffect(title.sourceId, title.id, filter, batch, refresh, state.discovering, all.size, state.languages) {
        if (state.discovering) return@LaunchedEffect
        busy = true
        try {
            if (batch == 0) {
                checked = emptySet()
                matches = emptyList()
                if (refresh == 0) {
                    for (source in eligible) {
                        val revision = state.revisions[source.id] ?: continue
                        val saved = cache.get(title, source, revision) ?: continue
                        checked = checked + source.id
                        matches = matches + TitleProviderMatch(source, saved.title, saved.count, cached = true)
                    }
                }
            }
            val remaining = eligible.filter { it.id !in checked }.take(TITLE_PROVIDER_BATCH)
            for (group in remaining.chunked(TITLE_PROVIDER_CONCURRENCY)) {
                coroutineScope {
                    group.mapIndexed { index, source ->
                        async {
                            delay(index * 350L)
                            val match = try {
                                withTimeoutOrNull(20_000L) { source.findTitleMatch(title) }
                            } catch (e: CancellationException) { throw e }
                            catch (_: Exception) { null }
                            catch (_: LinkageError) { null }
                            checked = checked + source.id
                            if (match != null) {
                                val revision = state.revisions[source.id]
                                if (revision != null) cache.put(title, source, revision, match)
                                matches = matches.filterNot { it.source.id == source.id } + TitleProviderMatch(source, match.title, match.count)
                            } else if (refresh > 0) cache.forget(title, source)
                        }
                    }.awaitAll()
                }
                delay(350L)
            }
        } finally { busy = false }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Available providers", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text("${matches.size} providers", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("all" to "All languages", "multilingual" to "Multilingual") + locales.map { it to languageName(it) }, key = { it.first }) { option ->
                FilterChip(selected = filter == option.first, onClick = { filter = option.first }, label = { Text(option.second) })
            }
        }
        if (busy || state.discovering) LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(if (busy || state.discovering) "Checking availability…" else "Select a provider to open its chapters", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        matches.sortedWith(compareBy<TitleProviderMatch> { it.source.id != cache.last(title) }.thenBy { it.source.id !in state.pinned }.thenBy { !MangaProviderPolicy.isCurated(it.source.id) }.thenBy { it.source.languageLabel() }.thenBy { it.source.displayName }).forEach { match ->
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .40f), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))) {
                Row(Modifier.fillMaxWidth().clickable { cache.choose(title, match.source); onChoose(match.title) }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                            Text(match.source.displayName.take(1).uppercase(Locale.ROOT), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(match.source.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text("${match.count} ${if (match.count == 1) "chapter" else "chapters"}" + (if (match.title.unrated) " · Unrated" else "") + (if (match.cached) " · Previously found" else ""), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .65f)) {
                        Text(match.source.languageKey().ifBlank { "MULTI" }.uppercase(Locale.ROOT), modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelSmall)
                    }
                    Icon(Icons.Default.ChevronRight, "View chapters", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!busy && !state.discovering && matches.isEmpty()) Text(if (eligible.isEmpty()) "No providers for this language." else "No matching chapter lists found in the sources checked.", style = MaterialTheme.typography.bodySmall)
        if (!busy && checked.size < eligible.size) OutlinedButton(onClick = { batch++ }, modifier = Modifier.fillMaxWidth()) { Text("Search next ${minOf(TITLE_PROVIDER_BATCH, eligible.size - checked.size)} providers") }
        if (!busy && !state.discovering && eligible.isNotEmpty()) TextButton(onClick = { batch = 0; refresh++ }) { Text("Refresh availability") }
        TextButton(onClick = { ProviderDiagnosticJournal.copy(context, state) }) { Text("Copy full diagnostics") }
        Text("${checked.size} of ${eligible.size} matching-language providers checked or remembered", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
