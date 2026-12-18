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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.anilili.data.settings.SettingsStore
import com.anilili.ui.watch.NativeVideoAmbientSampler
import com.anilili.ui.watch.VideoAmbientPalette
import com.anilili.ui.watch.videoAmbientWash
import com.anilili.ui.watch.EmbedWebView

private val openFilm = OpenFilmTestSource()
private val demoTitle = UniversalTitle(10378, UniversalKind.MOVIE, "Big Buck Bunny", 2008)

/** Shared native handheld/TV preview. Cinemeta metadata is not a playback provider. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun UniversalPreviewScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val library = remember(context) { UniversalLibrary(context) }
    var history by remember(library) { mutableStateOf(library.history()) }
    var favorites by remember(library) { mutableStateOf(library.favorites()) }
    val archive = remember { ArchiveMediaSource(AppGraph.metadataCache) }
    val catalog = remember { CinemetaCatalog(AppGraph.metadataCache) }
    val nativeSources = remember { NativeMediaSources.configured() }
    val hosted = remember { HostedMovieSources(UniversalTmdbMapping.configured(AppGraph.metadataCache)) }
    val sources = remember(archive, nativeSources, hosted) { listOf<UniversalSource>(openFilm, archive) + nativeSources + hosted }
    var manualTmdbId by remember { mutableStateOf("") }
    var manualSeason by remember { mutableStateOf("1") }
    var manualEpisode by remember { mutableStateOf("1") }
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
        val start = remember(request) { history.firstOrNull { it.request.progressKey() == request.progressKey() && it.resumable }?.positionMs ?: 0L }
        UniversalPreviewPlayback(request, sources, start, onProgress = { p, d -> history = library.record(request, p, d) }, onBack = close)
        return
    }
    val title = selected
    if (title != null) {
        LazyColumn(Modifier.fillMaxSize().appCanvas(), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { TextButton(onClick = close) { Text("Back") } }
            item { Text(title.title, style = MaterialTheme.typography.headlineMedium) }
            item { TextButton(onClick = { favorites = library.toggle(title) }) { Text(if (favorites.any { it.libraryKey() == title.libraryKey() }) "Remove from My List" else "Add to My List") } }
            if (title.archiveIdentifier != null || title == demoTitle) {
                item { Button(onClick = { playback = UniversalRequest(title) }) { Text("Watch now") } }
                item { Text("License and stream availability are checked during source resolution.") }
            } else {
                if (title.kind == UniversalKind.MOVIE) {
                    item { Button(onClick = { playback = UniversalRequest(title) }) { Text("Watch now") } }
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
                                supportingContent = { Text("Watch episode") },
                                modifier = Modifier.clickable {
                                    playback = UniversalRequest(title, episode.season, episode.episode)
                                })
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
                else "Cinemeta discovery · Source availability checked when playing",
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!archiveMode && (com.anilili.BuildConfig.DEBUG || com.anilili.BuildConfig.UNIVERSAL_MEDIA_ENABLED)) item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Test a TMDB title", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(manualTmdbId, { manualTmdbId = it.filter(Char::isDigit).take(9) }, label = { Text("TMDB ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (kind == UniversalKind.SERIES) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(manualSeason, { manualSeason = it.filter(Char::isDigit).take(3) }, label = { Text("Season") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(manualEpisode, { manualEpisode = it.filter(Char::isDigit).take(4) }, label = { Text("Episode") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                val id = manualTmdbId.toIntOrNull()
                val s = manualSeason.toIntOrNull()
                val e = manualEpisode.toIntOrNull()
                Button(enabled = id != null && id > 0 && (kind == UniversalKind.MOVIE || (s != null && s >= 0 && e != null && e > 0)), onClick = {
                    val title = UniversalTitle(requireNotNull(id), kind, "TMDB $id")
                    playback = if (kind == UniversalKind.MOVIE) UniversalRequest(title) else UniversalRequest(title, requireNotNull(s), requireNotNull(e))
                }) { Text("Test hosted players") }
            }
        }
        if (page == 1 && submitted.isBlank()) {
            val recent = history.filter { it.resumable && it.request.title.kind == kind && sources.any { source -> source.supports(it.request) } }.take(8)
            if (recent.isNotEmpty()) item { Text("Continue watching", style = MaterialTheme.typography.titleMedium) }
            items(recent, key = { "progress:" + it.request.progressKey() }) { entry ->
                ElevatedCard(onClick = { playback = entry.request }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(entry.request.title.title)
                        Text(entry.request.season?.let { "Season $it · Episode ${entry.request.episode}" } ?: "Movie",
                            style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { (entry.positionMs.toDouble() / entry.durationMs).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            val saved = favorites.filter { it.kind == kind }.take(20)
            if (saved.isNotEmpty()) item { Text("My List", style = MaterialTheme.typography.titleMedium) }
            items(saved, key = { "favorite:" + it.libraryKey() }) { entry ->
                ElevatedCard(onClick = { selected = entry }, modifier = Modifier.fillMaxWidth()) {
                    Text(entry.title, modifier = Modifier.padding(12.dp))
                }
            }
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
private fun UniversalPreviewPlayback(request: UniversalRequest, sources: List<UniversalSource>, startPosition: Long, onProgress: (Long, Long) -> Unit, onBack: () -> Unit) {
    var found by remember(request) { mutableStateOf<List<UniversalEvent.Found>>(emptyList()) }
    var done by remember(request) { mutableStateOf(false) }
    var index by remember(request) { mutableIntStateOf(0) }
    var position by remember(request) { mutableLongStateOf(startPosition) }
    var palette by remember(request) { mutableStateOf(VideoAmbientPalette.Empty) }
    val ambientEnabled by SettingsStore.playerAmbientGlow.collectAsState()
    val intensity by SettingsStore.playerAmbientIntensity.collectAsState()
    var failure by remember(request) { mutableStateOf(false) }
    var retry by remember(request) { mutableIntStateOf(0) }
    var fullscreen by remember(request) { mutableStateOf(false) }
    BackHandler(enabled = fullscreen) { fullscreen = false }
    var resolveRetry by remember(request) { mutableIntStateOf(0) }
    LaunchedEffect(request, sources, resolveRetry) {
        done = false
        // Finish direct source resolution first, then offer hosted players as fallback.
        val direct = sources.filterNot { it is HostedMovieSources }
        val embeds = sources.filterIsInstance<HostedMovieSources>()
        for (group in listOf(direct, embeds)) {
            UniversalSourceEngine(group, timeoutMs = 25_000).resolve(request).collect { event ->
                if (event is UniversalEvent.Found) found = found + event
            }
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
    val glow = if (ambientEnabled) Modifier.videoAmbientWash(palette, intensity) else Modifier
    Column(Modifier.fillMaxSize().appCanvas().then(glow).padding(if (fullscreen) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(if (fullscreen) 0.dp else 8.dp)) {
        if (!fullscreen) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(request.title.title, style = MaterialTheme.typography.titleLarge)
        }
        if (found.isEmpty()) {
            if (!done) {
                CircularProgressIndicator()
                Text("Finding available sources…")
            } else {
                Text("No playable source or exact title mapping was found.")
                Button(onClick = { resolveRetry++ }) { Text("Retry sources") }
            }
        } else {
            val stream = found[index].stream
            if (!fullscreen) Text(stream.attribution, style = MaterialTheme.typography.bodySmall)
            key(index, retry) {
                val fail: () -> Unit = {
                    if (index + 1 < found.size) { index++; failure = false }
                    else failure = true
                }
                if (stream.format == UniversalFormat.EMBED) {
                    LaunchedEffect(stream) { palette = VideoAmbientPalette.Empty }
                    EmbedWebView(
                        url = stream.uri.toASCIIString(),
                        referer = null,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        startPositionMs = position,
                        isFullscreen = fullscreen,
                        onToggleFullscreen = { fullscreen = !fullscreen },
                        seriesTitle = request.title.title,
                        episodeTitle = request.episode?.let { "Season ${request.season} · Episode $it" }.orEmpty(),
                        onProgress = { _, p, d -> if (p >= 0 && d > 0) { position = p; onProgress(p, d) } },
                        onPlaybackError = { _, _, p -> position = p.coerceAtLeast(0L); fail() },
                    )
                } else {
                    UniversalPreviewPlayer(stream, sources.first { it.id == found[index].sourceId }.reviewedHosts,
                        position, onPosition = { p, d -> position = p; onProgress(p, d) },
                        ambientEnabled = ambientEnabled, onPalette = { palette = it }, onError = fail,
                        modifier = Modifier.fillMaxWidth().weight(1f))
                }
            }
            if (failure) {
                Text(if (done) "Playback failed. Try again." else "Trying remaining sources…", color = MaterialTheme.colorScheme.error)
                if (done) Button(onClick = { failure = false; index = 0; retry++ }) { Text("Retry") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fullscreen) {
                    Text("Source ${index + 1}/${found.size}")
                    if (found.size > 1) TextButton(onClick = { index = (index + 1) % found.size; failure = false }) { Text("Switch source") }
                }
                TextButton(onClick = { fullscreen = !fullscreen }) { Text(if (fullscreen) "Exit fullscreen" else "Fullscreen") }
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
    onPosition: (Long, Long) -> Unit,
    ambientEnabled: Boolean,
    onPalette: (VideoAmbientPalette) -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestError by rememberUpdatedState(onError)
    val latestPosition by rememberUpdatedState(onPosition)
    val player = remember(stream) { ExoPlayer.Builder(context.applicationContext).build() }
    var view by remember(player) { mutableStateOf<PlayerView?>(null) }
    var playing by remember(player) { mutableStateOf(false) }
    NativeVideoAmbientSampler(view, active = ambientEnabled && playing, onPalette = onPalette)
    fun checkpoint() {
        val duration = player.duration
        if (duration > 0) latestPosition(player.currentPosition.coerceIn(0L, duration), duration)
    }
    LaunchedEffect(player) {
        while (isActive) {
            delay(5_000)
            if (player.isPlaying) checkpoint()
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; if (!isPlaying) checkpoint() }
            override fun onPlaybackStateChanged(playbackState: Int) { if (playbackState == Player.STATE_ENDED) checkpoint() }
            override fun onPlayerError(error: PlaybackException) {
                checkpoint()
                latestError()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { checkpoint(); player.pause() }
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
            checkpoint()
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    AndroidView(factory = { PlayerView(it).apply { useController = true; this.player = player; view = this } },
        modifier = modifier, update = { it.player = player })
}
