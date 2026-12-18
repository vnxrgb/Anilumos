package com.anilili.universal

import androidx.activity.compose.BackHandler
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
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
    val configuration = LocalConfiguration.current
    val gridColumns = if (configuration.screenWidthDp >= 700) 5 else 3

    LaunchedEffect(archiveMode, kind, submitted, page, generation) {
        listing = emptyList()
        archiveResults = emptyList()
        error = null
        busy = true
        try {
            if (archiveMode) archiveResults = archive.browse(kind, submitted, page)
            else listing = catalog.browse(kind, submitted, page)
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { error = "Couldn’t load titles. Check your connection and retry." }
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
        val info = detail
        val isSaved = favorites.any { it.libraryKey() == title.libraryKey() }
        LazyColumn(
            Modifier.fillMaxSize().appCanvas(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Box(Modifier.fillMaxWidth().height(if (configuration.screenWidthDp >= 700) 340.dp else 245.dp)) {
                    val backdrop = info?.background ?: info?.poster
                    if (!backdrop.isNullOrBlank()) {
                        CinemaBackdrop(backdrop, Modifier.fillMaxSize())
                    }
                    Box(Modifier.fillMaxSize().background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = .28f), Color.Transparent, Color.Black.copy(alpha = .95f)))
                    ))
                    IconButton(onClick = close, modifier = Modifier.align(Alignment.TopStart).padding(12.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Text(title.title, style = MaterialTheme.typography.headlineLarge,
                        color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 16.dp),
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        title.year?.let { Text(it.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text(if (title.kind == UniversalKind.MOVIE) "Movie" else "TV Series",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        info?.genres?.take(2)?.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (title.kind == UniversalKind.MOVIE || title.archiveIdentifier != null || title == demoTitle) {
                            Button(onClick = { playback = UniversalRequest(title) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Play")
                            }
                        }
                        OutlinedButton(onClick = { favorites = library.toggle(title) }) {
                            Icon(if (isSaved) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (isSaved) "In My List" else "My List")
                        }
                    }
                    info?.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (detailBusy) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            detailError?.let { msg -> item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { selected = null; selected = title }) { Text("Retry details") }
                }
            } }
            if (title.kind == UniversalKind.SERIES && info != null) {
                item {
                    Text("Episodes", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp))
                }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(info.seasons()) { number ->
                            FilterChip(selected = season == number, onClick = { season = number },
                                label = { Text(if (number == 0) "Specials" else "Season $number") })
                        }
                    }
                }
                val episodes = info.episodes(season ?: -1)
                items(episodes, key = { it.episode }) { episode ->
                    ListItem(
                        headlineContent = {
                            Text("${episode.episode}. ${episode.title?.takeIf { it.isNotBlank() } ?: "Episode ${episode.episode}"}",
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        leadingContent = {
                            Surface(shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.width(108.dp).height(64.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    val thumbnail = episode.thumbnail
                                    val valid = remember(thumbnail) {
                                        thumbnail?.let { runCatching { java.net.URI(it) }.getOrNull()?.isReviewedHttps(
                                            setOf("*.strem.io", "*.stremio.com", "images.metahub.space",
                                                "image.tmdb.org", "images.tmdb.org")
                                        ) } == true
                                    }
                                    if (valid) AsyncImage(model = thumbnail, contentDescription = null,
                                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else Icon(Icons.Default.PlayArrow, contentDescription = null)
                                }
                            }
                        },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val duration = episode.runtime?.takeIf { it > 0 }?.let { " · ${it} min" }.orEmpty()
                                Text("S${episode.season} · E${episode.episode}$duration",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                episode.overview?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        modifier = Modifier.clickable {
                            playback = UniversalRequest(title, episode.season, episode.episode)
                        }.padding(horizontal = 8.dp),
                    )
                }
                if (episodes.isEmpty()) item {
                    Text("No episodes available for this season.", modifier = Modifier.padding(horizontal = 20.dp))
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().appCanvas(), state = listState,
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = close) { Text("‹") }
                Text("Movies & TV", style = MaterialTheme.typography.headlineMedium)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = kind == UniversalKind.MOVIE, onClick = {
                    kind = UniversalKind.MOVIE; page = 1; generation++
                }, label = { Text("Movies") })
                FilterChip(selected = kind == UniversalKind.SERIES, onClick = {
                    kind = UniversalKind.SERIES; page = 1; generation++
                }, label = { Text("TV Series") })
                FilterChip(selected = archiveMode, onClick = {
                    archiveMode = !archiveMode; page = 1; generation++
                }, label = { Text("Open Media") })
            }
        }
        item {
            OutlinedTextField(query, { value ->
                query = value.take(120)
                if (value.isBlank() && submitted.isNotBlank()) {
                    submitted = ""; page = 1; generation++
                }
            }, label = { Text("Search movies and shows") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
                trailingIcon = {
                    TextButton(onClick = { submitted = query.trim(); page = 1; generation++ }) { Text("Go") }
                })
        }
        if (submitted.isNotBlank()) item {
            Text("Results for “$submitted”", style = MaterialTheme.typography.titleMedium)
        } else if (!archiveMode && page == 1 && listing.isNotEmpty()) {
            val featured = listing.firstOrNull { !it.background.isNullOrBlank() } ?: listing.first()
            val featuredTitle = featured.identity(kind)
            if (featuredTitle != null) item {
                Box(
                    Modifier.fillMaxWidth().height(if (configuration.screenWidthDp >= 700) 370.dp else 270.dp)
                        .clickable { selected = featuredTitle }
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    val artwork = featured.background ?: featured.poster
                    if (!artwork.isNullOrBlank()) CinemaBackdrop(artwork, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = .12f), Color.Black.copy(alpha = .18f),
                            Color.Black.copy(alpha = .92f)))))
                    Column(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(featured.name, color = Color.White,
                            style = MaterialTheme.typography.headlineMedium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            featured.releaseInfo?.takeIf { it.isNotBlank() }?.let {
                                Text(it, color = Color.White.copy(alpha = .85f),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                            featured.genres.take(2).forEach {
                                Text(it, color = Color.White.copy(alpha = .85f),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Button(onClick = { selected = featuredTitle }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Explore")
                        }
                    }
                }
            }
            item { Text("Discover", style = MaterialTheme.typography.titleLarge) }
        } else item {
            Text(if (archiveMode) "Open Media" else "Discover", style = MaterialTheme.typography.titleLarge)
        }
        if (page == 1 && submitted.isBlank()) {
            val recent = history.filter { it.resumable && it.request.title.kind == kind && sources.any { source -> source.supports(it.request) } }.take(8)
            if (recent.isNotEmpty()) item { Text("Continue watching", style = MaterialTheme.typography.titleMedium) }
            if (recent.isNotEmpty()) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recent, key = { "progress:" + it.request.progressKey() }) { entry ->
                        ElevatedCard(onClick = { playback = entry.request }, modifier = Modifier.width(220.dp)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.fillMaxWidth().height(100.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null,
                                        modifier = Modifier.size(34.dp))
                                }
                                Text(entry.request.title.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(entry.request.season?.let { "S$it · E${entry.request.episode}" } ?: "Movie",
                                    style = MaterialTheme.typography.bodySmall)
                                LinearProgressIndicator(progress = {
                                    if (entry.durationMs > 0) (entry.positionMs.toDouble() / entry.durationMs).toFloat().coerceIn(0f, 1f)
                                    else 0f
                                }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
            val saved = favorites.filter { it.kind == kind }.take(20)
            if (saved.isNotEmpty()) item { Text("My List", style = MaterialTheme.typography.titleMedium) }
            if (saved.isNotEmpty()) item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(saved, key = { "favorite:" + it.libraryKey() }) { entry ->
                        ElevatedCard(onClick = { selected = entry }, modifier = Modifier.width(150.dp)) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center) {
                                    Text(entry.title.take(42), style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.padding(12.dp), maxLines = 4,
                                        overflow = TextOverflow.Ellipsis)
                                }
                                Text(entry.title, style = MaterialTheme.typography.labelMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if (busy) item { CircularProgressIndicator() }
        error?.let { msg -> item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(msg, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { generation++ }) { Text("Retry") }
            }
        } }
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
        } else if (submitted.isBlank() && page == 1) {
            val featuredId = listing.firstOrNull { !it.background.isNullOrBlank() }?.id ?: listing.firstOrNull()?.id
            val rails = listOf(
                "Trending Now" to listing.filter { it.id != featuredId }.take(18),
                "Action & Adventure" to listing.filter { item -> item.genres.any {
                    it.equals("Action", true) || it.equals("Adventure", true)
                } }.take(18),
                "Drama" to listing.filter { item -> item.genres.any { it.equals("Drama", true) } }.take(18),
                "Comedy" to listing.filter { item -> item.genres.any { it.equals("Comedy", true) } }.take(18),
                "Explore More" to listing.drop(18).take(20)
            )
            rails.forEach { (heading, entries) ->
                if (entries.isNotEmpty()) {
                    item(key = "rail-title:$heading") {
                        Text(heading, style = MaterialTheme.typography.titleLarge)
                    }
                    item(key = "rail:$heading") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(entries, key = { "$heading:${it.id}" }) { entry ->
                                val title = entry.identity(kind)
                                if (title != null) {
                                    Column(Modifier.width(if (configuration.screenWidthDp >= 700) 170.dp else 132.dp)
                                        .clickable { selected = title },
                                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CinemaPoster(entry.poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                                        Text(title.title, style = MaterialTheme.typography.labelMedium,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(listing.chunked(gridColumns), key = { row -> row.first().id }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { entry ->
                        val item = entry.identity(kind)
                        if (item != null) {
                            Column(Modifier.weight(1f).clickable { selected = item },
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                CinemaPoster(entry.poster, Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                                Text(item.title, style = MaterialTheme.typography.labelMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(entry.releaseInfo.orEmpty(), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        } else Spacer(Modifier.weight(1f))
                    }
                    repeat(gridColumns - row.size) { Spacer(Modifier.weight(1f)) }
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
private fun CinemaBackdrop(url: String, modifier: Modifier = Modifier) {
    val reviewed = remember(url) { runCatching { java.net.URI(url) }.getOrNull() }
    val safe = reviewed?.isReviewedHttps(setOf("*.strem.io", "*.stremio.com",
        "images.metahub.space", "image.tmdb.org", "www.themoviedb.org", "images.tmdb.org")) == true
    if (safe) AsyncImage(model = url, contentDescription = null,
        modifier = modifier, contentScale = ContentScale.Crop)
    else Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
private fun CinemaPoster(url: String?, modifier: Modifier) {
    val reviewed = url?.let { runCatching { java.net.URI(it) }.getOrNull() }
    val safe = reviewed?.isReviewedHttps(setOf("*.strem.io", "*.stremio.com", "images.metahub.space", "image.tmdb.org", "image.tmdb.org", "www.themoviedb.org", "images.tmdb.org")) == true
    Surface(modifier = modifier, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        if (safe) AsyncImage(model = url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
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
    val context = LocalContext.current
    val activity = remember(context) {
        var current: android.content.Context = context
        while (current is ContextWrapper && current !is Activity) current = current.baseContext
        current as? Activity
    }
    DisposableEffect(activity, fullscreen) {
        val previous = activity?.requestedOrientation
        val window = activity?.window
        val previousFlags = window?.attributes?.flags ?: 0
        if (fullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
        onDispose {
            if (previous != null) activity?.requestedOrientation = previous
            if (window != null && previousFlags and WindowManager.LayoutParams.FLAG_FULLSCREEN == 0)
                window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }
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
            if (!fullscreen && found.size > 1) {
                TextButton(onClick = { index = (index + 1) % found.size; failure = false }) { Text("Change server") }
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
    var settingsOpen by remember(player) { mutableStateOf(false) }
    var trackVersion by remember(player) { mutableIntStateOf(0) }
    var speed by remember(player) { mutableFloatStateOf(1f) }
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
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { trackVersion++ }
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
    val tracks = remember(trackVersion) { player.currentTracks }
    val subtitleGroups = tracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_TEXT }
    val audioGroups = tracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO }
    val qualityGroups = tracks.groups.filter { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO }
    val parameters = player.trackSelectionParameters
    Box(modifier) {
        AndroidView(factory = { PlayerView(it).apply {
            useController = true
            setShowSubtitleButton(false)
            this.player = player
            view = this
        } }, modifier = Modifier.fillMaxSize(), update = { it.player = player })
        FilledTonalButton(
            onClick = { settingsOpen = true },
            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
        ) { Text("Playback settings") }
    }
    if (settingsOpen) {
        AlertDialog(
            onDismissRequest = { settingsOpen = false },
            title = { Text("Playback settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Subtitles", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, true)
                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT).build()
                        trackVersion++
                    }) { Text("Off") }
                    subtitleGroups.forEach { group ->
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val format = group.getTrackFormat(i)
                                TextButton(onClick = {
                                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                                        .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_TEXT)
                                        .addOverride(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                                        .build()
                                    trackVersion++
                                }) { Text(format.label ?: format.language ?: "Subtitle ${i + 1}") }
                            }
                        }
                    }
                    Text("Audio", style = MaterialTheme.typography.titleSmall)
                    audioGroups.forEach { group ->
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val format = group.getTrackFormat(i)
                                TextButton(onClick = {
                                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                        .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                                        .addOverride(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                                        .build()
                                    trackVersion++
                                }) { Text(format.label ?: format.language ?: "Audio ${i + 1}") }
                            }
                        }
                    }
                    Text("Quality", style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = {
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_VIDEO).build()
                        trackVersion++
                    }) { Text("Auto") }
                    qualityGroups.forEach { group ->
                        for (i in 0 until group.length) {
                            if (group.isTrackSupported(i)) {
                                val format = group.getTrackFormat(i)
                                TextButton(onClick = {
                                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                        .clearOverridesOfType(androidx.media3.common.C.TRACK_TYPE_VIDEO)
                                        .addOverride(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, listOf(i)))
                                        .build()
                                    trackVersion++
                                }) { Text(if (format.height > 0) "${format.height}p" else "Video ${i + 1}") }
                            }
                        }
                    }
                    Text("Playback speed", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0.5f, 1f, 1.5f, 2f).forEach { rate ->
                            TextButton(onClick = { speed = rate; player.setPlaybackSpeed(rate) }) {
                                Text("${rate}×")
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { settingsOpen = false }) { Text("Done") } }
        )
    }
}
