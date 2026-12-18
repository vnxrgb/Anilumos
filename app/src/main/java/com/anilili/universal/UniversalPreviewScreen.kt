package com.anilili.universal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.anilili.data.AppGraph
import com.anilili.ui.theme.appCanvas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

private val openFilm = OpenFilmTestSource()
private val demoTitle = UniversalTitle(10378, UniversalKind.MOVIE, "Big Buck Bunny", 2008)

/** Shared native handheld/TV preview. Cinemeta metadata is not a playback provider. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun UniversalPreviewScreen(onBack: () -> Unit) {
    val archive = remember { ArchiveMediaSource(AppGraph.metadataCache) }
    val catalog = remember { CinemetaCatalog(AppGraph.metadataCache) }
    val nativeSources = remember { NativeMediaSources.configured() }
    val sources = remember(archive, nativeSources) { listOf<UniversalSource>(openFilm, archive) + nativeSources }
    val nativeConfigured = nativeSources.isNotEmpty()
    var archiveMode by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(UniversalKind.MOVIE) }
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var generation by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var listing by remember { mutableStateOf<List<CinemaItem>>(emptyList()) }
    var archiveResults by remember { mutableStateOf<List<ArchiveEntry>>(emptyList()) }
    var selected by remember { mutableStateOf<UniversalTitle?>(null) }
    var detail by remember { mutableStateOf<CinemaItem?>(null) }
    var season by remember { mutableStateOf<Int?>(null) }
    var playback by remember { mutableStateOf<UniversalRequest?>(null) }
    var busy by remember { mutableStateOf(false) }
    var detailBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var detailError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(archiveMode, kind, submitted, page, generation) {
        listing = emptyList()
        archiveResults = emptyList()
        error = null
        busy = true
        try {
            if (archiveMode) archiveResults = archive.browse(kind, submitted, page)
            else listing = catalog.browse(kind, submitted, page)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Catalog unavailable. Try refreshing." }
        finally { busy = false }
    }
    LaunchedEffect(selected) {
        detail = null
        season = null
        detailError = null
        val title = selected ?: return@LaunchedEffect
        if (title.imdbId == null) return@LaunchedEffect
        detailBusy = true
        try {
            detail = catalog.details(title)
            season = detail?.seasons()?.firstOrNull { it > 0 } ?: detail?.seasons()?.firstOrNull()
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { detailError = "Details unavailable." }
        finally { detailBusy = false }
    }
    val close: () -> Unit = {
        when {
            playback != null -> playback = null
            selected != null -> selected = null
            else -> onBack()
        }
    }
    BackHandler { close() }
    val request = playback
    if (request != null) {
        UniversalPreviewPlayback(request, sources, close)
        return
    }
    val title = selected
    if (title != null) {
        LazyColumn(Modifier.fillMaxSize().appCanvas(), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TextButton(onClick = close) { Text("Back") } }
            item { Text(title.title, style = MaterialTheme.typography.headlineMedium) }
            if (title.archiveIdentifier != null || title == demoTitle) {
                item { Button(onClick = { playback = UniversalRequest(title) }) { Text("Watch now") } }
                item { Text("License and stream availability are checked during source resolution.") }
            } else {
                if (nativeConfigured && title.kind == UniversalKind.MOVIE) {
                    item { Button(onClick = { playback = UniversalRequest(title) }) { Text("Watch now") } }
                } else if (!nativeConfigured) {
                    item { Text("Discovery only · No streaming source connected for this title.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                if (detailBusy) item { CircularProgressIndicator() }
                detailError?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error) } }
                detail?.let { info ->
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            CinemaPoster(info.poster, Modifier.width(100.dp).height(148.dp))
                            Text(info.description.orEmpty(), modifier = Modifier.weight(1f))
                        }
                    }
                    if (title.kind == UniversalKind.SERIES) {
                        item { Text("Seasons", style = MaterialTheme.typography.titleMedium) }
                        items(info.seasons()) { number ->
                            FilterChip(selected = season == number, onClick = { season = number },
                                label = { Text(if (number == 0) "Specials" else "Season $number") })
                        }
                        item { Text("Episodes", style = MaterialTheme.typography.titleMedium) }
                        items(info.episodes(season ?: -1), key = { it.episode }) { episode ->
                            ListItem(headlineContent = { Text("${episode.episode}. ${episode.title ?: "Episode"}") },
                                supportingContent = { Text(if (nativeConfigured) "Watch episode" else "Streaming unavailable") },
                                modifier = if (nativeConfigured) Modifier.clickable {
                                    playback = UniversalRequest(title, episode.season, episode.episode)
                                } else Modifier)
                        }
                    }
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().appCanvas(), state = listState,
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text("Back") }
                Text("Movies & TV series", style = MaterialTheme.typography.headlineSmall)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !archiveMode, onClick = {
                    archiveMode = false; page = 1; generation++
                }, label = { Text("Discover") })
                FilterChip(selected = archiveMode, onClick = {
                    archiveMode = true; page = 1; generation++
                }, label = { Text("Open media") })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == UniversalKind.MOVIE, onClick = {
                    kind = UniversalKind.MOVIE; page = 1; generation++
                }, label = { Text("Movies") })
                FilterChip(selected = kind == UniversalKind.SERIES, onClick = {
                    kind = UniversalKind.SERIES; page = 1; generation++
                }, label = { Text("TV series") })
            }
        }
        item {
            OutlinedTextField(query, { query = it.take(120) }, label = { Text("Search titles") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { submitted = query.trim(); page = 1; generation++ }) { Text("Search") }
                TextButton(onClick = { query = ""; submitted = ""; page = 1; generation++ }) { Text("Popular") }
            }
        }
        item {
            Text(if (archiveMode) "Internet Archive · Openly licensed movies and archived TV broadcasts"
                else if (nativeConfigured) "Movies and TV series" else "Cinemeta · Metadata only; commercial playback is not connected.",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (busy) item { CircularProgressIndicator() }
        error?.let { msg -> item { Text(msg, color = MaterialTheme.colorScheme.error) } }
        if (archiveMode) {
            if (kind == UniversalKind.MOVIE && submitted.isBlank() && page == 1) item {
                ElevatedCard(onClick = { selected = demoTitle }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text("Big Buck Bunny", style = MaterialTheme.typography.titleMedium)
                        Text("Blender Foundation · CC BY 3.0")
                    }
                }
            }
            items(archiveResults, key = { it.title.archiveIdentifier.orEmpty() }) { entry ->
                ElevatedCard(onClick = { selected = entry.title }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(entry.title.title, style = MaterialTheme.typography.titleMedium)
                        Text(entry.creator, style = MaterialTheme.typography.bodySmall)
                        Text(entry.license, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            items(listing, key = { it.id }) { entry ->
                val item = entry.identity(kind)
                if (item != null) ElevatedCard(onClick = { selected = item }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CinemaPoster(entry.poster, Modifier.width(72.dp).height(108.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            Text(entry.releaseInfo.orEmpty(), style = MaterialTheme.typography.bodySmall)
                            Text(entry.genres.take(3).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                            if (!nativeConfigured) Text("Discovery only", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (!busy && error == null && (if (archiveMode) archiveResults.isEmpty() else listing.isEmpty())) {
            item { Text("No matching titles.") }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = page > 1 && !busy, onClick = { page-- }) { Text("Previous") }
                Text("Page $page")
                TextButton(enabled = page < 100 && !busy && (if (archiveMode) archiveResults.isNotEmpty() else listing.isNotEmpty()),
                    onClick = { page++ }) { Text("Next") }
            }
        }
    }
}

@Composable
private fun CinemaPoster(url: String?, modifier: Modifier) {
    val reviewed = url?.let { runCatching { java.net.URI(it) }.getOrNull() }
    val safe = reviewed?.isReviewedHttps(setOf("*.strem.io", "*.stremio.com")) == true
    if (safe) AsyncImage(model = url, contentDescription = null, modifier = modifier, contentScale = ContentScale.Crop)
    else Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant) {}
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun UniversalPreviewPlayback(request: UniversalRequest, sources: List<UniversalSource>, onBack: () -> Unit) {
    var found by remember(request) { mutableStateOf<List<UniversalEvent.Found>>(emptyList()) }
    var done by remember(request) { mutableStateOf(false) }
    var index by remember(request) { mutableIntStateOf(0) }
    var position by remember(request) { mutableLongStateOf(0L) }
    var failure by remember(request) { mutableStateOf(false) }
    var retry by remember(request) { mutableIntStateOf(0) }
    LaunchedEffect(request, sources) {
        UniversalSourceEngine(sources, timeoutMs = 25_000).resolve(request).collect { event ->
            if (event is UniversalEvent.Found) found = found + event
        }
        done = true
    }
    // A source may arrive after the current source has already failed.
    LaunchedEffect(failure, found.size, index) {
        if (failure && index + 1 < found.size) {
            failure = false
            index++
        }
    }
    Column(Modifier.fillMaxSize().appCanvas().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(request.title.title, style = MaterialTheme.typography.titleLarge)
        if (found.isEmpty()) {
            if (!done) CircularProgressIndicator()
            else Text("No approved playback source is available for this title. Metadata alone does not include streaming rights.")
        } else {
            val stream = found[index].stream
            Text(stream.attribution, style = MaterialTheme.typography.bodySmall)
            key(index, retry) {
                UniversalPreviewPlayer(stream, sources.first { it.id == found[index].sourceId }.reviewedHosts, position, onPosition = { position = it }, onError = {
                    if (index + 1 < found.size) { index++; failure = false }
                    else failure = true
                }, modifier = Modifier.fillMaxWidth().weight(1f))
            }
            if (failure) {
                Text(if (done) "Playback failed. Try again." else "Trying remaining sources…", color = MaterialTheme.colorScheme.error)
                Button(onClick = { failure = false; index = 0; retry++ }) { Text("Retry") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Source ${index + 1}/${found.size}")
                if (found.size > 1) TextButton(onClick = { index = (index + 1) % found.size; failure = false }) { Text("Switch source") }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun UniversalPreviewPlayer(
    stream: UniversalStream,
    reviewedHosts: Set<String>,
    position: Long,
    onPosition: (Long) -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestError by rememberUpdatedState(onError)
    val latestPosition by rememberUpdatedState(onPosition)
    val player = remember(stream) { ExoPlayer.Builder(context.applicationContext).build() }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                latestPosition(player.currentPosition.coerceAtLeast(0L))
                latestError()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        try {
            player.setMediaSource(UniversalPlayback.mediaSource(stream, reviewedHosts))
            player.seekTo(position.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = true
        } catch (_: Exception) { latestError() }
        onDispose {
            latestPosition(player.currentPosition.coerceAtLeast(0L))
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(factory = { PlayerView(it).apply { useController = true; this.player = player } },
        modifier = modifier, update = { it.player = player })
}
