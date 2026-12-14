package com.anilili.universal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
import com.anilili.data.AppGraph
import com.anilili.ui.theme.appCanvas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

private val demoTitle = UniversalTitle(10378, UniversalKind.MOVIE, "Big Buck Bunny", 2008)
private val openFilm = OpenFilmTestSource()

/** Debug-only route. No anime IDs, history, settings or provider state are mutated. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun UniversalPreviewScreen(onBack: () -> Unit) {
    val archive = remember { ArchiveMediaSource(AppGraph.metadataCache) }
    var archiveMode by remember { mutableStateOf(true) }
    var archiveResults by remember { mutableStateOf<List<ArchiveEntry>>(emptyList()) }
    var archiveBusy by remember { mutableStateOf(false) }
    var archiveMessage by remember { mutableStateOf<String?>(null) }
    var tokenInput by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(UniversalKind.MOVIE) }
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf("") }
    var searchRun by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var listing by remember { mutableStateOf<CatalogPage?>(null) }
    var selected by remember { mutableStateOf<UniversalTitle?>(null) }
    var details by remember { mutableStateOf<CatalogEntry?>(null) }
    var season by remember { mutableStateOf<Int?>(null) }
    var episodes by remember { mutableStateOf<List<CatalogEpisode>>(emptyList()) }
    var playback by remember { mutableStateOf<UniversalRequest?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val catalog = remember(token) {
        if (token.isBlank()) null else UniversalCatalog(
            OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build(),
            Json { ignoreUnknownKeys = true; coerceInputValues = true },
            AppGraph.metadataCache, token,
        )
    }

    LaunchedEffect(archiveMode, kind, submitted, page, searchRun) {
        if (!archiveMode) return@LaunchedEffect
        archiveBusy = true
        archiveMessage = null
        archiveResults = emptyList()
        try {
            archiveResults = archive.browse(kind, submitted, page)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { archiveMessage = "Could not load Internet Archive. Try again." }
        finally { archiveBusy = false }
    }
    LaunchedEffect(catalog, kind, submitted, page, searchRun) {
        listing = null
        message = null
        val api = catalog ?: return@LaunchedEffect
        loading = true
        try {
            listing = if (submitted.isBlank()) api.popular(kind, page) else api.search(kind, submitted, page)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Could not load the catalog. Check the TMDB token or network." }
        finally { loading = false }
    }
    LaunchedEffect(selected, catalog) {
        details = null
        season = null
        episodes = emptyList()
        val title = selected ?: return@LaunchedEffect
        if (title.archiveIdentifier != null) return@LaunchedEffect
        val api = catalog ?: return@LaunchedEffect
        try {
            details = api.details(title)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Details unavailable." }
    }
    LaunchedEffect(selected, season, catalog) {
        episodes = emptyList()
        val title = selected ?: return@LaunchedEffect
        val number = season ?: return@LaunchedEffect
        val api = catalog ?: return@LaunchedEffect
        try {
            episodes = api.episodes(title, number).episodes
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { message = "Episodes unavailable." }
    }
    val close: () -> Unit = {
        when {
            playback != null -> playback = null
            selected != null -> { selected = null; message = null }
            else -> onBack()
        }
    }
    BackHandler { close() }
    val request = playback
    if (request != null) {
        UniversalPreviewPlayback(request, archive, close)
        return
    }
    Column(
        Modifier.fillMaxSize().appCanvas().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = close) { Text("Back") }
            Text("Movies & TV series", style = MaterialTheme.typography.headlineSmall)
        }
        Text("Internet Archive · Openly licensed films and classic television", color = MaterialTheme.colorScheme.onSurfaceVariant)
        val title = selected
        if (title == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = archiveMode, onClick = { archiveMode = true; page = 1; query = ""; submitted = ""; searchRun++ }, label = { Text("Watchable catalog") })
                FilterChip(selected = !archiveMode, onClick = { archiveMode = false; page = 1; query = ""; submitted = ""; searchRun++ }, label = { Text("TMDB discovery") })
            }
            if (archiveMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == UniversalKind.MOVIE, onClick = { kind = UniversalKind.MOVIE; page = 1 }, label = { Text("Movies") })
                    FilterChip(selected = kind == UniversalKind.SERIES, onClick = { kind = UniversalKind.SERIES; page = 1 }, label = { Text("Classic TV episodes") })
                }
                OutlinedTextField(value = query, onValueChange = { query = it.take(120) },
                    label = { Text("Search archive") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { submitted = query.trim(); page = 1; searchRun++ }) { Text("Search") }
                    TextButton(onClick = { query = ""; submitted = ""; page = 1; searchRun++ }) { Text("Refresh") }
                }
                if (archiveBusy) CircularProgressIndicator()
                archiveMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!archiveBusy && archiveResults.isEmpty() && archiveMessage == null) Text("No matching licensed items found.")
                archiveResults.forEach { entry ->
                    ElevatedCard(onClick = { selected = entry.title; message = null }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.title.title, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(entry.title.year?.toString(), entry.creator.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall)
                            Text("Internet Archive · ${entry.license}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = page > 1 && !archiveBusy, onClick = { page-- }) { Text("Previous") }
                    Text("Page $page")
                    TextButton(enabled = archiveResults.isNotEmpty() && page < 100 && !archiveBusy, onClick = { page++ }) { Text("Next") }
                }
            } else {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Watch an open film", style = MaterialTheme.typography.titleMedium)
                    Text("Big Buck Bunny · Blender Foundation · CC BY 3.0")
                    Text("https://creativecommons.org/licenses/by/3.0/", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { playback = UniversalRequest(demoTitle) }) { Text("Watch now") }
                }
            }
            if (catalog == null) {
                Text("Optional TMDB discovery", style = MaterialTheme.typography.titleMedium)
                Text("Enter your own authorized TMDB read-access token to test the movie and series catalog. It stays in memory for this screen and is not included in the APK.")
                OutlinedTextField(
                    value = tokenInput, onValueChange = { tokenInput = it },
                    label = { Text("TMDB read-access token") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                )
                Button(enabled = tokenInput.isNotBlank(), onClick = { token = tokenInput.trim(); tokenInput = "" }) { Text("Connect") }
            } else {
                Text("Metadata provided by TMDB. AniLumos is not endorsed or certified by TMDB.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { token = ""; listing = null }) { Text("Disconnect TMDB") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == UniversalKind.MOVIE, onClick = { kind = UniversalKind.MOVIE; page = 1 }, label = { Text("Movies") })
                    FilterChip(selected = kind == UniversalKind.SERIES, onClick = { kind = UniversalKind.SERIES; page = 1 }, label = { Text("TV series") })
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(200) }, label = { Text("Search titles") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { submitted = query.trim(); page = 1; searchRun++ }) { Text("Search") }
                    TextButton(onClick = { query = ""; submitted = ""; page = 1; searchRun++ }) { Text("Popular") }
                }
                if (loading) CircularProgressIndicator()
                listing?.let { results ->
                    if (results.results.isEmpty()) Text("No titles found.")
                    results.results.forEach { entry ->
                        entry.identity(kind)?.let { item ->
                            OutlinedButton(onClick = { selected = item; message = null }, modifier = Modifier.fillMaxWidth()) {
                                Text(item.title + (item.year?.let { " ($it)" } ?: ""))
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(enabled = page > 1, onClick = { page-- }) { Text("Previous") }
                        Text("Page $page")
                        TextButton(enabled = page < results.total_pages.coerceAtMost(500), onClick = { page++ }) { Text("Next") }
                    }
                }
            }
            }
        } else {
            Text(title.title, style = MaterialTheme.typography.headlineMedium)
            details?.overview?.let { Text(it) }
            if (title.archiveIdentifier != null) {
                Text("Internet Archive · License and MP4 availability are checked when playback starts.")
                Button(onClick = { playback = UniversalRequest(title) }) { Text("Watch now") }
            } else if (title.kind == UniversalKind.MOVIE) {
                Button(onClick = { playback = UniversalRequest(title) }) { Text("Check playback availability") }
            } else {
                Text("Seasons", style = MaterialTheme.typography.titleMedium)
                details?.seasons.orEmpty().filter { it.season_number >= 0 }.forEach { item ->
                    FilterChip(
                        selected = season == item.season_number,
                        onClick = { season = item.season_number },
                        label = { Text(item.name ?: "Season ${item.season_number}") },
                    )
                }
                if (season != null) {
                    Text("Episodes", style = MaterialTheme.typography.titleMedium)
                    episodes.forEach { episode ->
                        OutlinedButton(
                            onClick = { season?.let { playback = UniversalRequest(title, it, episode.episode_number) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("${episode.episode_number}. ${episode.name ?: "Episode"}") }
                    }
                }
            }
        }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Spacer(Modifier.height(24.dp))
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun UniversalPreviewPlayback(request: UniversalRequest, archive: ArchiveMediaSource, onBack: () -> Unit) {
    var found by remember(request) { mutableStateOf<List<UniversalEvent.Found>>(emptyList()) }
    var done by remember(request) { mutableStateOf(false) }
    var index by remember(request) { mutableIntStateOf(0) }
    var position by remember(request) { mutableLongStateOf(0L) }
    var failure by remember(request) { mutableStateOf(false) }
    var retry by remember(request) { mutableIntStateOf(0) }
    LaunchedEffect(request) {
        UniversalSourceEngine(listOf(openFilm, archive), timeoutMs = 25_000).resolve(request).collect { event ->
            if (event is UniversalEvent.Found) found = found + event
        }
        done = true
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
                UniversalPreviewPlayer(stream, if (found[index].sourceId == archive.id) archive.reviewedHosts else openFilm.reviewedHosts, position, onPosition = { position = it }, onError = {
                    if (index + 1 < found.size) { index++; failure = false }
                    else failure = true
                }, modifier = Modifier.fillMaxWidth().weight(1f))
            }
            if (failure) {
                Text("Playback failed. Try again.", color = MaterialTheme.colorScheme.error)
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
