package com.anilili.manga

import androidx.compose.foundation.layout.offset
import com.anilili.ui.components.LocalAppChromeStartInset
import androidx.compose.ui.platform.LocalConfiguration
import com.anilili.ui.tour.TourTarget
import com.anilili.ui.tour.tourTarget

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.magnifier
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.geometry.Offset
import android.os.Build
import android.view.WindowManager
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.anilili.ui.watch.findActivity
import com.anilili.ui.watch.PlayerSeekBar
import com.anilili.ui.watch.playerLiquidGlass
import com.anilili.ui.watch.PlayerLiquidGlassTone
import com.anilili.ui.dialogs.MidnightDialogHost
import com.anilili.ui.dialogs.MidnightMediaHeader
import com.anilili.ui.dialogs.MidnightDialogFooter
import com.anilili.ui.dialogs.MidnightSectionLabel
import com.anilili.ui.dialogs.MidnightSettingRow
import com.anilili.ui.dialogs.MidnightInlineNotice
import com.anilili.ui.dialogs.MidnightNoticeTone
import com.anilili.ui.dialogs.MidnightStatusRow
import com.anilili.ui.dialogs.MidnightConfirmDialog
import com.anilili.ui.dialogs.midnightInitialFocus
import com.anilili.ui.dialogs.popupGlass
import com.anilili.ui.dialogs.rememberPopupBackdrop
import com.anilili.ui.home.HomeHeroAction
import com.anilili.ui.home.HomeAmbient
import com.anilili.ui.detail.DetailAmbient
import com.anilili.data.settings.SettingsStore
import com.anilili.ui.home.GenrePill
import com.anilili.ui.home.RailTitle
import com.anilili.ui.home.heroVisibleIndicatorIndices
import com.anilili.ui.detail.GenreRow
import com.anilili.ui.detail.Description
import com.anilili.ui.watch.PlayerModalSheet
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.platform.LocalDensity
import com.anilili.data.settings.PosterElement
import com.anilili.ui.adaptive.CaptionedCardShape
import com.anilili.ui.adaptive.focusHighlight
import com.anilili.ui.adaptive.dpadClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import eu.wewox.pagecurl.ExperimentalPageCurlApi
import eu.wewox.pagecurl.page.PageCurl
import eu.wewox.pagecurl.page.rememberPageCurlState
import eu.wewox.pagecurl.config.rememberPageCurlConfig
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.AsyncImage
import coil.request.ImageRequest
import okhttp3.Headers.Companion.toHeaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import com.anilili.data.profiles.Profiles
import com.anilili.ui.components.*
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import kotlin.math.roundToInt

private val LocalReadingStore = compositionLocalOf<MangaReadingStore?> { null }
private enum class ReaderBackground(val label: String) { THEME("Match app"), LIGHT("Light"), DARK("Dark"), BLACK("AMOLED") }
private enum class MangaDetailTab(val label: String) { OVERVIEW("Details"), CHAPTERS("Chapters"), PROVIDERS("Providers"), RELATED("Related") }
private enum class ReadingMode(val label: String) { WEBTOON("Webtoon"), VERTICAL("Vertical paged"), RTL("Right to left"), LTR("Left to right") }
private enum class LibraryFilter(val label: String) { ALL("All"), READING("Reading"), PLANNING("Plan to read"), COMPLETED("Completed"), PAUSED("On hold"), DROPPED("Dropped"), SAVED("Bookmarked") }
private fun mangaStatusLabel(status: String): String = when (status) { "CURRENT" -> "Reading"; "REPEATING" -> "Rereading"; "PLANNING" -> "Plan to read"; "COMPLETED" -> "Completed"; "PAUSED" -> "On hold"; "DROPPED" -> "Dropped"; else -> "My List" }
private suspend fun <T> resultOf(block: suspend () -> T): Result<T> =
    try { Result.success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

private fun MangaTitle.identity() = "$sourceId:$id"
private fun MangaChapter.label() = chapterNumber?.let { "Chapter $it" } ?: title.takeIf { it.isNotBlank() } ?: "Special chapter"
private fun MangaTitle.metadata() = listOfNotNull(kind.label.takeUnless { kind == MangaKind.OTHER }, year?.toString(), status.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }).joinToString(" · ")
private fun MangaSaved.readLabel() = listOfNotNull(chapterNumber?.let { "Chapter $it" }, if (chapterId != null) "Page ${page + 1}" else "Bookmarked").joinToString(" · ")

@Composable
fun MangaScreen(onBack: () -> Unit, section: MangaSection = MangaSection.HOME, onHeroUnderBarsChanged: (Boolean) -> Unit = {}, initialMangaId: Int? = null) {
    val context = LocalContext.current
    val profile by Profiles.activeId.collectAsState()
    val store = remember(context, profile) { MangaReadingStore(context, profile) }
    val localSource = remember(context) { LocalMangaSource(context) }
    val online = LocalMangaProviderState.current.sources.values.toList()
    val discovery = remember { MangaDiscoverySource() }
    val offline = remember(context, profile) { if (mangaOfflineSupported()) MangaOfflineStore(context, offlineProfileKey(profile)) else null }
    val comicSource = remember(offline) { offline?.let { OfflineComicSource(it) } }
    DisposableEffect(comicSource) { onDispose { comicSource?.close() } }
    val registry = remember(localSource, discovery, online, comicSource) { MangaSources(listOf(localSource, discovery) + listOfNotNull(comicSource) + online) }
    CompositionLocalProvider(LocalMangaRegistry provides registry, LocalReadingStore provides store, LocalMangaOffline provides offline) {
        key(profile, section, initialMangaId) { MangaDestination(store, section, onBack, onHeroUnderBarsChanged, profile, initialMangaId) }
    }
}

@Composable
private fun MangaDestination(store: MangaReadingStore, section: MangaSection, onBack: () -> Unit, onHeroUnderBarsChanged: (Boolean) -> Unit, profile: String?, initialMangaId: Int?) {
    val healthContext = LocalContext.current
    val offline = LocalMangaOffline.current
    val localSource = remember(healthContext) { LocalMangaSource(healthContext) }
    val providerState = LocalMangaProviderState.current
    val registry = LocalMangaRegistry.current
    // Discovery is always AniList. Reading adapters are resolved only after a title is selected.
    val provider = requireNotNull(registry.byId(MangaDiscoverySource.ID))
    var query by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(MangaKind.ALL) }
    var order by rememberSaveable { mutableStateOf(MangaOrder.POPULAR) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var recent by remember { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var moreLoading by remember { mutableStateOf(false) }
    var catalogGeneration by remember { mutableIntStateOf(0) }
    var hasMore by remember { mutableStateOf(false) }
    var offset by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<MangaTitle?>(null) }
    var restoreCatalogueId by rememberSaveable { mutableStateOf(initialMangaId) }
    var openingCatalogue by remember { mutableStateOf(restoreCatalogueId != null) }
    var openingFailed by remember { mutableStateOf(false) }
    var openingRetry by remember { mutableIntStateOf(0) }
    LaunchedEffect(openingRetry) {
        val id = restoreCatalogueId ?: return@LaunchedEffect
        openingCatalogue = true; openingFailed = false
        resultOf { MangaDiscoverySource().titleById(id) ?: error("Title not available") }
            .onSuccess { selected = it }.onFailure { openingFailed = true }
        openingCatalogue = false
    }
    var discoveryParent by remember { mutableStateOf<MangaTitle?>(null) }
    var readImmediately by remember { mutableStateOf(false) }
    var chapter by remember { mutableStateOf<MangaChapter?>(null) }
    var openPreviousAtEnd by remember { mutableStateOf(false) }
    var availableChapters by remember { mutableStateOf<List<MangaChapter>>(emptyList()) }
    var openedFromDownloads by remember { mutableStateOf(false) }
    var saved by remember(store) { mutableStateOf(store.all()) }
    var libraryFilter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var libraryGrid by rememberSaveable { mutableStateOf(true) }
    var librarySort by rememberSaveable { mutableStateOf("Recent") }
    var collection by rememberSaveable { mutableStateOf<String?>(null) }
    var manageEntry by remember { mutableStateOf<MangaSaved?>(null) }
    var continueGeneration by remember { mutableIntStateOf(0) }
    var removeEntry by remember { mutableStateOf<MangaTitle?>(null) }
    var collectionEdit by remember { mutableStateOf<MangaTitle?>(null) }
    var collectionGeneration by remember { mutableIntStateOf(0) }
    val collections = remember(saved, collectionGeneration) { store.categories() }
    var unavailableTitle by remember { mutableStateOf<MangaTitle?>(null) }
    var attribution by remember { mutableStateOf(false) }
    var homeTool by remember { mutableStateOf<MangaHomeTool?>(null) }
    val inbox = remember(healthContext, profile) { MangaUpdateInbox(healthContext, profile) }
    var unread by remember(inbox) { mutableIntStateOf(inbox.unread()) }
    LaunchedEffect(inbox, section, saved.map { it.title.identity() to it.bookmarked }) {
        if (section == MangaSection.HOME) {
            resultOf { inbox.refresh(saved) }
            unread = inbox.unread()
        }
    }
    homeTool?.let { tool ->
        MangaHomeToolSheet(tool, kind, saved, inbox, onClose = { homeTool = null },
            onChoose = { entry -> homeTool = null; readImmediately = tool == MangaHomeTool.DISCOVER; selected = entry },
            onInboxChanged = { unread = inbox.unread() })
    }
    val openSaved: (MangaSaved, Boolean) -> Unit = { entry, resume ->
        val destination = if (resume) entry.title else store.linkedCatalogue(entry.title) ?: entry.title
        if (registry.byId(destination.sourceId) != null) {
            discoveryParent = null
            readImmediately = resume
            selected = destination
        } else unavailableTitle = destination
    }
    collectionEdit?.let { entry ->
        var value by remember(entry.id) { mutableStateOf(store.category(entry).orEmpty()) }
        AlertDialog(onDismissRequest = { collectionEdit = null }, title = { Text("Reading collection") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value, { value = it.take(60) }, label = { Text("Collection name") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(collections) { name -> FilterChip(selected = value == name, onClick = { value = name }, label = { Text(name) }) }
                    }
                }
            }, confirmButton = { TextButton(onClick = { store.setCategory(entry, value); collectionGeneration++; collectionEdit = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { store.setCategory(entry, null); collectionGeneration++; collectionEdit = null }) { Text("Remove") } })
    }
    val scope = rememberCoroutineScope()
    val aniToken by com.anilili.data.auth.AuthManager.token.collectAsState()
    val malLoggedIn by com.anilili.data.auth.MalAuthManager.loggedIn.collectAsState()
    val primaryLibrary by SettingsStore.mangaLibraryViewService.collectAsState()
    val connectedAccounts = remember(aniToken, malLoggedIn) {
        buildList {
            if (aniToken != null) add(com.anilili.data.auth.AccountService.ANILIST)
            if (malLoggedIn) add(com.anilili.data.auth.AccountService.MAL)
        }
    }
    val account = com.anilili.data.auth.AccountService.selectLibraryView(connectedAccounts, primaryLibrary)
    var showAccountProfile by rememberSaveable { mutableStateOf(false) }
    val tracking = remember(account, aniToken, malLoggedIn, profile) { account?.let { MangaAccountTracking(it, profile) } }
    val chapterTrackers = remember(aniToken, malLoggedIn, profile) {
        com.anilili.data.auth.AccountService.linked.map { it to MangaAccountTracking(it, profile) }
    }
    var accountDialog by remember(tracking) { mutableStateOf(false) }
    var accountTitle by remember(tracking) { mutableStateOf<MangaTitle?>(null) }
    var remoteList by remember(tracking) { mutableStateOf<MangaAccountList?>(null) }
    var remoteEntry by remember(tracking, selected?.id) { mutableStateOf<MangaAccountEntry?>(null) }
    var accountRefresh by remember(tracking) { mutableIntStateOf(0) }
    var accountLoading by remember(tracking) { mutableStateOf(false) }
    var accountFailed by remember(tracking) { mutableStateOf(false) }
    LaunchedEffect(tracking, section, accountRefresh) {
        if (tracking != null && section == MangaSection.LIBRARY) {
            accountLoading = true; accountFailed = false
            resultOf { tracking.load() }.onSuccess { remoteList = it }.onFailure { accountFailed = true }
            accountLoading = false
        }
    }
    LaunchedEffect(tracking, selected?.identity(), accountRefresh) {
        val entry = selected
        if (tracking != null && entry?.sourceId == MangaDiscoverySource.ID) {
            resultOf { tracking.entry(entry) }.onSuccess { remoteEntry = it }
        }
    }
    manageEntry?.let { entry ->
        val canonical = store.linkedCatalogue(entry.title)
        val canTrack = canonical != null && tracking != null && account != null &&
            (account != com.anilili.data.auth.AccountService.MAL || canonical.malId != null)
        var current by remember(entry.title.identity(), tracking) { mutableStateOf<MangaAccountEntry?>(null) }
        var checking by remember(entry.title.identity(), tracking) { mutableStateOf(canTrack) }
        var busy by remember(entry.title.identity(), tracking) { mutableStateOf<String?>(null) }
        var failed by remember(entry.title.identity(), tracking) { mutableStateOf(false) }
        LaunchedEffect(entry.title.identity(), tracking, canTrack) {
            if (canTrack && canonical != null && tracking != null) {
                checking = true
                resultOf { tracking.entry(canonical) }.onSuccess { current = it; failed = false }.onFailure { failed = true }
                checking = false
            }
        }
        val enabled = busy == null
        val dismiss = { manageEntry = null }
        MidnightDialogHost(
            onDismiss = dismiss,
            canDismiss = enabled,
            header = { showClose ->
                MidnightMediaHeader(
                    kicker = if (entry.chapterId != null) "Continue reading" else "My list",
                    title = entry.title.title,
                    metadata = entry.readLabel(),
                    artworkUrl = canonical?.coverUrl,
                    onDismiss = dismiss.takeIf { showClose && enabled },
                )
            },
            footer = { MidnightDialogFooter(quietText = "Close", onQuiet = dismiss, enabled = enabled) },
        ) {
            MidnightSectionLabel("This title")
            if (entry.chapterId != null) MidnightSettingRow(title = "Continue reading", description = "Resume from your saved page", enabled = enabled,
                modifier = Modifier.midnightInitialFocus(), onClick = { dismiss(); openSaved(entry, true) })
            MidnightSettingRow(title = "Details", description = "Synopsis, chapters and providers", enabled = enabled,
                modifier = if (entry.chapterId == null) Modifier.midnightInitialFocus() else Modifier,
                onClick = { dismiss(); openSaved(entry, false) })
            if (entry.chapterId != null && !store.hiddenFromContinue(entry.title)) MidnightSettingRow(
                title = "Remove from Continue Reading", description = "Only from this row. Your reading progress and lists stay as they are", danger = true, enabled = enabled,
                onClick = { store.hideFromContinue(entry.title); continueGeneration++; dismiss() })
            if (canTrack && canonical != null && tracking != null && account != null) {
                MidnightSectionLabel("Move on ${account.label}")
                if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (failed) MidnightInlineNotice("Could not read or update your account. Open reading status to retry.", tone = MidnightNoticeTone.ERROR)
                if (!checking && !failed) listDestinations.filter {
                    account != com.anilili.data.auth.AccountService.MAL || it.status != "REPEATING"
                }.forEach { destination ->
                    MidnightStatusRow(
                        label = mangaStatusLabel(destination.status),
                        subtitle = when (destination.status) {
                            "CURRENT" -> "Reading it now"
                            "REPEATING" -> "Read it before; reading again"
                            "COMPLETED" -> "Finished reading"
                            else -> destination.hint
                        },
                        selected = current?.status == destination.status,
                        busy = busy == destination.status,
                        enabled = enabled,
                        destructive = destination.status == "DROPPED",
                        icon = destination.icon,
                        claimInitialFocus = false,
                        onSelect = {
                            if (busy == null && current?.status != destination.status) {
                                busy = destination.status
                                scope.launch {
                                    resultOf {
                                        // Preserve the account's confirmed chapter count and score.
                                        tracking.saveLinked(canonical, destination.status, null, null)
                                    }.onSuccess {
                                        if (destination.status != "CURRENT" && destination.status != "REPEATING") {
                                            store.hideFromContinue(entry.title); continueGeneration++
                                        }
                                        accountRefresh++
                                        dismiss()
                                    }.onFailure { failed = true; busy = null }
                                }
                            }
                        },
                    )
                }
                MidnightSettingRow(title = "Reading status", description = "Edit progress and rating", enabled = enabled,
                    onClick = { dismiss(); accountTitle = canonical; accountDialog = true })
            } else {
                MidnightSectionLabel("Your list")
                MidnightInlineNotice(if (account == null) "Sign in to AniList or MyAnimeList to move this title between lists." else "This title needs an exact catalogue match for account tracking.")
            }
            MidnightSectionLabel("Local library")
            MidnightSettingRow(title = "Reading collection", description = "Organize this title", enabled = enabled,
                onClick = { dismiss(); collectionEdit = entry.title })
            MidnightSettingRow(title = "Remove from My List", description = "Keep history and downloads", danger = true, enabled = enabled,
                onClick = { dismiss(); removeEntry = entry.title })
        }
    }
    removeEntry?.let { entry ->
        MidnightConfirmDialog(kicker = "My list", title = "Remove from My List?",
            body = "Remove ${entry.title} from this device's list? Reading history, downloads and your online account are kept.",
            confirmText = "Remove", onConfirm = {
                store.removeFromList(entry)
                saved.filter { store.linkedCatalogue(it.title)?.id == entry.id && entry.sourceId == MangaDiscoverySource.ID }.forEach { store.removeFromList(it.title) }
                saved = store.all(); removeEntry = null
            }, onDismiss = { removeEntry = null })
    }
    if (showAccountProfile && account != null) MangaLibraryAccountSheet(
        service = account,
        connectedAccounts = connectedAccounts,
        list = remoteList,
        loading = accountLoading,
        failed = accountFailed,
        onPrimary = { SettingsStore.setMangaLibraryViewService(it.name) },
        onRefresh = { accountRefresh++ },
        onDismiss = { showAccountProfile = false },
    )
    if (accountDialog && account != null && tracking != null) MangaAccountDialog(account, tracking, accountTitle,
        onDismiss = { accountDialog = false }, onOpen = { entry -> accountDialog = false; readImmediately = false; selected = entry },
        onImport = { titles -> titles.forEach { store.bookmark(it, true) }; saved = store.all(); accountDialog = false }, onSaved = { accountRefresh++ })
    var importBusy by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }
    val importArchive = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !importBusy) scope.launch {
            importBusy = true
            resultOf { localSource.importArchive(uri) }.onSuccess { title ->
                store.bookmark(title, true); saved = store.all(); readImmediately = true; selected = title; retry++
            }.onFailure { importError = it.message ?: "Could not import archive." }
            importBusy = false
        }
    }
    importError?.let { message -> AlertDialog(onDismissRequest = { importError = null }, title = { Text("Import failed") },
        text = { Text(message) }, confirmButton = { TextButton(onClick = { importError = null }) { Text("Close") } }) }
    val continueEntries = remember(saved, registry, continueGeneration) { saved.filter { it.chapterId != null && registry.byId(it.title.sourceId) != null && !store.hiddenFromContinue(it.title) } }
    val home = section == MangaSection.HOME && initialMangaId == null
    val browse = section == MangaSection.BROWSE && initialMangaId == null
    val library = section == MangaSection.LIBRARY
    val device = LocalAppDeviceProfile.current
    val bottom = LocalAppChromeBottomInset.current
    val revealChrome = LocalAppChromeReveal.current
    val listState = rememberLazyListState()
    val ambientEnabled by SettingsStore.homeAmbientGlow.collectAsState()
    val ambientPerformanceMode by SettingsStore.ambientPerformanceMode.collectAsState()
    var activeHero by remember(results) { mutableStateOf(results.firstOrNull()) }
    val homeArtwork = activeHero?.catalogueArtworkCandidates(hero = true, portrait = !device.isTablet && !device.isExpanded && !device.isTv)?.firstOrNull()
    var browseFilters by rememberSaveable { mutableStateOf(true) }
    val back: () -> Unit = {
        if (chapter != null) { chapter = null; openPreviousAtEnd = false; saved = store.all(); if (openedFromDownloads) { selected = null; openedFromDownloads = false; revealChrome() } }
        else if (selected != null) { val parent = discoveryParent; if (parent == null && initialMangaId != null) onBack() else { selected = parent; restoreCatalogueId = parent?.id?.toIntOrNull(); discoveryParent = null; readImmediately = parent != null; saved = store.all(); if (selected == null) revealChrome() } }
        else onBack()
    }
    BackHandler(selected != null || chapter != null) { back() }
    LaunchedEffect(Unit) { saved = store.all() }
    LaunchedEffect(provider.id, query, kind, genre, order, retry, section) {
        if (!home && !browse) { loading = false; return@LaunchedEffect }
        if (browse && query.isNotBlank()) delay(350)
        listState.scrollToItem(0)
        catalogGeneration++; moreLoading = false
        loading = true; error = null; results = emptyList(); recent = emptyList(); offset = 0; hasMore = false
        resultOf { provider.catalogPage(if (browse) query.trim() else "", kind, order, genre, 0, 24) }
            .onSuccess { results = it.items; offset = it.nextOffset ?: 0; hasMore = it.nextOffset != null }
            .onFailure { error = healthError(it) }
        loading = false
        if (home && error == null && results.isNotEmpty() && !provider.sampleOnly) {
            delay(350)
            resultOf { provider.catalogPage("", kind, MangaOrder.RECENT, genre, 0, 12) }.onSuccess { recent = it.items }
        }
    }
    unavailableTitle?.let { unavailable -> AlertDialog(onDismissRequest = { unavailableTitle = null }, title = { Text("Provider unavailable") }, text = { Text("${unavailable.title} remains in your reading list. Its provider is no longer in the bundled catalogue. Your saved progress is preserved.") }, confirmButton = { TextButton(onClick = { unavailableTitle = null }) { Text("OK") } }) }
    if (attribution) AlertDialog(onDismissRequest = { attribution = false }, title = { Text("Built-in sources") },
        text = { Text("AniList provides discovery metadata and official publisher links. In-app reading uses available built-in provider catalogues and local archives. Eligible bundled sources appear immediately. Reading providers are searched only when you open a manga title. AniList is discovery metadata, not a reading source. Credits: AniLife and Kotatsu-Redo.") },
        dismissButton = { TextButton(onClick = { ProviderDiagnosticJournal.copy(healthContext, providerState) }) { Text("Copy full report") } },
        confirmButton = { TextButton(onClick = { attribution = false }) { Text("Close") } })
    if (openingCatalogue || openingFailed) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (openingCatalogue) LoadingBox() else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MangaError("Could not load manga details") { openingRetry++ }
                TextButton(onClick = onBack) { Text("Back") }
            }
        }
        return
    }
    // All catalogue entry points converge here. A saved provider link can contain only an ID,
    // name and cover; never render it as the final details page. Resume via the original provider
    // remains unchanged, including its exact chapter ID and saved page.
    val catalogueSelection = selected?.takeIf { it.sourceId == MangaDiscoverySource.ID && !it.catalogueDetailsLoaded }
    var catalogueRetry by remember(selected?.identity()) { mutableIntStateOf(0) }
    var catalogueFailed by remember(selected?.identity()) { mutableStateOf(false) }
    LaunchedEffect(catalogueSelection?.identity(), catalogueRetry) {
        val candidate = catalogueSelection ?: return@LaunchedEffect
        catalogueFailed = false
        val catalogue = provider as? MangaDiscoverySource ?: return@LaunchedEffect
        resultOf { catalogue.completeDetails(candidate) }
            .onSuccess { complete ->
                if (selected?.identity() == candidate.identity()) selected = complete
            }
            .onFailure { if (selected?.identity() == candidate.identity()) catalogueFailed = true }
    }
    if (catalogueSelection != null) {
        SideEffect { onHeroUnderBarsChanged(false) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (catalogueFailed) MangaError("Could not load full manga details") { catalogueRetry++ }
                else LoadingBox()
                TextButton(onClick = back) { Text("Back") }
            }
        }
        return
    }
    val title = selected
    val activeChapter = chapter
    SideEffect { if (title?.sourceId == MangaDiscoverySource.ID) restoreCatalogueId = title.id.toIntOrNull() }
    val journalReport = com.anilili.ui.journal.LocalJournalReport.current
    val journalTitle = discoveryParent ?: title?.let { store.linkedCatalogue(it) ?: it }
    var readerBottomSpace by remember(activeChapter != null) { mutableStateOf(128.dp) }
    SideEffect { journalReport(com.anilili.ui.journal.JournalContext(
        title = journalTitle?.title.orEmpty(), episode = activeChapter?.let { it.chapterNumber ?: it.id }.orEmpty(),
        artwork = journalTitle?.takeIf { it.sourceId == MangaDiscoverySource.ID }?.catalogueArtworkCandidates(false, true)?.firstOrNull(),
        isManga = true, mangaKey = journalTitle?.identity(),
        readerBottomSpace = readerBottomSpace.takeIf { activeChapter != null })) }
    val titleSource = title?.let { entry ->
        if (openedFromDownloads && offline != null) remember(entry.sourceId, entry.id, offline) { DownloadedMangaSource(entry, offline) }
        else registry.byId(entry.sourceId)
    }
    if (title != null && titleSource != null) {
        if (activeChapter != null) {
            SideEffect { onHeroUnderBarsChanged(false) }
            AppChromeTakeoverEffect()
            val neighbors = remember(activeChapter, availableChapters) { chapterNeighbors(activeChapter, availableChapters) }
            DisposableEffect(activeChapter, offline) {
                val key = offlineChapterKey(activeChapter)
                MangaSmartDownloads.openKey = key
                onDispose { if (MangaSmartDownloads.openKey == key) MangaSmartDownloads.openKey = null }
            }
            MangaReader(title, activeChapter, titleSource, store, availableChapters, onBack = back,
                onReaderBottomSpace = { readerBottomSpace = it },
                onFinished = { if (offline != null && offline.autoNext() && eligibleOfflineChapter(activeChapter)) {
                    if (offline.read(activeChapter)?.state == OfflineState.COMPLETE) scheduleMangaSmart(healthContext, offline, activeChapter)
                    else if (!openedFromDownloads) MangaSmartDownloads.upcoming(activeChapter, availableChapters, offline.smartOptions().count).forEach { next ->
                        if (offline.read(next) == null && offline.automaticBytes() < offline.smartOptions().limitBytes)
                            runCatching { scheduleMangaOffline(healthContext, offline, title, next, offline.wifiOnly(), automatic = true) }
                    }
                }; val canonical = discoveryParent ?: store.linkedCatalogue(title); if (canonical != null && chapterTrackers.isNotEmpty()) scope.launch {
                    // Resume references may only contain the previously linked IDs.
                    // Refresh exact metadata when needed; never guess a different title.
                    val resolved = if (completedMangaChapter(activeChapter.chapterNumber) != null)
                        resultOf { (provider as? MangaDiscoverySource)?.completeDetails(canonical) ?: canonical }.getOrElse { canonical }
                    else canonical
                    chapterTrackers.forEach { (service, tracker) ->
                        resultOf { tracker.finishChapter(resolved, activeChapter.chapterNumber) }.onFailure {
                            android.widget.Toast.makeText(healthContext, "${service.label} chapter sync failed; update from My List", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    accountRefresh++
                } },
                startAtEnd = openPreviousAtEnd,
                onChapter = { openPreviousAtEnd = false; chapter = it },
                previousChapter = neighbors.first?.let { entry -> { openPreviousAtEnd = true; chapter = entry } },
                nextChapter = neighbors.second?.let { entry -> { openPreviousAtEnd = false; chapter = entry } },
                upcomingChapter = neighbors.second)
        } else {
            MangaDetails(title, titleSource, store, saved.firstOrNull { it.title.identity() == title.identity() }, readImmediately, openChapters = discoveryParent != null, onBack = back,
                onBookmark = { value -> store.bookmark(title, value); saved = store.all() },
                onChapter = { entry, entries -> readImmediately = false; openPreviousAtEnd = false; availableChapters = entries; chapter = entry },
                onProvider = { entry -> store.linkCatalogue(entry, title); discoveryParent = title; readImmediately = false; selected = entry },
                onTrack = if (tracking != null && title.sourceId == MangaDiscoverySource.ID) { { accountTitle = title; accountDialog = true } } else null,
                accountEntry = remoteEntry?.takeIf { it.title.id == title.id && title.sourceId == MangaDiscoverySource.ID },
                onRelated = { entry -> discoveryParent = null; readImmediately = false; selected = entry }, onHeroUnderBarsChanged = onHeroUnderBarsChanged)
        }
        return
    }
    if (section == MangaSection.DOWNLOADS && offline != null) {
        SideEffect { onHeroUnderBarsChanged(false) }
        MangaOfflineLibrary(offline, onBrowse = { readImmediately = false; selected = openComicTitle }, onRead = { row, entries ->
            openedFromDownloads = true; selected = row.manga; availableChapters = entries; chapter = row.chapter()
        })
        return
    }
    val heroScrollClearance = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.roundToPx() }
    val overHero = home && results.isNotEmpty() && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < heroScrollClearance
    SideEffect { onHeroUnderBarsChanged(overHero) }
    val preserveAmbientHeader = (home || browse) && ambientEnabled && !ambientPerformanceMode && !device.isTv
    val browseAtTop by remember(browse, listState) { derivedStateOf { browse && !listState.canScrollBackward } }
    Scaffold(
        modifier = Modifier.fillMaxSize().glassAtmosphere(), containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            ScrollAwareTopBar {
                Column(
                    Modifier.fillMaxWidth().then(
                        when {
                            overHero -> Modifier.chromeFade(true)
                            home -> Modifier.chromeFade(false, preserveAmbient = preserveAmbientHeader)
                            browseAtTop -> Modifier
                            browse -> Modifier.browseHeaderGlass(null, preserveAmbient = preserveAmbientHeader)
                            // Keep the existing non-ambient Library/Downloads treatment.
                            else -> Modifier.browseHeaderGlass(null)
                                .background(MaterialTheme.colorScheme.background.copy(alpha = .96f))
                        }
                    )
                ) {
                    if (home) {
                        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = if (device.isTablet) 16.dp else device.pagePadding, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val foreground = if (overHero) Color.White else MaterialTheme.colorScheme.onSurface
                            Box(Modifier.weight(1f)) { ContentModeWordmark(textColor = foreground) }
                            IconButton(onClick = { homeTool = MangaHomeTool.DISCOVER }, modifier = Modifier.tourTarget(TourTarget.MANGA_DISCOVER)) {
                                Icon(Icons.Default.Casino, "Mood discovery", tint = foreground)
                            }
                            IconButton(onClick = { homeTool = MangaHomeTool.NOTIFICATIONS }) {
                                BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 99) "99+" else unread.toString()) } }) {
                                    Icon(Icons.Default.Notifications, "Notifications", tint = foreground)
                                }
                            }
                            IconButton(onClick = { homeTool = MangaHomeTool.CALENDAR }) {
                                Icon(Icons.Default.DateRange, "Publication calendar", tint = foreground)
                            }
                        }
                    } else PageTitleBar(when (section) {
                        MangaSection.BROWSE -> "Browse"
                        MangaSection.LIBRARY -> "My List"
                        MangaSection.DOWNLOADS -> "Downloads"
                        else -> "Manga"
                    }, subtitle = if (browse) "Find your next obsession" else null, trailing = {
                        if (library) Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { importArchive.launch(arrayOf("application/zip", "application/vnd.comicbook+zip", "application/octet-stream")) }, enabled = !importBusy) { Icon(Icons.Default.FolderOpen, "Import local archive") }
                            if (account != null) com.anilili.ui.profile.LibraryAccountPill(
                                name = remoteList?.identity?.name ?: account.label,
                                avatar = remoteList?.identity?.avatar,
                                onClick = { showAccountProfile = true },
                            )
                        }
                    })

                }
            }
        }
    ) { padding ->
        val side = device.pagePadding
        val railInset = LocalAppChromeStartInset.current
        val filtered = if (provider.hasNativeCatalogue) results else results.filter { genre == null || genre in it.genres }
        val remoteById = remoteList?.entries.orEmpty().associateBy { it.title.id }
        val localVisible = saved.filter { !store.hiddenFromList(it.title) && (it.bookmarked || it.chapterId != null) }
        fun accountFor(entry: MangaSaved): MangaAccountEntry? = store.linkedCatalogue(entry.title)?.id?.let { remoteById[it] }
        val merged = localVisible.filter { entry -> accountFor(entry) == null } + remoteById.values.map { remote ->
            val local = localVisible.firstOrNull { accountFor(it)?.title?.id == remote.title.id }
            MangaSaved(remote.title, local?.bookmarked == true, null, 0, local?.updated ?: 0L)
        }
        val list = merged.filter { !store.hiddenFromList(it.title) }.filter { entry -> collection == null || store.category(entry.title) == collection }.filter { entry ->
            val status = accountFor(entry)?.status
            when (libraryFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.READING -> status in setOf("CURRENT", "REPEATING") || (status == null && entry.chapterId != null)
                LibraryFilter.PLANNING -> status == "PLANNING"
                LibraryFilter.COMPLETED -> status == "COMPLETED"
                LibraryFilter.PAUSED -> status == "PAUSED"
                LibraryFilter.DROPPED -> status == "DROPPED"
                LibraryFilter.SAVED -> entry.bookmarked
            }
        }.filter { query.isBlank() || it.title.title.contains(query, ignoreCase = true) }.distinctBy { entry -> store.linkedCatalogue(entry.title)?.identity() ?: entry.title.identity() }.let { items -> when (librarySort) { "Title" -> items.sortedBy { it.title.title.lowercase() }; "Progress" -> items.sortedByDescending { entry ->
                val remote = accountFor(entry)
                val total = remote?.title?.knownChapterCount?.takeIf { it > 0 }
                if (remote != null && total != null) (remote.progress.toFloat() / total).coerceIn(0f, 1f)
                else if (entry.pageCount > 0) (entry.page + 1f) / entry.pageCount else 0f
            }; else -> items } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = ((maxWidth.value - railInset.value - side.value * 2 + 10) / (device.gridMinWidth.value + 10)).toInt().coerceIn(2, 7)
            val browseRows = remember(browse, filtered, columns) {
                if (browse) filtered.chunked(columns) else emptyList()
            }
            val browseTitles = remember(browseRows) {
                browseRows.mapIndexed { index, row -> "browse-row-$index-${row.first().identity()}" to row.first() }.toMap()
            }
            val visibleArtwork by remember(listState, homeArtwork, continueEntries, filtered, recent, genre, browse, browseTitles) {
                derivedStateOf {
                    val key = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                        it.index == listState.firstVisibleItemIndex
                    }?.key as? String
                    val title = when {
                        browse -> key?.let { browseTitles[it] } ?: filtered.firstOrNull()
                        key == "continue" -> continueEntries.firstOrNull()?.title
                        key == "popular" -> filtered.firstOrNull()
                        key == "recent" -> recent.firstOrNull { candidate ->
                            filtered.none { it.identity() == candidate.identity() } && (genre == null || genre in candidate.genres)
                        }
                        key?.startsWith("genre-") == true -> filtered.firstOrNull { key.removePrefix("genre-") in it.genres }
                        else -> null
                    }
                    title?.catalogueArtworkCandidates(hero = false, portrait = true)?.firstOrNull() ?: homeArtwork
                }
            }
            val selectedArtwork = if (ambientPerformanceMode) homeArtwork else visibleArtwork
            if ((home || (browse && !ambientPerformanceMode)) && ambientEnabled && !device.isTv && selectedArtwork != null) {
                HomeAmbient(selectedArtwork, listState, Modifier.matchParentSize(), MangaNetwork.catalogueImageLoader(healthContext))
            }
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = side + railInset, end = side, top = if (home && results.isNotEmpty()) 0.dp else padding.calculateTopPadding() + 8.dp,
                    bottom = maxOf(padding.calculateBottomPadding(), bottom + AppChromeListBottomGap)),
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (home && results.isNotEmpty()) {
                    item("featured") {
                        MangaHomeCarousel(results.take(5), Modifier.requiredWidth(maxWidth).offset(x = -railInset / 2), padding.calculateTopPadding(),
                            onDetails = { readImmediately = false; selected = it },
                            onRead = { readImmediately = true; selected = it }, onActive = { activeHero = it })
                    }
                }
                if (library && account != null && (accountLoading || accountFailed || (remoteList?.unmatched ?: 0) > 0)) item("account-sync-state") {
                    if (accountLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (accountFailed) TextButton(onClick = { accountRefresh++ }) { Text("Could not refresh ${account.label} · Retry") }
                    if ((remoteList?.unmatched ?: 0) > 0) Text("${remoteList?.unmatched} titles have no catalogue match", style = MaterialTheme.typography.labelSmall)
                }
                if (browse || library) item("search") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { PageSearchField(query, { query = it }, if (browse) "Search manga, manhwa, manhua..." else "Search reading list", "Clear search") }
                        if (browse) FilledTonalIconButton(onClick = { browseFilters = !browseFilters }) { Icon(Icons.Default.FilterList, "Toggle filters") }
                    }
                }
                if ((home || browse) && (provider.metadataOnly || provider.hasNativeCatalogue)) item("filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (browse) Text("Categories", style = MaterialTheme.typography.titleSmall)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf(MangaKind.ALL, MangaKind.MANGA, MangaKind.MANHWA, MangaKind.MANHUA)) { option ->
                                GenrePill(option.label, kind == option, { kind = option; genre = null })
                            }
                        }
                        val genres = MangaDiscoverySource.GENRES
                        if (browse && (browseFilters || genre != null || order != MangaOrder.POPULAR)) PageFilterRow {
                            PageFilterPill(genre ?: "Genres", listOf(PageFilterOption(null, "All genres")) + genres.map { PageFilterOption(it, it) }, { genre = it }, Modifier.weight(1f))
                            PageFilterPill(if (order == MangaOrder.POPULAR) "Popular" else "Recent", listOf(PageFilterOption("popular", "Popular"), PageFilterOption("recent", "Updated listings")), { value -> order = if (value == "recent") MangaOrder.RECENT else MangaOrder.POPULAR; genre = null }, Modifier.weight(1f))
                        } else if (!browse && genres.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { GenrePill("All genres", genre == null, { genre = null }) }
                            items(genres) { option -> GenrePill(option, genre == option, { genre = if (genre == option) null else option }) }
                        }
                    }
                }
                if (home && continueEntries.isNotEmpty()) item("continue") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        MangaHeading("Continue Reading")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(continueEntries, key = { it.title.identity() }) { entry ->
                                MangaContinueCard(entry, Modifier.width(continueCardWidth()), onMenu = { manageEntry = entry }) { openSaved(entry, true) }
                            }
                        }
                    }
                }
                if (home || browse) {
                    if (loading) item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    error?.let { message -> item {
                        MangaError(message) { retry++ }
                        CopyProviderDiagnostics(provider.id)
                    } }
                    if (!loading && error == null && filtered.isEmpty()) item { MangaEmpty("No titles found", if (provider.id == LocalMangaSource.ID) "Import a comic archive from My List." else "Try another search or genre.") }
                    if (home && filtered.isNotEmpty() && !provider.sampleOnly) item("popular") { MangaRail(if (provider.id == LocalMangaSource.ID) "Your comics" else "Popular Now", filtered.take(15), onClick = { selected = it }) }
                    if (home && recent.any { entry -> filtered.none { it.identity() == entry.identity() } && (genre == null || genre in entry.genres) }) item("recent") { MangaRail(if (provider.id == LocalMangaSource.ID) "Recently Imported" else "Recently Updated", recent.filter { entry -> filtered.none { it.identity() == entry.identity() } && (genre == null || genre in entry.genres) }, onClick = { selected = it }) }
                    if (home && genre == null && !provider.sampleOnly) filtered.flatMap { it.genres }.distinct().take(6).forEach { category ->
                        val shelf = filtered.filter { category in it.genres }
                        if (shelf.size >= 2) item("genre-$category") { MangaRail(category, shelf, onClick = { selected = it }) }
                    }
                    if (browse && (filtered.isNotEmpty() || hasMore)) {
                        item { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { MangaHeading(if (query.isBlank()) "Discover manga" else "Search results") }; Text("${filtered.size}${if (hasMore) "+" else ""} titles · ${if (order == MangaOrder.POPULAR) "Popular" else "Recent"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                        itemsIndexed(browseRows, key = { index, row -> "browse-row-$index-${row.first().identity()}" }) { _, row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { manga -> MangaPoster(manga, Modifier.weight(1f)) { selected = manga } }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        if (hasMore) item("more") {
                            OutlinedButton(onClick = {
                                if (!moreLoading) scope.launch {
                                    val generation = catalogGeneration
                                    moreLoading = true
                                    resultOf { provider.catalogPage(query.trim(), kind, order, genre, offset, 24) }.onSuccess { batch ->
                                        if (generation == catalogGeneration) { results = (results + batch.items).distinctBy { it.identity() }; offset = batch.nextOffset ?: offset; hasMore = batch.nextOffset != null }
                                    }.onFailure { if (generation == catalogGeneration) error = healthError(it) }
                                    if (generation == catalogGeneration) moreLoading = false
                                }
                            }, enabled = !moreLoading, modifier = Modifier.fillMaxWidth(), colors = cinematicSecondaryButtonColors(), border = cinematicSecondaryButtonBorder()) { Text(if (moreLoading) "Loading…" else "Load more") }
                        }
                    }
                } else if (library) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(if (account != null) LibraryFilter.entries.toList() else listOf(LibraryFilter.ALL, LibraryFilter.READING, LibraryFilter.SAVED)) { filter -> FilterChip(selected = libraryFilter == filter, onClick = { libraryFilter = filter }, label = { Text(filter.label) }, colors = cinematicFilterChipColors(), shape = CircleShape) }
                        }
                    }
                    if (collections.isNotEmpty()) item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = collection == null, onClick = { collection = null }, label = { Text("All collections") }) }
                            items(collections) { name -> FilterChip(selected = collection == name, onClick = { collection = name }, label = { Text(name) }) }
                        }
                    }
                    item {
                        PageFilterRow {
                            PageFilterPill("Sort: $librarySort", listOf("Recent", "Title", "Progress").map { PageFilterOption(it, it) }, { librarySort = it ?: "Recent" }, if (device.isTablet) Modifier.widthIn(max = 320.dp).weight(1f, fill = false) else Modifier.weight(1f))
                            IconButton(onClick = { libraryGrid = !libraryGrid }) { Icon(if (libraryGrid) Icons.Default.ViewList else Icons.Default.GridView, if (libraryGrid) "List view" else "Grid view") }
                        }
                    }
                    if (accountLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (accountFailed) item {
                        TextButton(onClick = { accountRefresh++ }) { Text("Couldn't load ${account?.label ?: "account"} list · Retry") }
                    }
                    if (list.isEmpty() && !accountLoading && !accountFailed) item { MangaEmpty("Your reading list is empty", "Bookmark a title or start a chapter to see it here.") }
                    if (libraryGrid) items(list.chunked(columns)) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { entry ->
                                val remote = accountFor(entry)
                                val label = remote?.let { "${mangaStatusLabel(it.status)} · ${it.progress} ch" } ?: entry.readLabel()
                                MangaPoster(entry.title, Modifier.weight(1f), subtitle = label,
                                    progress = remote?.let { item -> item.title.knownChapterCount?.takeIf { it > 0 }?.let { item.progress.toFloat() / it } } ?: if (entry.pageCount > 0) (entry.page + 1f) / entry.pageCount else null,
                                    onMenu = { manageEntry = entry }) { openSaved(entry, false) }
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    } else items(list, key = { it.title.identity() }) { entry ->
                        Row(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp)).clickable { openSaved(entry, false) }.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            MangaArtwork(entry.title, modifier = Modifier.width(64.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(entry.title.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(accountFor(entry)?.let { "${mangaStatusLabel(it.status)} · ${it.progress} ch" } ?: entry.readLabel(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val remote = accountFor(entry)
                                val total = remote?.title?.knownChapterCount?.takeIf { it > 0 }
                                if (remote != null && total != null) {
                                    LinearProgressIndicator(progress = { (remote.progress.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                                } else if (entry.pageCount > 0) LinearProgressIndicator(progress = { ((entry.page + 1f) / entry.pageCount).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                                if (registry.byId(entry.title.sourceId) == null) Text("Provider unavailable", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { manageEntry = entry }) { Icon(Icons.Default.MoreVert, "Manage list entry") }
                        }
                    }
                } else item { MangaEmpty("No downloaded chapters", "Open Downloads to manage offline chapters.") }
                item("source") {
                    TextButton(onClick = { attribution = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Info, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Sources & credits", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MangaArtwork(title: MangaTitle, modifier: Modifier, contentScale: ContentScale = ContentScale.Crop, large: Boolean = false, continueBadge: Boolean = false) {
    val linked = LocalReadingStore.current?.let { store -> remember(store, title) { store.linkedCatalogue(title) } }
    val catalogue = if (title.sourceId == MangaDiscoverySource.ID) title else linked
    if (catalogue != null) {
        val context = LocalContext.current
        val device = LocalAppDeviceProfile.current
        val candidates = remember(catalogue, large, device.isTablet, device.isExpanded, device.isTv) {
            catalogue.catalogueArtworkCandidates(hero = large, portrait = !device.isTablet && !device.isExpanded && !device.isTv)
        }
        var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
        val url = candidates.getOrNull(candidateIndex)
        if (url != null) {
            // Let Coil decode to the actual measured display size, not a tiny thumbnail or
            // an unbounded original bitmap. The CDN supplies the highest available cover.
            val request = remember(url, context) { ImageRequest.Builder(context).data(url).diskCachePolicy(coil.request.CachePolicy.DISABLED).precision(coil.size.Precision.EXACT).build() }
            var imageReady by remember(url) { mutableStateOf(false) }
            Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
                AsyncImage(model = request, contentDescription = title.title, modifier = Modifier.fillMaxSize(), contentScale = contentScale, imageLoader = MangaNetwork.catalogueImageLoader(context),
                    onSuccess = { imageReady = true }, onError = { if (candidateIndex < candidates.size) candidateIndex++ })
                if (continueBadge && imageReady) ContinueReadingBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
            return
        }
    }
    val source = LocalMangaRegistry.current.byId(title.sourceId)
    var artworkFinished by remember(source, title.id) { mutableStateOf(false) }
    var artworkRetry by remember(source, title.id) { mutableIntStateOf(0) }
    val model by produceState<Any?>(null, source, title.id, artworkRetry) {
        value = null
        artworkFinished = false
        try {
            // Only an explicit Retry may restore an old provider session from reading history.
            if (artworkRetry > 0) source?.prepareTitle(title)
            value = source?.artwork(title.id)
        }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { value = null }
        artworkFinished = true
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
        when (val art = model) {
            is android.graphics.Bitmap -> {
                Image(art.asImageBitmap(), title.title, Modifier.fillMaxSize(), contentScale = contentScale)
                if (continueBadge) ContinueReadingBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
            is android.net.Uri -> {
                var ready by remember(art) { mutableStateOf(false) }
                AsyncImage(model = art, contentDescription = title.title, modifier = Modifier.fillMaxSize(), contentScale = contentScale, imageLoader = MangaNetwork.imageLoader(LocalContext.current), onSuccess = { ready = true })
                if (continueBadge && ready) ContinueReadingBadge(Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
            else -> {
                val providerState = LocalMangaProviderState.current
                val context = LocalContext.current
                if (artworkFinished && title.sourceId in providerState.sources) {
                    IconButton(onClick = { artworkRetry++ }, modifier = Modifier.align(Alignment.Center)) { Icon(Icons.Default.Refresh, "Retry cover") }
                    IconButton(onClick = { ProviderDiagnosticJournal.copy(context, providerState, title.sourceId) }, modifier = Modifier.align(Alignment.TopEnd).size(40.dp)) { Icon(Icons.Default.Info, "Copy thumbnail diagnostics", modifier = Modifier.size(18.dp)) }
                } else Icon(Icons.Default.Book, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .55f), modifier = Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun MangaHeading(label: String) { RailTitle(label, dragHandle = null) }

@Composable
private fun MangaEmpty(title: String, body: String) {
    Column(Modifier.fillMaxWidth().glassCard().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Default.Book, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MangaHomeCarousel(titles: List<MangaTitle>, modifier: Modifier, topInset: androidx.compose.ui.unit.Dp, onDetails: (MangaTitle) -> Unit, onRead: (MangaTitle) -> Unit, onActive: (MangaTitle) -> Unit) {
    if (titles.isEmpty()) return
    val device = LocalAppDeviceProfile.current
    val pager = rememberPagerState(pageCount = { titles.size })
    val dragging by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(titles, pager.settledPage) { titles.getOrNull(pager.settledPage)?.let(onActive) }
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val height = topInset + when {
        device.isTablet -> if (configuration.screenWidthDp > configuration.screenHeightDp) (configuration.screenHeightDp.dp / device.uiScale * .70f).coerceIn(300.dp, 410.dp) else 440.dp
        device.isExpanded -> 370.dp
        else -> 378.dp
    }
    LaunchedEffect(titles.map { it.identity() }, pager.settledPage, dragging) {
        if (!dragging && titles.size > 1) {
            delay(7000)
            pager.animateScrollToPage((pager.settledPage + 1) % titles.size)
        }
    }
    Box(modifier.height(height).clip(RoundedCornerShape(0.dp))) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { titles[it].identity() }) { index ->
            val title = titles[index]
            val art = remember { HazeState() }
            Box(Modifier.fillMaxSize().clickable { onDetails(title) }) {
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(0f to Color.Black, .70f to Color.Black, .82f to Color.Black.copy(alpha = .82f), .93f to Color.Black.copy(alpha = .30f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                }.hazeSource(art)) {
                    MangaArtwork(title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, large = true)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .26f), .30f to Color.Black.copy(alpha = .06f), .50f to Color.Black.copy(alpha = .20f), .68f to Color.Black.copy(alpha = .54f), .84f to Color.Black.copy(alpha = .68f), 1f to Color.Black.copy(alpha = .35f))))
                }
                Column(Modifier.align(Alignment.BottomCenter) .fillMaxWidth(if (device.isTablet) 1f else if (device.isExpanded) .8f else 1f).padding(start = device.pagePadding + LocalAppChromeStartInset.current, end = device.pagePadding).padding(top = 8.dp, bottom = if (device.isTablet && titles.size > 1) 48.dp else if (titles.size > 1) 64.dp else 40.dp)) {
                    Box(Modifier.fillMaxWidth(if (device.isExpanded) .6f else .78f).height(if (device.isExpanded) 68.dp else 64.dp), contentAlignment = Alignment.CenterStart) {
                        ShrinkingTitle(text = title.title, style = (if (device.isExpanded) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge).copy(fontWeight = FontWeight.Black, lineHeight = if (device.isExpanded) 42.sp else 28.sp), color = Color.White, maxLines = 2, minFontSize = 17.sp)
                    }
                    Text(listOf(title.metadata(), title.genres.take(3).joinToString(" · ")).filter { it.isNotBlank() }.joinToString(" · "), color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val summary = remember(title.description) { cleanMangaDescription(androidx.core.text.HtmlCompat.fromHtml(title.description, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString()) }
                    if (summary.isNotBlank()) Text(summary, color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp).fillMaxWidth(.86f))
                    Row(Modifier.padding(top = 12.dp, bottom = 2.dp).widthIn(max = 286.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HomeHeroAction("Read Now", Icons.Default.Book, true, art, { onRead(title) }, Modifier.weight(1f))
                        HomeHeroAction("Details", Icons.Default.Info, false, art, { onDetails(title) }, Modifier.weight(1f))
                    }
                }
            }
        }
        if (titles.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            heroVisibleIndicatorIndices(pager.currentPage, titles.size).forEach { i -> Box(Modifier.size(21.dp).clickable { scope.launch { pager.animateScrollToPage(i) } }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(if (i == pager.currentPage) 12.dp else 4.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (i == pager.currentPage) 1f else .35f)))
            } }
        }
    }
}

@Composable
private fun MangaDetailHero(title: MangaTitle, source: MangaSource, topInset: androidx.compose.ui.unit.Dp, compactPane: Boolean = false) {
    val device = LocalAppDeviceProfile.current
    val height = topInset + if (compactPane) 250.dp else if (device.isExpanded) 330.dp else if (device.isTablet) 300.dp else 272.dp
    Box(Modifier.fillMaxWidth().height(height)) {
        MangaArtwork(title, modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.White, .54f to Color.White, .75f to Color.White.copy(alpha = .78f), .92f to Color.White.copy(alpha = .22f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        }, contentScale = ContentScale.Crop, large = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .40f), .35f to Color.Transparent, .55f to Color.Black.copy(alpha = .22f), .85f to Color.Black.copy(alpha = .72f), 1f to Color.Transparent)))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = device.pagePadding, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Bottom) {
            MangaArtwork(title, modifier = Modifier.width(if (device.isTablet) 120.dp else 96.dp).aspectRatio(2f/3f).clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShrinkingTitle(text = title.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black), maxLines = 3, minFontSize = 15.sp, color = Color.White)
                Text(title.metadata(), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .9f))
                val stats = listOfNotNull(title.averageScore?.let { "$it% score" }, title.popularity?.let { "${java.text.NumberFormat.getIntegerInstance().format(it)} members" }).joinToString(" · ")
                if (stats.isNotBlank()) Text(stats, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = .9f))
            }
        }
    }
}

@Composable
private fun MangaDetailStats(title: MangaTitle, chapterCount: Int) {
    val stats = listOfNotNull(
        title.status.takeIf { it.isNotBlank() }?.let { it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() } to "Status" },
        title.kind.label.takeUnless { title.kind == MangaKind.OTHER }?.let { it to "Format" },
        title.year?.let { it.toString() to "Year" },
        (title.knownChapterCount ?: chapterCount.takeIf { it > 0 })?.let { it.toString() to "Chapters" }
    )
    // Same centered, overflow-scrollable quick facts treatment as anime details.
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        contentPadding = PaddingValues(vertical = 5.dp),
    ) {
        items(stats) { (value, label) ->
            Column(
                Modifier.widthIn(min = 90.dp).glassCard(RoundedCornerShape(16.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    softWrap = false, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 168.dp))
                Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

@Composable
private fun MangaAnimeAdaptations(title: MangaTitle) {
    val open = LocalOpenAnimeDetails.current ?: return
    val id = title.id.toIntOrNull()?.takeIf { it > 0 } ?: return
    val adaptations by produceState<List<com.anilili.data.model.Media>>(emptyList(), id) {
        value = resultOf { com.anilili.data.AppGraph.aniList.mangaAnimeAdaptations(id) }.getOrDefault(emptyList())
    }
    if (adaptations.isNotEmpty()) {
        MangaHeading("Anime adaptations")
        val width = LocalAppDeviceProfile.current.posterWidth
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(adaptations, key = { it.id }) { media -> AnimeCard(media, { open(media.id) }, Modifier.width(width)) }
        }
    }
}

@Composable
private fun MangaRelatedTitles(title: MangaTitle, onChoose: (MangaTitle) -> Unit) {
    var related by remember(title.id) { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var recommended by remember(title.id) { mutableStateOf<List<MangaTitle>>(emptyList()) }
    var loading by remember(title.id) { mutableStateOf(true) }
    var failed by remember(title.id) { mutableStateOf(false) }
    var retry by remember(title.id) { mutableIntStateOf(0) }
    LaunchedEffect(title.id, retry) {
        loading = true; failed = false
        val catalogue = MangaDiscoverySource()
        resultOf { catalogue.relatedTitles(title.id) }.onSuccess { related = it }.onFailure { failed = true }
        resultOf { catalogue.recommendedTitles(title.id) }.onSuccess { recommended = it }.onFailure { failed = true }
        loading = false
    }
    val suggestions = recommended.filterNot { item -> related.any { it.id == item.id } }
    val device = LocalAppDeviceProfile.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (related.isNotEmpty()) MangaRelatedGrid("Related manga", related, onChoose)
        if (suggestions.isNotEmpty()) MangaRelatedGrid("More like this", suggestions, onChoose)
        MangaAnimeAdaptations(title)
        if (!loading && failed) MangaError("Some related titles could not load") { retry++ }
        else if (!loading && related.isEmpty() && suggestions.isEmpty()) MangaEmpty("No related manga", "AniList has no related manga or recommendations for this title.")
    }
}

@Composable
internal fun MangaRelatedGrid(label: String, titles: List<MangaTitle>, onChoose: (MangaTitle) -> Unit) {
    val device = LocalAppDeviceProfile.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val spacing = if (device.isTv) 16.dp else 9.dp
        val count = device.homePosterColumns(maxWidth, spacing).coerceAtLeast(2)
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            MangaHeading(label)
            titles.chunked(count).forEachIndexed { index, row ->
                Row(Modifier.fillMaxWidth().balancedReveal(row.first().id, delayMillis = index.coerceAtMost(2) * 40, once = true), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    row.forEach { item -> MangaPoster(item, Modifier.weight(1f)) { onChoose(item) } }
                    repeat(count - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MangaPoster(title: MangaTitle, modifier: Modifier = Modifier, subtitle: String? = null, progress: Float? = null, onMenu: (() -> Unit)? = null, onClick: () -> Unit) {
    val device = LocalAppDeviceProfile.current
    val poster = rememberPosterElements()
    val showTitle = poster.shows(PosterElement.TITLE)
    val showDetails = poster.shows(PosterElement.DETAILS)
    val pressSource = remember { MutableInteractionSource() }
    val pressed by pressSource.collectIsPressedAsState()
    val motion = rememberLumosMotionEnabled() && !device.isTv
    val scale by animateFloatAsState(if (motion && pressed) .975f else 1f,
        tween(if (pressed) LumosMotionTiming.PRESS else LumosMotionTiming.RELEASE, easing = FastOutSlowInEasing), label = "mangaPosterPress")
    val style = if (device.isTv) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelLarge
    val titleHeight = with(LocalDensity.current) { style.lineHeight.toDp() * 2 + 4.dp }
    Column(modifier.focusHighlight(if (showTitle || showDetails) CaptionedCardShape else RoundedCornerShape(12.dp))
        .dpadClickable(onClick = onClick, onLongClick = onMenu ?: onClick)
        .combinedClickable(interactionSource = pressSource, indication = LocalIndication.current,
            onClickLabel = "Open details for ${title.title}", onClick = onClick, onLongClick = onMenu)) {
        Box(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }
            .aspectRatio(2f / 3f).glassCard(RoundedCornerShape(18.dp))) {
            MangaArtwork(title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            title.averageScore?.takeIf { poster.shows(PosterElement.SCORE) }?.let { score ->
                RatingBadge(score, Modifier.align(Alignment.TopEnd).padding(5.dp))
            }
            if (progress != null) LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            if (onMenu != null && !device.isTv) ContinueCardOverflow(title.title, onMenu, Modifier.align(Alignment.TopStart))
        }
        if (showTitle) Text(title.title, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (device.isTv) 8.dp else 5.dp).heightIn(min = titleHeight))
        val label = subtitle ?: listOfNotNull(title.kind.label.takeUnless { title.kind == MangaKind.OTHER }, title.year?.toString(), title.knownChapterCount?.let { "$it CH" }).joinToString("  ·  ")
        if (showDetails && label.isNotBlank()) Text(label, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = if (showTitle) 2.dp else 5.dp))
    }
}

@Composable
private fun MangaRail(label: String, titles: List<MangaTitle>, onClick: (MangaTitle) -> Unit) {
    val width = LocalAppDeviceProfile.current.posterWidth
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MangaHeading(label)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(titles, key = { it.identity() }) { title -> MangaPoster(title, Modifier.width(width)) { onClick(title) } }
        }
    }
}

@Composable
private fun ContinueReadingBadge(modifier: Modifier = Modifier) {
    Box(modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = .65f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Book, "Continue reading", tint = Color.White, modifier = Modifier.size(16.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MangaContinueCard(entry: MangaSaved, modifier: Modifier, onMenu: () -> Unit, onClick: () -> Unit) {
    val device = LocalAppDeviceProfile.current
    Column(modifier.focusHighlight(CaptionedCardShape)
        .dpadClickable(onClick = onClick, onLongClick = onMenu)
        .combinedClickable(onClickLabel = "Resume ${entry.title.title}", onLongClickLabel = "Manage Continue Reading", onClick = onClick, onLongClick = onMenu)) {
        Box(Modifier.fillMaxWidth() .aspectRatio(if (device.isTv || device.isTablet) 16f / 9f else 1.4f).glassCard(RoundedCornerShape(18.dp))) {
            MangaArtwork(entry.title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(.16f)))
            Box(Modifier.align(Alignment.Center).size(32.dp).clip(CircleShape)
                .background(Color.Black.copy(.50f)).border(1.dp, Color.White.copy(.24f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Book, null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            if (!device.isTv) ContinueCardOverflow(entry.title.title, onMenu, Modifier.align(Alignment.TopEnd))
            if (entry.pageCount > 0) {
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(Color.White.copy(.25f))) {
                    Box(Modifier.fillMaxWidth(((entry.page + 1f) / entry.pageCount).coerceIn(0f, 1f)).height(2.dp).background(MaterialTheme.colorScheme.primary))
                }
            }
        }
        Text(entry.title.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
        Text(entry.readLabel(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MangaDetails(title: MangaTitle, source: MangaSource, store: MangaReadingStore, saved: MangaSaved?, readImmediately: Boolean, openChapters: Boolean, onBack: () -> Unit, onBookmark: (Boolean) -> Unit, onChapter: (MangaChapter, List<MangaChapter>) -> Unit, onProvider: (MangaTitle) -> Unit, onTrack: (() -> Unit)?, accountEntry: MangaAccountEntry?, onRelated: (MangaTitle) -> Unit, onHeroUnderBarsChanged: (Boolean) -> Unit) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val detailContext = LocalContext.current
    val offline = LocalMangaOffline.current
    val downloadable = offline != null && eligibleOfflineSource(source.id)
    val downloads by if (offline != null && downloadable) rememberOfflineEntries(offline) else remember { mutableStateOf(emptyList<OfflineChapter>()) }
    var selection by remember(title.id) { mutableStateOf<Set<String>>(emptySet()) }
    var selecting by remember(title.id) { mutableStateOf(false) }
    var wifiOnly by remember(offline) { mutableStateOf(offline?.wifiOnly() ?: true) }
    var linkError by remember { mutableStateOf(false) }
    var linksMenu by remember(title.sourceId, title.id) { mutableStateOf(false) }
    if (linkError) AlertDialog(onDismissRequest = { linkError = false }, title = { Text("Couldn't open link") }, confirmButton = { TextButton(onClick = { linkError = false }) { Text("OK") } })
    var chapters by remember(title) { mutableStateOf<List<MangaChapter>>(emptyList()) }
    var loading by remember(title) { mutableStateOf(true) }
    var error by remember(title) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var language by rememberSaveable(title.sourceId, title.id) { mutableStateOf(source.chapterLanguages.firstOrNull() ?: "und") }
    var ascending by rememberSaveable(title.id) { mutableStateOf(true) }
    var details by remember(title) { mutableStateOf(title) }
    var tab by rememberSaveable(title.sourceId, title.id, openChapters, readImmediately) { mutableStateOf(if (source.metadataOnly && readImmediately) MangaDetailTab.PROVIDERS else if (openChapters) MangaDetailTab.CHAPTERS else MangaDetailTab.OVERVIEW) }
    var chapterQuery by rememberSaveable(title.id) { mutableStateOf("") }
    LaunchedEffect(title.id, language, retry) {
        chapters = emptyList(); loading = true; error = null
        if (source.metadataOnly) { loading = false; return@LaunchedEffect }
        resultOf { val prepared = source.prepareTitle(title); val entries = source.chapters(prepared.id, language); prepared to entries }.onSuccess { (prepared, entries) -> chapters = entries; Unit }.onFailure { error = healthError(it) }
        loading = false
    }
    val sorted = (if (ascending) chapters.reversed() else chapters).filter { chapterQuery.isBlank() || it.label().contains(chapterQuery, true) || it.title.contains(chapterQuery, true) }
    val resume = chapters.firstOrNull { it.matchesSaved(saved?.chapterId) }
    val first = resume ?: chapters.lastOrNull()
    LaunchedEffect(readImmediately, first?.id) { if (readImmediately && first != null) onChapter(first, chapters) }
    val detailListState = rememberLazyListState()
    val device = LocalAppDeviceProfile.current
    val bottomInset = LocalAppChromeBottomInset.current
    // A reading provider is a chapter destination, never another catalogue details page.
    val chapterHeader: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MangaHeading(if (loading) "Chapters" else "${chapters.size} chapters")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { ascending = !ascending }) { Icon(Icons.Default.Sort, null); Text(if (ascending) "Oldest" else "Newest") }
            }
            if (source.chapterLanguages.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                source.chapterLanguages.forEach { code ->
                    val label = if (code == "und") "All languages" else java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { code }
                    FilterChip(selected = language == code, onClick = { language = code }, label = { Text(label) }, colors = cinematicFilterChipColors(), shape = CircleShape)
                }
            }
            PageSearchField(chapterQuery, { chapterQuery = it }, "Search chapters", "Clear chapter search")
            if (downloadable && offline != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = wifiOnly, onClick = { wifiOnly = !wifiOnly; offline.setWifiOnly(wifiOnly) }, label = { Text("Wi-Fi only") })
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { selecting = !selecting; selection = emptySet() }, enabled = chapters.isNotEmpty()) { Text(if (selecting) "Cancel selection" else "Select chapters") }
                }
                if (selecting) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selection = sorted.filter { eligibleOfflineChapter(it) && downloads.none { row -> row.key == offlineChapterKey(it) && row.state == OfflineState.COMPLETE } }.map { it.id }.take(10).toSet() }) { Text("Select up to 10") }
                    Spacer(Modifier.weight(1f))
                    Button(enabled = selection.isNotEmpty(), onClick = {
                        chapters.filter { it.id in selection }.forEach { requestOffline(detailContext, offline, title, it, wifiOnly) }
                        selecting = false; selection = emptySet()
                    }) { Text("Download ${selection.size}") }
                }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { MangaError(it) { retry++ }; CopyProviderDiagnostics(source.id) }
            if (!loading && error == null && chapters.isEmpty()) { Text(if (source.sampleOnly) "No chapters authorized for in-app reading for this title." else "No readable chapters in this language."); CopyProviderDiagnostics(source.id) }
        }
    }
    val chapterRow: @Composable (MangaChapter) -> Unit = { entry ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { if (selecting) { if (eligibleOfflineChapter(entry) && downloads.none { it.key == offlineChapterKey(entry) && it.state == OfflineState.COMPLETE }) selection = if (entry.id in selection) selection - entry.id else if (selection.size < 10) selection + entry.id else selection } else onChapter(entry, chapters) }.padding(vertical = 12.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(listOf(entry.label(), entry.title.takeUnless { it.equals(entry.label(), true) }.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(entry.scanlationGroups.joinToString(", ").ifBlank { source.displayName }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.matchesSaved(saved?.chapterId)) Text("Resume · Page ${(saved?.page ?: 0) + 1}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
            if (downloadable && offline != null && eligibleOfflineChapter(entry)) {
                val record = downloads.firstOrNull { it.key == offlineChapterKey(entry) }
                if (selecting) Checkbox(checked = entry.id in selection, enabled = record?.state != OfflineState.COMPLETE,
                    onCheckedChange = { checked -> selection = if (!checked) selection - entry.id else if (selection.size < 10) selection + entry.id else selection })
                else OfflineChapterAction(title, entry, offline, record, wifiOnly)
            } else Icon(if (entry.matchesSaved(saved?.chapterId)) Icons.Default.Book else Icons.Default.ChevronRight, "Open chapter", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
    }

    if (!source.metadataOnly) {
        SideEffect { onHeroUnderBarsChanged(false) }
        AppChromeTakeoverEffect()
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                PageTitleBar(title.title, subtitle = source.displayName,
                    leading = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back to providers") } })
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                LazyColumn(
                    state = detailListState,
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 920.dp).fillMaxSize(),
                    contentPadding = PaddingValues(start = device.pagePadding, end = device.pagePadding, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item("chapter-controls") { chapterHeader() }
                    if (!loading && error == null && chapters.isNotEmpty() && sorted.isEmpty()) {
                        item("no-match") { Text("No matching chapters", style = MaterialTheme.typography.bodyMedium) }
                    }
                    items(sorted, key = { it.id }) { entry -> chapterRow(entry) }
                }
            }
        }
        return
    }
    val heroThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.roundToPx() }
    val overDetailHero = detailListState.firstVisibleItemIndex == 0 && detailListState.firstVisibleItemScrollOffset < heroThreshold
    SideEffect { onHeroUnderBarsChanged(overDetailHero) }
    val iconTint = if (overDetailHero) Color.White else MaterialTheme.colorScheme.onSurface
    Scaffold(modifier = Modifier.fillMaxSize().glassAtmosphere(), containerColor = Color.Transparent,
        topBar = { ScrollAwareTopBar { PageTitleBar("", modifier = if (overDetailHero) Modifier.chromeFade(true) else Modifier.browseHeaderGlass(null), leading = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back", tint = iconTint) } }, trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (source.metadataOnly) IconButton(onClick = {
                    val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, "${title.title}\nhttps://anilist.co/manga/${title.id}")
                    }
                    runCatching { detailContext.startActivity(android.content.Intent.createChooser(share, title.title)) }
                }) { Icon(Icons.Default.Share, "Share title", tint = iconTint) }
                if (details.officialLinks.isNotEmpty()) Box {
                    IconButton(onClick = { linksMenu = true }) {
                        Icon(Icons.Default.MoreVert, "Official links", tint = iconTint)
                    }
                    DropdownMenu(expanded = linksMenu, onDismissRequest = { linksMenu = false }) {
                        details.officialLinks.forEach { link ->
                            DropdownMenuItem(text = { Text(link.label) },
                                trailingIcon = { Icon(Icons.Default.OpenInNew, null) },
                                onClick = {
                                    linksMenu = false
                                    runCatching { uriHandler.openUri(link.url) }.onFailure { linkError = true }
                                })
                        }
                    }
                }
            }
        }) } }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (!LocalAppDeviceProfile.current.isTv) DetailAmbient(details.catalogueArtworkCandidates(hero = true, portrait = !device.isTablet && !device.isExpanded && !device.isTv).firstOrNull(), MaterialTheme.colorScheme.primary, Modifier.matchParentSize(), MangaNetwork.catalogueImageLoader(detailContext))
            val railInset = LocalAppChromeStartInset.current
            val wideDetails = !device.isTv && maxWidth - railInset >= 900.dp
            val hero: @Composable () -> Unit = {
                MangaDetailHero(details, source, padding.calculateTopPadding(), compactPane = wideDetails)
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { if (onTrack != null) onTrack() else onBookmark(saved?.bookmarked != true) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), colors = cinematicSecondaryButtonColors(), border = cinematicSecondaryButtonBorder(), shape = CircleShape) {
                        Icon(if (accountEntry != null || saved?.bookmarked == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text(accountEntry?.let { mangaStatusLabel(it.status) } ?: if (saved?.bookmarked == true) "In My List" else "My List", maxLines = 1)
                    }
                    Button(onClick = { if (source.metadataOnly) { tab = MangaDetailTab.PROVIDERS } else first?.let { onChapter(it, chapters) } }, enabled = source.metadataOnly || first != null, modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = CircleShape, colors = cinematicPrimaryButtonColors()) {
                        Icon(Icons.Default.Book, null, Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text(if (source.metadataOnly) "Read Now" else if (resume != null) "Continue" else "Read Now", maxLines = 1)
                    }
                }
                if (accountEntry != null) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    val total = details.knownChapterCount
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("Chapters ${accountEntry.progress}" + (total?.let { " of $it" } ?: ""), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); if (accountEntry.score > 0) Text("${accountEntry.score}/10", color = MaterialTheme.colorScheme.primary) }
                    if (total != null && total > 0) LinearProgressIndicator(progress = { (accountEntry.progress.toFloat() / total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                }
                if (saved != null && saved.chapterId != null) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val progress = if (saved.pageCount > 0) ((saved.page + 1f) / saved.pageCount).coerceIn(0f, 1f) else 0f
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(saved.readLabel(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium); Text("${(progress * 100).toInt()}%", color = MaterialTheme.colorScheme.primary) }
                    if (saved.pageCount > 0) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (if (source.metadataOnly) listOf(MangaDetailTab.OVERVIEW, MangaDetailTab.PROVIDERS, MangaDetailTab.RELATED) else listOf(MangaDetailTab.OVERVIEW, MangaDetailTab.CHAPTERS)).forEach { entry -> OutlinedButton(onClick = { tab = entry }, modifier = Modifier.weight(1f).heightIn(min = 46.dp), shape = CircleShape, colors = if (tab == entry) ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) else cinematicSecondaryButtonColors(), border = if (tab == entry) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else cinematicSecondaryButtonBorder(), contentPadding = PaddingValues(horizontal = 6.dp)) { Text(entry.label, maxLines = 1) } } }
            }
            val overview: @Composable () -> Unit = {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (error != null && !source.metadataOnly) CopyProviderDiagnostics(source.id)
                    MangaDetailStats(details, chapters.size)
                    if (details.genres.isNotEmpty()) GenreRow(details.genres.distinct())
                    if (details.unrated) Text("This provider has not supplied a content rating for this title.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Description(cleanMangaDescription(details.description), heading = "Details")
                    if (source.metadataOnly) MangaAnimeAdaptations(title)
                    val extraMetadata = listOf("Authors" to details.authors.joinToString(", "), "Alternative titles" to details.alternativeTitles.joinToString(" · ")).filter { it.second.isNotBlank() }
                    if (extraMetadata.isNotEmpty()) Column(Modifier.fillMaxWidth().glassCard(RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        extraMetadata.forEach { (name, value) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(.4f)); Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(.6f)) }
                        }
                    }

                }
            }
            LazyColumn(state = detailListState,
                modifier = Modifier.align(Alignment.TopCenter)
                    .then(if (railInset > 0.dp) Modifier else if (wideDetails) Modifier.widthIn(max = 1280.dp) else if (device.isTablet) Modifier.widthIn(max = 920.dp) else Modifier)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = railInset, bottom = maxOf(padding.calculateBottomPadding(), bottomInset + AppChromeListBottomGap)),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (wideDetails) {
                    // One vertical scroll owner; both panels can grow without nested vertical lists.
                    item("wide-details") {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(.42f), verticalArrangement = Arrangement.spacedBy(10.dp)) { hero() }
                            Column(Modifier.weight(.58f).padding(top = padding.calculateTopPadding() + 16.dp)) {
                                when (tab) {
                                    MangaDetailTab.OVERVIEW -> overview()
                                    MangaDetailTab.PROVIDERS -> MangaTitleProviders(title, onProvider)
                                    MangaDetailTab.RELATED -> MangaRelatedTitles(title, onRelated)
                                    MangaDetailTab.CHAPTERS -> overview()
                                }
                            }
                        }
                    }
                } else {
                    item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { hero() } }
                    if (tab == MangaDetailTab.OVERVIEW) item("details") { overview() }
                    if (source.metadataOnly && tab == MangaDetailTab.PROVIDERS) item("title-providers") { MangaTitleProviders(title, onProvider) }
                    else if (tab == MangaDetailTab.RELATED && source.metadataOnly) item { MangaRelatedTitles(title, onRelated) }
                }
            }
        }
    }
}

private data class PreparedReaderChapter(val chapter: String, val at: Long, val pages: List<MangaPage>)

@Composable
@OptIn(ExperimentalFoundationApi::class, ExperimentalPageCurlApi::class)
private fun MangaReader(title: MangaTitle, chapter: MangaChapter, source: MangaSource, store: MangaReadingStore, chapters: List<MangaChapter>, onBack: () -> Unit, onFinished: () -> Unit, onReaderBottomSpace: (androidx.compose.ui.unit.Dp) -> Unit, onChapter: (MangaChapter) -> Unit, previousChapter: (() -> Unit)? = null, nextChapter: (() -> Unit)? = null, upcomingChapter: MangaChapter? = null, startAtEnd: Boolean = false) {
    val offlineStore = LocalMangaOffline.current
    // At most one next-chapter manifest, held only for this reader/title. No bitmap prefetch.
    var prepared by remember(title.identity(), source) { mutableStateOf<PreparedReaderChapter?>(null) }
    var pages by remember(chapter.id) { mutableStateOf<List<MangaPage>>(emptyList()) }
    var loading by remember(chapter.id) { mutableStateOf(true) }
    var error by remember(chapter.id) { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val readerContext = LocalContext.current
    val readerPrefs = remember(readerContext) { readerContext.getSharedPreferences("manga_reader_options", android.content.Context.MODE_PRIVATE) }
    var mode by rememberSaveable { mutableStateOf(runCatching { ReadingMode.valueOf(readerPrefs.getString("mode", "").orEmpty()) }.getOrDefault(if (title.kind == MangaKind.MANHWA || title.kind == MangaKind.MANHUA) ReadingMode.WEBTOON else ReadingMode.RTL)) }
    LaunchedEffect(mode) { readerPrefs.edit().putString("mode", mode.name).apply() }
    var modeMenu by remember { mutableStateOf(false) }
    var chapterMenu by remember { mutableStateOf(false) }
    var controls by rememberSaveable { mutableStateOf(true) }
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("manga_reader_options", android.content.Context.MODE_PRIVATE) }
    var background by rememberSaveable { mutableStateOf(runCatching { ReaderBackground.valueOf(prefs.getString("background", "THEME").orEmpty()) }.getOrDefault(ReaderBackground.THEME)) }
    var ambient by rememberSaveable { mutableStateOf(prefs.getBoolean("ambient", false)) }
    var fullscreen by rememberSaveable { mutableStateOf(prefs.getBoolean("fullscreen", false)) }
    var awake by rememberSaveable { mutableStateOf(prefs.getBoolean("awake", true)) }
    var magnify by remember { mutableStateOf(false) }
    var brightness by rememberSaveable { mutableFloatStateOf(prefs.getFloat("brightness", -1f)) }
    var ambientStrength by rememberSaveable { mutableFloatStateOf(prefs.getFloat("ambient_strength", .55f).coerceIn(.15f, .85f)) }
    var pageMenu by remember { mutableStateOf(false) }
    var translatingPage by remember(chapter.id) { mutableStateOf<MangaPage?>(null) }
    val translationAvailable = remember(context) { com.anilili.data.translation.DeviceTranslation.available(context) }
    val options = remember(prefs) { ReaderPreferences(prefs) }
    val lowMemoryReader = remember(context) { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.let { it.isLowRamDevice || it.memoryClass < 192 } ?: true }
    val artwork = remember(chapter.id, pages) { ReaderArtworkRegistry() }
    val pageCache = remember(chapter.id, pages) { ReaderBitmapCache(if (lowMemoryReader) 40 * 1024 * 1024 else 80 * 1024 * 1024) }
    DisposableEffect(pageCache) { onDispose { pageCache.clear() } }
    val zoomGate = remember(chapter.id, mode, options.layout, options.transition) { ReaderZoomGate() }
    LaunchedEffect(options) { snapshotFlow { options.snapshot() }.collect { options.save() } }
    var bookmarked by remember(title.id, chapter.id) { mutableStateOf(store.isChapterBookmarked(title, chapter.id)) }
    val toggleBookmark = { bookmarked = !bookmarked; store.bookmarkChapter(title, chapter.id, bookmarked) }
    val activity = context.findActivity()
    val fold by produceState<android.graphics.Rect?>(null, activity, options.layout) {
        value = null
        if (activity != null && options.layout == ReaderLayout.BOOK) {
            try {
                WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                    value = info.displayFeatures.filterIsInstance<FoldingFeature>()
                        .firstOrNull { it.orientation == FoldingFeature.Orientation.VERTICAL }
                        ?.bounds?.let { android.graphics.Rect(it) }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { value = null }
        }
    }
    var readerWindowX by remember { mutableFloatStateOf(0f) }
    DisposableEffect(activity, options.secureScreen) {
        val window = activity?.window
        val wasSecure = window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_SECURE) != 0
        if (options.secureScreen) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (options.secureScreen && !wasSecure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    DisposableEffect(activity, options.rotation) {
        val previous = activity?.requestedOrientation
        options.rotation.orientation?.let { activity?.requestedOrientation = it }
        onDispose { if (previous != null) activity?.requestedOrientation = previous }
    }
    LaunchedEffect(brightness, ambientStrength) {
        prefs.edit().putFloat("brightness", brightness).putFloat("ambient_strength", ambientStrength).apply()
    }
    val haptic = LocalHapticFeedback.current
    val pageBackground = when (background) { ReaderBackground.THEME -> MaterialTheme.colorScheme.background; ReaderBackground.LIGHT -> Color.White; ReaderBackground.DARK -> Color(0xFF17171C); ReaderBackground.BLACK -> Color.Black }
    val chromeInk = when (background) { ReaderBackground.LIGHT -> Color(0xFF20212A); ReaderBackground.DARK, ReaderBackground.BLACK -> Color.White; else -> MaterialTheme.colorScheme.onSurface }
    val openJournal = com.anilili.ui.journal.LocalOpenJournal.current
    val floatingJournalEnabled by com.anilili.data.journal.JournalStore.floatingEnabled.collectAsState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var measuredPanelHeight by remember { mutableStateOf(0.dp) }
    val reserve = if (!loading && error == null && pages.isNotEmpty()) {
        (if (controls) measuredPanelHeight.takeIf { it > 0.dp } ?: 120.dp else 0.dp) + 8.dp
    } else 8.dp
    SideEffect { onReaderBottomSpace(reserve) }
    val lightReaderChrome = pageBackground.luminance() > .5f
    LaunchedEffect(background, ambient, fullscreen, awake) {
        prefs.edit().putString("background", background.name).putBoolean("ambient", ambient).putBoolean("fullscreen", fullscreen).putBoolean("awake", awake).apply()
    }
    MangaReaderWindow(fullscreen, awake, brightness, background == ReaderBackground.LIGHT || (background == ReaderBackground.THEME && MaterialTheme.colorScheme.background.luminance() > .5f))
    BackHandler(!controls || magnify) { magnify = false; controls = true }
    var pageBookmarks by remember(title.id, chapter.id) { mutableStateOf(store.pageBookmarks(title, chapter.id)) }
    var bookmarksMenu by remember { mutableStateOf(false) }
    var bookmarkActions by remember { mutableStateOf(false) }
    var appearanceActions by remember { mutableStateOf(false) }
    var position by remember(chapter.id) { mutableIntStateOf(store.saved(title)?.takeIf { chapter.matchesSaved(it.chapterId) }?.page ?: 0) }
    var initialPositionApplied by remember(chapter.id) { mutableStateOf(false) }
    suspend fun loadPages(entry: MangaChapter): List<MangaPage> {
        val local = offlineStore?.let { localStore -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { localStore.pages(offlineChapterKey(entry)) } }.orEmpty()
        return if (local.isNotEmpty()) local else if (source is DownloadedMangaSource)
            error("Downloaded files missing. Re-download the chapter.") else source.pages(entry.id)
    }
    LaunchedEffect(chapter.id, retry) {
        loading = true; error = null
        val cached = prepared?.takeIf { retry == 0 && it.chapter == chapter.id && android.os.SystemClock.elapsedRealtime() - it.at in 0..60_000L }
        prepared = null
        resultOf { cached?.pages ?: loadPages(chapter) }.onSuccess {
            pages = it
            if (it.isNotEmpty()) {
                position = if (startAtEnd && !initialPositionApplied) it.lastIndex else position.coerceIn(0, it.lastIndex)
                initialPositionApplied = true
            }
        }.onFailure { error = healthError(it) }
        loading = false
    }
    val nearEnd = !loading && pages.isNotEmpty() && position >= (pages.size * 0.75f).toInt()
    LaunchedEffect(chapter.id, upcomingChapter?.id, nearEnd) {
        if (nearEnd && upcomingChapter != null) {
            val target = upcomingChapter
            val manifest = resultOf { kotlinx.coroutines.withTimeoutOrNull(12_000L) { loadPages(target) } }.getOrNull()
            if (!manifest.isNullOrEmpty() && manifest.size <= 500)
                prepared = PreparedReaderChapter(target.id, android.os.SystemClock.elapsedRealtime(), manifest)
        }
    }
    // Only report actual reading while the reader is visible. The session owner prevents
    // an old chapter's cleanup from clearing a newly opened chapter's presence.
    val presenceSession = remember(title.identity(), chapter.id) { java.util.UUID.randomUUID().toString() }
    val richPresenceEnabled by com.anilili.data.settings.SettingsStore.discordRichPresence.collectAsState()
    val discordConnected by com.anilili.data.discord.DiscordAuthManager.loggedIn.collectAsState()
    val presenceCatalogue = remember(title, store) {
        if (title.sourceId == MangaDiscoverySource.ID) title else store.linkedCatalogue(title)
    }
    val readerLifecycle = (activity as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    LaunchedEffect(presenceSession, readerLifecycle, richPresenceEnabled, discordConnected, loading, error, pages.size) {
        if (readerLifecycle == null || !richPresenceEnabled || !discordConnected || loading || error != null || pages.isEmpty()) return@LaunchedEffect
        readerLifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            try {
                snapshotFlow { position.coerceIn(0, pages.lastIndex) }.distinctUntilChanged().collect { page ->
                    com.anilili.data.discord.DiscordPresence.reading(
                        session = presenceSession, title = presenceCatalogue?.title ?: title.title,
                        chapterNumber = chapter.chapterNumber, chapterTitle = chapter.label(),
                        page = page + 1, totalPages = pages.size,
                        cover = presenceCatalogue?.coverUrl?.takeIf { it.startsWith("https://") },
                        anilistId = presenceCatalogue?.id?.toIntOrNull() ?: 0,
                    )
                }
            } finally {
                com.anilili.data.discord.DiscordPresence.stopReading(presenceSession)
            }
        }
    }
    translatingPage?.let { target -> MangaPageTranslationDialog(target, onDismiss = { translatingPage = null }) }
    if (chapterMenu) MangaChapterPicker(chapters, chapter, store, title, onDismiss = { chapterMenu = false }, onSelect = { chapterMenu = false; onChapter(it) })
    if (modeMenu) MangaReaderSettings(mode, background, ambient, fullscreen, magnify, awake, brightness, ambientStrength, options,
        onMode = { mode = it; magnify = false }, onBackground = { background = it }, onAmbient = { ambient = it },
        onFullscreen = { fullscreen = it; if (it) controls = false }, onMagnify = { magnify = it; controls = true },
        onAwake = { awake = it }, onBrightness = { brightness = it }, onAmbientStrength = { ambientStrength = it },
        onDismiss = { modeMenu = false })
    val barsPadding = if (fullscreen && !controls) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    CompositionLocalProvider(LocalContentColor provides chromeInk) {
    Column(Modifier.fillMaxSize().background(pageBackground).then(barsPadding)) {
        AnimatedVisibility(visible = controls || loading || error != null) {
            Row(Modifier.fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = 1000.dp).fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .then(if (lightReaderChrome) Modifier.glassCard(RoundedCornerShape(24.dp), Color.White)
                    else Modifier.playerLiquidGlass(RoundedCornerShape(24.dp), PlayerLiquidGlassTone.DOCK))
                .padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                Column(Modifier.weight(1f)) {
                    Text(title.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = chromeInk)
                    Text(chapter.label(), style = MaterialTheme.typography.labelMedium, color = chromeInk.copy(alpha = .75f))
                }
                // Only retain a toolbar entry point when the user explicitly disables the floating journal.
                if (!floatingJournalEnabled) IconButton(onClick = openJournal) { Icon(Icons.Default.Edit, "Open chapter journal", tint = chromeInk) }
                IconButton(onClick = { chapterMenu = true }) { Icon(Icons.Default.List, "Select chapter", tint = chromeInk) }
                IconButton(onClick = { fullscreen = !fullscreen; haptic.performHapticFeedback(HapticFeedbackType.LongPress); controls = !fullscreen; magnify = false }) { Icon(if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen, "Fullscreen", tint = chromeInk) }
                IconButton(onClick = { modeMenu = true }) { Icon(Icons.Default.Settings, "Reader settings", tint = chromeInk) }

            }
        }
        if (loading) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else if (error != null) Surface(color = MaterialTheme.colorScheme.surface) { Column(horizontalAlignment = Alignment.CenterHorizontally) { MangaError(error.orEmpty()) { retry++ }; CopyProviderDiagnostics(source.id) } }
        else if (pages.isEmpty()) Surface(color = MaterialTheme.colorScheme.surface) { Text("No pages available.", Modifier.padding(16.dp)) }
        else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { readerWindowX = it.positionInWindow().x }) {
            val book = options.layout == ReaderLayout.BOOK
            val widthPx = with(density) { maxWidth.toPx() }
            val paddingPx = with(density) { options.padding.dp.toPx() }
            val gapPx = with(density) { options.gap.dp.toPx() }
            val panes = readerBookPanes(widthPx, fold?.left?.toFloat()?.minus(readerWindowX), fold?.right?.toFloat()?.minus(readerWindowX), paddingPx, gapPx)
            val double = mode != ReadingMode.WEBTOON && when(options.layout) {
                ReaderLayout.SINGLE -> false
                ReaderLayout.DOUBLE -> true
                ReaderLayout.AUTO -> maxWidth >= 600.dp && maxWidth > maxHeight
                ReaderLayout.BOOK -> readerBookIsSpread(maxWidth.value, maxHeight.value, panes.hingeAware)
            }
            val groups = remember(pages.size, double, options.shift) { readerPageGroups(pages.size, double, options.shift) }
            val useCurl = options.transition == ReaderTransition.CURL && !magnify && mode in listOf(ReadingMode.RTL, ReadingMode.LTR)
            val useBookTurn = useCurl && double
            key(chapter.id, mode, double, options.shift, previousChapter != null, nextChapter != null, useCurl) {
            CompositionLocalProvider(LocalReaderBitmapCache provides pageCache, LocalReaderZoomGate provides zoomGate, LocalReaderArtwork provides artwork) {
            Column(Modifier.fillMaxSize()) {
            val scope = rememberCoroutineScope()
            val leading = if (previousChapter != null) 1 else 0
            val list = rememberLazyListState(initialFirstVisibleItemIndex = position.coerceIn(0, pages.lastIndex) + leading)
            val pager = rememberPagerState(initialPage = groups.indexOfFirst { position in it }.coerceAtLeast(0) + leading, pageCount = { groups.size + leading + if (nextChapter != null) 1 else 0 })
            val reverseCurl = mode == ReadingMode.RTL
            fun curlIndex(index: Int): Int = if (reverseCurl) pager.pageCount - 1 - index else index
            val initialCurlIndex = remember { curlIndex(groups.indexOfFirst { position in it }.coerceAtLeast(0) + leading) }
            val curlState = rememberPageCurlState(initialCurrent = initialCurlIndex)
            val bookState = remember { ReaderBookTurnState(groups.indexOfFirst { position in it }.coerceAtLeast(0) + leading, pager.pageCount) }
            fun settledGroup(): Int = when { useBookTurn -> bookState.current; useCurl -> curlIndex(curlState.current); else -> pager.settledPage }
            fun currentGroup(): Int = when { useBookTurn -> bookState.current; useCurl -> curlIndex(curlState.current); else -> pager.currentPage }
            fun pageMoving(): Boolean = when { useBookTurn -> bookState.moving; useCurl -> kotlin.math.abs(curlState.progress) > .001f; else -> pager.isScrollInProgress }
            // Decode adjacent spreads before they become visible. Match ReaderImage's fit size.
            LaunchedEffect(pageCache, settledGroup(), mode, double, lowMemoryReader) {
                if (mode != ReadingMode.WEBTOON) {
                    val center = settledGroup() - leading
                    val width = if (lowMemoryReader) 1600 else 2048
                    val height = if (lowMemoryReader) 3000 else 4096
                    for (group in listOf(center, center + 1, center - 1)) {
                        for (index in groups.getOrNull(group).orEmpty()) {
                            val page = pages.getOrNull(index) ?: continue
                            try {
                                if (page.decode != null) {
                                    val bitmap = pageCache.load(page, width, height)
                                    artwork.register(page, bitmap.width, bitmap.height, bitmap)
                                } else {
                                    val result = MangaNetwork.imageLoader(context).execute(ImageRequest.Builder(context)
                                        .data(page.imageUrl).headers(page.headers.toHeaders()).size(width, height).build()) as? coil.request.SuccessResult
                                    result?.drawable?.let { drawable ->
                                        artwork.register(page, drawable.intrinsicWidth, drawable.intrinsicHeight, (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap)
                                    }
                                }
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* visible page handles retry */ }
                        }
                    }
                }
            }
            var advancing by remember { mutableStateOf(false) }
            var lastPageRendered by remember { mutableStateOf(false) }
            val advance: () -> Unit = {
                if (!advancing && nextChapter != null) {
                    advancing = true
                    if (!options.incognito && lastPageRendered && (position == pages.lastIndex ||
                            (mode != ReadingMode.WEBTOON && pages.lastIndex in groups.lastOrNull().orEmpty() && settledGroup() - leading >= groups.lastIndex))) onFinished()
                    nextChapter.invoke()
                }
            }
            val retreat: () -> Unit = {
                if (!advancing && previousChapter != null) {
                    advancing = true
                    previousChapter.invoke()
                }
            }
            val currentAdvance by rememberUpdatedState(advance)
            val currentRetreat by rememberUpdatedState(retreat)
            LaunchedEffect(pager, mode, leading, nextChapter != null) {
                if (mode != ReadingMode.WEBTOON) {
                    snapshotFlow { settledGroup() }.distinctUntilChanged().collect { settled ->
                        if (leading == 1 && settled == 0) currentRetreat()
                        else if (nextChapter != null && settled == groups.size + leading) currentAdvance()
                    }
                }
            }
            LaunchedEffect(list, mode, nextChapter != null) {
                if (mode == ReadingMode.WEBTOON && nextChapter != null) {
                    var moved = false
                    snapshotFlow { list.isScrollInProgress to list.canScrollForward }.distinctUntilChanged().collect { (scrolling, forward) ->
                        if (scrolling) moved = true
                        if (moved && !scrolling && !forward && lastPageRendered) currentAdvance()
                    }
                }
            }
            LaunchedEffect(options.autoScroll, mode, list, controls) {
                if (options.autoScroll && mode == ReadingMode.WEBTOON && !controls) {
                    while (true) {
                        delay(32)
                        if (list.canScrollForward && !list.isScrollInProgress) list.scrollBy(2.5f)
                    }
                }
            }
            val jump: (Int) -> Unit = { target -> scope.launch {
                val index = target.coerceIn(0, pages.lastIndex)
                if (mode == ReadingMode.WEBTOON) list.scrollToItem(index + leading) else {
                    val group = groups.indexOfFirst { index in it }.coerceAtLeast(0) + leading
                    if (useBookTurn) {
                        bookState.goTo(group)
                    } else if (useCurl) {
                        val physical = curlIndex(group)
                        when (physical - curlState.current) {
                            1 -> curlState.next()
                            -1 -> curlState.prev()
                            else -> curlState.snapTo(physical)
                        }
                    } else if (options.animate && kotlin.math.abs(group - currentGroup()) == 1) pager.animateScrollToPage(group) else pager.scrollToPage(group)
                }
                position = index
            } }
            if (bookmarkActions) {
                MangaGlassDialog(onDismissRequest = { bookmarkActions = false }, title = { Text("Bookmarks") }, text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReaderBookmarkRow(Icons.Default.BookmarkBorder, if (position in pageBookmarks) "Remove page bookmark" else "Bookmark current page", onClick = {
                            val add = position !in pageBookmarks
                            store.bookmarkPage(title, chapter.id, position, add)
                            pageBookmarks = if (add) pageBookmarks + position else pageBookmarks - position
                            bookmarkActions = false
                        })
                        ReaderBookmarkRow(Icons.Default.MenuBook, if (bookmarked) "Remove chapter bookmark" else "Bookmark chapter") { toggleBookmark(); bookmarkActions = false }
                        ReaderBookmarkRow(Icons.Default.List, "View saved page bookmarks") { bookmarkActions = false; bookmarksMenu = true }
                    }
                }, confirmButton = { TextButton(onClick = { bookmarkActions = false }) { Text("Close") } })
            }
            if (appearanceActions) {
                MangaGlassDialog(onDismissRequest = { appearanceActions = false }, title = { Text("Reader appearance") }, text = {
                    Column {
                        ReaderBackground.entries.forEach { choice ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(selected = background == choice, onClick = { background = choice })
                                TextButton(onClick = { background = choice }) { Text(choice.label) }
                            }
                        }
                        if (options.ambientShortcut && Build.VERSION.SDK_INT >= 31) Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Ambient light", Modifier.weight(1f))
                            Switch(checked = ambient, onCheckedChange = { ambient = it })
                        }
                    }
                }, confirmButton = { TextButton(onClick = { appearanceActions = false }) { Text("Done") } })
            }
            if (bookmarksMenu) {
                MangaGlassDialog(onDismissRequest = { bookmarksMenu = false }, title = { Text("Page bookmarks") },
                    text = { LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (pageBookmarks.isEmpty()) item { Text("No bookmarked pages in this chapter.") }
                        items(pageBookmarks.sorted().filter { it in pages.indices }) { savedPage ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { jump(savedPage); bookmarksMenu = false }, modifier = Modifier.weight(1f)) { Text("Page " + (savedPage + 1)) }
                                IconButton(onClick = { store.bookmarkPage(title, chapter.id, savedPage, false); pageBookmarks = pageBookmarks - savedPage }) { Icon(Icons.Default.DeleteOutline, "Remove bookmark") }
                            }
                        }
                    } }, confirmButton = { TextButton(onClick = { bookmarksMenu = false }) { Text("Close") } })
            }
            if (pageMenu) {
                var pageInput by remember { mutableStateOf((position + 1).toString()) }
                MangaGlassDialog(onDismissRequest = { pageMenu = false }, title = { Text("Go to page") },
                    text = { OutlinedTextField(pageInput, { pageInput = it.filter(Char::isDigit).take(6) }, singleLine = true,
                        label = { Text("Page 1–" + pages.size) }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)) },
                    confirmButton = { TextButton(enabled = (pageInput.toIntOrNull() ?: 0) in 1..pages.size, onClick = { jump((pageInput.toIntOrNull() ?: 1) - 1); pageMenu = false }) { Text("Go") } },
                    dismissButton = { TextButton(onClick = { pageMenu = false; bookmarksMenu = true }) { Text("Bookmarks") } })
            }
            LaunchedEffect(list, pager, mode) {
                snapshotFlow { if (mode == ReadingMode.WEBTOON) list.firstVisibleItemIndex - leading else groups.getOrNull(settledGroup() - leading)?.firstOrNull() ?: -1 }.distinctUntilChanged().collect { index ->
                    if (index !in pages.indices) return@collect
                    // Preserve the exact page when an orientation or fold change regroups it.
                    val group = groups.getOrNull(settledGroup() - leading).orEmpty()
                    val resolved = if (mode != ReadingMode.WEBTOON && position in group) position else index
                    position = resolved; if (!options.incognito) store.progress(title, chapter.id, resolved, chapter.chapterNumber, pages.size)
                }
            }
            val turn: (Int) -> Unit = { direction ->
                if (mode == ReadingMode.WEBTOON) {
                    if (direction > 0 && position == pages.lastIndex) advance()
                    else if (direction < 0 && position == 0 && previousChapter != null) retreat()
                    else jump(position + direction)
                } else if (direction > 0 && currentGroup() - leading >= groups.lastIndex) advance()
                else if (direction < 0 && currentGroup() <= leading && previousChapter != null) retreat()
                else groups.getOrNull(currentGroup() - leading + direction)?.firstOrNull()?.let(jump)
            }
            val currentTurn by rememberUpdatedState(turn)
            val horizontalReverse = (mode == ReadingMode.RTL) xor (LocalLayoutDirection.current == LayoutDirection.Rtl)
            val instantTurn = if (mode != ReadingMode.WEBTOON && options.transition == ReaderTransition.INSTANT && !magnify && !zoomGate.zoomed) Modifier.readerInstantSwipe(mode == ReadingMode.VERTICAL, horizontalReverse) { currentTurn(it) } else Modifier
            DisposableEffect(options.volume, modeMenu, chapterMenu, pageMenu, bookmarksMenu, bookmarkActions, appearanceActions) {
                if (options.volume && !modeMenu && !chapterMenu && !pageMenu && !bookmarksMenu && !bookmarkActions && !appearanceActions) ReaderVolumeKeys.turn = { currentTurn(it) }
                onDispose { ReaderVolumeKeys.turn = null }
            }
            LaunchedEffect(options.autoHide, list, pager) {
                if (options.autoHide) snapshotFlow { if (mode == ReadingMode.WEBTOON) list.isScrollInProgress else pageMoving() }.collect { if (it) controls = false }
            }
            val tapPage: (Float, Float) -> Unit = { x, y ->
                val dir = readerTapDirection(x, y, options.zones, mode == ReadingMode.RTL, options.invertZones)
                if (dir == 0) controls = !controls else turn(dir)
            }
            var lensCenter by remember { mutableStateOf(Offset.Unspecified) }
            val lensModifier = if (magnify && Build.VERSION.SDK_INT >= 28) Modifier.magnifier(sourceCenter = { lensCenter }, zoom = if (Build.VERSION.SDK_INT >= 29) 2f else Float.NaN).pointerInput(magnify) {
                detectDragGesturesAfterLongPress(onDragStart = { lensCenter = it }, onDragEnd = { lensCenter = Offset.Unspecified }, onDragCancel = { lensCenter = Offset.Unspecified }) { change, _ -> lensCenter = change.position; change.consume() }
            } else Modifier
            Box(Modifier.weight(1f).fillMaxWidth().then(lensModifier).then(instantTurn).clipToBounds(), contentAlignment = Alignment.Center) {
                if (ambient && Build.VERSION.SDK_INT >= 31 && !(LocalAppDeviceProfile.current.isTablet && lowMemoryReader)) {
                    val current = pages.getOrNull(position)
                    if (current?.decode != null) {
                        ReaderAmbientBitmap(current, Modifier.fillMaxSize().blur(42.dp).graphicsLayer { alpha = ambientStrength })
                    } else if (current != null) {
                        val ambientRequest = remember(context, current) { ImageRequest.Builder(context).data(current.imageUrl).headers(current.headers.toHeaders()).size(160, 240).crossfade(250).build() }
                        AsyncImage(ambientRequest, null, imageLoader = MangaNetwork.imageLoader(context), modifier = Modifier.fillMaxSize().blur(42.dp), contentScale = ContentScale.Crop, alpha = ambientStrength)
                    }
                }
                val pageModifier = Modifier.padding(horizontal = options.padding.dp)
                if (mode == ReadingMode.WEBTOON) LazyColumn(Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth().then(pageModifier).then(if (ambient) Modifier.padding(horizontal = 12.dp) else Modifier), state = list, verticalArrangement = Arrangement.spacedBy(options.gap.dp)) {
                    if (previousChapter != null) item(key = "previous-chapter") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = retreat) { Text("Previous chapter", color = chromeInk) }
                        }
                    }
                    items(pages, key = { it.index }) { page -> ReaderImage(page, Modifier.fillMaxWidth(), fit = false, onTap = tapPage, magnifierActive = magnify, options = options, onLoaded = { if (page == pages.last()) lastPageRendered = true }) }
                    if (nextChapter != null) item(key = "next-chapter") {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("End of " + chapter.label(), color = chromeInk)
                            upcomingChapter?.let { Text("Next: " + it.label(), color = chromeInk) }
                            TextButton(onClick = advance) { Text("Next chapter") }
                        }
                    }
                } else {
                    val spread: @Composable (Int) -> Unit = { index ->
                        val raw = groups.getOrNull(index - leading)
                        if (leading == 1 && index == 0) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = retreat) { Text("Previous chapter", color = chromeInk) }
                            }
                        } else if (raw == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("End of " + chapter.label(), color = chromeInk)
                                    upcomingChapter?.let { Text("Next: " + it.label(), color = chromeInk) }
                                    TextButton(onClick = advance) { Text("Next chapter") }
                                }
                            }
                        } else {
                        val ordered = if ((mode == ReadingMode.RTL) xor options.reverseSpread) raw.reversed() else raw
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            val paired = ordered.size == 2
                            val spacing = if (book && paired) with(density) { panes.gapPx.toDp() } else options.gap.dp
                            Row(Modifier.fillMaxSize().then(pageModifier), horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
                                ordered.forEachIndexed { side, page ->
                                    val weight = if (book && paired) { if (side == 0) panes.leftWeight else panes.rightWeight } else 1f
                                    val alignment = if (!paired) Alignment.Center else if (side == 0) Alignment.CenterEnd else Alignment.CenterStart
                                    ReaderImage(pages[page], Modifier.weight(weight).fillMaxHeight(), fit = true, onTap = tapPage, magnifierActive = magnify, options = options, onLoaded = { if (page == pages.lastIndex && index == currentGroup()) lastPageRendered = true }, alignment = alignment, interactive = !useCurl || index == currentGroup())
                                }
                            }
                        }
                        }
                    }
                    val allowDrag = options.transition != ReaderTransition.INSTANT && !zoomGate.zoomed
                    if (mode == ReadingMode.VERTICAL) androidx.compose.foundation.pager.VerticalPager(state = pager, modifier = Modifier.fillMaxSize(), userScrollEnabled = allowDrag, pageContent = { spread(it) })
                    else if (useBookTurn) {
                        val rtl = mode == ReadingMode.RTL
                        val spacing = if (book) with(density) { panes.gapPx.toDp() } else options.gap.dp
                        val leftWeight = if (book) panes.leftWeight else 1f
                        val rightWeight = if (book) panes.rightWeight else 1f
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            ReaderBookTurn(
                                state = bookState, rtl = rtl, modifier = Modifier.fillMaxSize().then(pageModifier),
                                gap = spacing, leftWeight = leftWeight, rightWeight = rightWeight,
                                background = pageBackground, canTurn = !zoomGate.zoomed,
                                scale = options.scale,
                                filter = if (options.grayscale || options.invert || options.warm != 0f) options.matrix().values else null,
                                bitmapFor = { group, left ->
                                    val raw = groups.getOrNull(group - leading).orEmpty()
                                    val pageIndex = readerBookPage(raw, left, rtl, options.reverseSpread,
                                        cover = options.shift && group == leading)
                                    pageIndex?.let(pages::getOrNull)?.let(artwork::bitmap)
                                },
                                onEmptyTap = { controls = !controls },
                            ) { groupIndex, left ->
                                val raw = groups.getOrNull(groupIndex - leading)
                                val pageIndex = readerBookPage(raw.orEmpty(), left, rtl, options.reverseSpread,
                                    cover = options.shift && groupIndex == leading)
                                if (pageIndex != null) {
                                    ReaderImage(pages[pageIndex], Modifier.fillMaxSize(), fit = true,
                                        onTap = { x, y -> tapPage((if (left) x else 1f + x) / 2f, y) },
                                        magnifierActive = false, options = options, interactive = groupIndex == bookState.current && !bookState.moving,
                                        onLoaded = { if (pageIndex == pages.lastIndex && groupIndex == bookState.current) lastPageRendered = true },
                                        alignment = if (left) Alignment.CenterEnd else Alignment.CenterStart)
                                } else if (raw == null && left == !rtl) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        if (groupIndex < leading) TextButton(onClick = retreat) { Text("Previous chapter", color = chromeInk) }
                                        else TextButton(onClick = advance) { Text("Next chapter", color = chromeInk) }
                                    }
                                }
                            }
                        }
                    } else if (useCurl) {
                        val config = rememberPageCurlConfig(backPageColor = Color(0xFFF5F2ED),
                            backPageContentAlpha = .48f, shadowAlpha = .26f,
                            tapForwardEnabled = false, tapBackwardEnabled = false, tapCustomEnabled = false)
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            PageCurl(count = pager.pageCount, state = curlState, config = config, gestureEnabled = !zoomGate.zoomed,
                                artworkBounds = { physical, viewport ->
                                    val page = groups.getOrNull(curlIndex(physical) - leading)?.firstOrNull()?.let(pages::getOrNull)
                                    val dimensions = page?.let(artwork::size)
                                    if (dimensions == null) null else {
                                        val pad = paddingPx.coerceIn(0f, (viewport.width - 1f).coerceAtLeast(0f) / 2f)
                                        readerArtworkRect(dimensions, androidx.compose.ui.geometry.Size(viewport.width - 2f * pad, viewport.height), options.scale)
                                            .translate(Offset(pad, 0f))
                                    }
                                },
                                modifier = Modifier.fillMaxSize().clipToBounds()) { physical ->
                                Box(Modifier.fillMaxSize().background(pageBackground)) { spread(curlIndex(physical)) }
                            }
                        }
                    } else HorizontalPager(state = pager, reverseLayout = mode == ReadingMode.RTL, modifier = Modifier.fillMaxSize(), userScrollEnabled = allowDrag) { spread(it) }
                }
                if (options.pageNumber && !controls) Text("${position + 1} / ${pages.size}", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = .65f)).padding(horizontal = 9.dp, vertical = 3.dp))

            }
            AnimatedVisibility(visible = controls, modifier = Modifier.onSizeChanged { size ->
                measuredPanelHeight = with(density) { size.height.toDp() }
            }) {
                val ink = chromeInk
                val tabletReader = LocalAppDeviceProfile.current.isTablet
                Column(Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                    .widthIn(max = if (tabletReader) 1120.dp else 1000.dp).fillMaxWidth()
                    .padding(horizontal = if (double) 36.dp else 10.dp, vertical = if (LocalAppDeviceProfile.current.isTablet) 2.dp else 6.dp)
                    .then(if (lightReaderChrome) Modifier.glassCard(RoundedCornerShape(28.dp), Color.White)
                        else Modifier.playerLiquidGlass(RoundedCornerShape(28.dp), PlayerLiquidGlassTone.DOCK))
                    .padding(horizontal = 10.dp, vertical = 4.dp)) {
                    var scrub by remember { mutableStateOf<Long?>(null) }
                    CompositionLocalProvider(LocalContentColor provides ink) {
                        val seekControls: @Composable () -> Unit = {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { turn(if (mode == ReadingMode.RTL) 1 else -1) }, enabled = if (mode == ReadingMode.RTL) currentGroup() - leading < groups.lastIndex || nextChapter != null else if (mode == ReadingMode.WEBTOON) (position > 0 || previousChapter != null) else currentGroup() > leading || previousChapter != null) { Icon(Icons.Default.ChevronLeft, if (mode == ReadingMode.RTL) "Next page" else "Previous page") }
                            PlayerSeekBar(positionMs = position * 1000L, durationMs = pages.lastIndex * 1000L,
                                bufferedPositionMs = position * 1000L, onSeek = { jump((it / 1000f).roundToInt()) },
                                onScrubChange = { scrub = it }, modifier = Modifier.weight(1f), touchHeight = 28.dp, trackInk = chromeInk, accentOverride = MaterialTheme.colorScheme.primary, reversed = mode == ReadingMode.RTL)
                            IconButton(onClick = { turn(if (mode == ReadingMode.RTL) -1 else 1) }, enabled = if (mode == ReadingMode.RTL) currentGroup() > leading || previousChapter != null else if (mode == ReadingMode.WEBTOON) position < pages.lastIndex || nextChapter != null else currentGroup() - leading < groups.lastIndex || nextChapter != null) { Icon(Icons.Default.ChevronRight, if (mode == ReadingMode.RTL) "Previous page" else "Next page") }
                            TextButton(onClick = { pageMenu = true }) { Text("${(scrub?.let { (it / 1000f).roundToInt() } ?: position) + 1}/${pages.size}", color = ink) }
                        }
                        }
                        val toolControls: @Composable () -> Unit = {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = if (LocalAppDeviceProfile.current.isTablet) 0.dp else 4.dp)) {
                            val finishAvailable = nextChapter == null && !options.incognito && lastPageRendered && (position == pages.lastIndex || (mode != ReadingMode.WEBTOON && pages.lastIndex in groups.getOrNull(settledGroup() - leading).orEmpty()))
                            val showBookmark = options.pageBookmarkShortcut || options.bookmarkShortcut
                            val buttonCount = 4 + (if (translationAvailable) 1 else 0) + (if (options.chapterShortcut) 1 else 0) + (if (showBookmark) 1 else 0) + (if (options.magnifierShortcut && Build.VERSION.SDK_INT >= 28) 1 else 0) + (if (finishAvailable) 1 else 0)
                            val needsScroll = maxWidth < (buttonCount * 48).dp
                            Row(Modifier.fillMaxWidth().then(if (needsScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                                horizontalArrangement = if (needsScroll) Arrangement.spacedBy(4.dp) else Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically) {
                                ReaderGlassButton(Icons.Default.SkipPrevious, "Previous chapter", ink, enabled = previousChapter != null) { retreat() }
                                if (options.chapterShortcut) ReaderGlassButton(Icons.Default.List, "Chapters", ink) { chapterMenu = true }
                                ReaderGlassButton(Icons.Default.Tune, "Reader settings", ink) { modeMenu = true }
                                if (translationAvailable) ReaderGlassButton(Icons.Default.Translate, "Translate current page", ink) { translatingPage = pages.getOrNull(position) }
                                if (showBookmark) {
                                    ReaderGlassButton(if (bookmarked || position in pageBookmarks) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        "Bookmarks", ink, active = bookmarked || position in pageBookmarks) { bookmarkActions = true }
                                }
                                ReaderGlassButton(if (lightReaderChrome) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    "Reader appearance", ink) { appearanceActions = true }
                                if (options.magnifierShortcut && Build.VERSION.SDK_INT >= 28) ReaderGlassButton(Icons.Default.ZoomIn, "Magnifier", ink, active = magnify) { magnify = !magnify }
                                ReaderGlassButton(Icons.Default.SkipNext, "Next chapter", ink, enabled = nextChapter != null) {
                                    advance()
                                }
                                if (finishAvailable) ReaderGlassButton(Icons.Default.Check, "Mark chapter finished", ink) { onFinished() }
                            }
                        }
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            if (tabletReader && maxWidth >= 850.dp) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(.45f)) { seekControls() }
                                    Box(Modifier.weight(.55f)) { toolControls() }
                                }
                            } else {
                                Column(Modifier.fillMaxWidth()) { seekControls(); toolControls() }
                            }
                        }
                        if (magnify) Text("Touch and hold, then drag to magnify · swipe normally to read", color = ink.copy(alpha = .8f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp))
                    }
                }
            }
            }
            }
            }
        }
    }
    }
}

@Composable
private fun ReaderBookmarkRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow, contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Icon(Icons.Default.ChevronRight, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReaderGlassButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, ink: Color, enabled: Boolean = true, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = .22f) else ink.copy(alpha = .08f))
            .border(.5.dp, ink.copy(alpha = .14f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (enabled) ink else ink.copy(alpha = .32f), modifier = Modifier.size(23.dp))
        }
    }
}

@Composable
private fun MangaReaderWindow(fullscreen: Boolean, awake: Boolean, brightness: Float, light: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val oldLight = controller?.isAppearanceLightStatusBars
        val oldNavLight = controller?.isAppearanceLightNavigationBars
        val oldBrightness = window?.attributes?.screenBrightness
        val wasAwake = (window?.attributes?.flags?.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) ?: 0) != 0
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (window != null && oldBrightness != null) window.attributes = window.attributes.apply { screenBrightness = oldBrightness }
            if (oldLight != null) controller?.isAppearanceLightStatusBars = oldLight
            if (oldNavLight != null) controller?.isAppearanceLightNavigationBars = oldNavLight
            if (wasAwake) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    LaunchedEffect(activity, fullscreen, awake, brightness, light) {
        val window = activity?.window ?: return@LaunchedEffect
        window.attributes = window.attributes.apply { screenBrightness = brightness }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (fullscreen) controller.hide(WindowInsetsCompat.Type.systemBars()) else controller.show(WindowInsetsCompat.Type.systemBars())
        if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaReaderSettings(mode: ReadingMode, background: ReaderBackground, ambient: Boolean, fullscreen: Boolean, magnify: Boolean, awake: Boolean, brightness: Float, ambientStrength: Float, options: ReaderPreferences, onMode: (ReadingMode) -> Unit, onBackground: (ReaderBackground) -> Unit, onAmbient: (Boolean) -> Unit, onFullscreen: (Boolean) -> Unit, onMagnify: (Boolean) -> Unit, onAwake: (Boolean) -> Unit, onBrightness: (Float) -> Unit, onAmbientStrength: (Float) -> Unit, onDismiss: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(ReaderSettingsTab.GENERAL) }
    ReaderSettingsSurface(tab, { tab = it }, onDismiss) { wide ->
        if (!wide && tab != ReaderSettingsTab.GENERAL) TextButton(onClick = { tab = ReaderSettingsTab.GENERAL }) { Text("‹ Reader settings") }
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            when(tab) {
                ReaderSettingsTab.GENERAL -> {
                    ReaderSettingsGroup("Reading", Icons.Default.MenuBook) {
                        ReaderSettingChoice("Reading mode", ReadingMode.entries, mode, { it.label }, onMode)
                        if (mode != ReadingMode.WEBTOON) {
                            ReaderSettingChoice("Page layout", ReaderLayout.entries, options.layout, { it.label }) { options.layout = it }
                            val transitions = if (mode == ReadingMode.VERTICAL) ReaderTransition.entries.filter { it != ReaderTransition.CURL } else ReaderTransition.entries
                            ReaderSettingChoice("Page transition", transitions,
                                if (mode == ReadingMode.VERTICAL && options.transition == ReaderTransition.CURL) ReaderTransition.SLIDE else options.transition,
                                { it.label }) { options.transition = it }
                        }
                    }
                    ReaderSettingsGroup("Display", Icons.Default.CropFree) {
                        if (mode != ReadingMode.WEBTOON) ReaderSettingChoice("Image scaling", ReaderScale.entries, options.scale, { it.label }) { options.scale = it }
                        ReaderSettingChoice("Screen orientation", ReaderRotation.entries, options.rotation, { it.label }) { options.rotation = it }
                        ReaderSettingsLink("Appearance", "Background, filters and lighting") { tab = ReaderSettingsTab.FILTERS }
                    }
                    if (!wide) ReaderSettingsGroup("Advanced", Icons.Default.Tune) {
                        ReaderSettingsLink("Advanced settings", "Reading preferences and gestures") { tab = ReaderSettingsTab.PAGES }
                        ReaderSettingsLink("Toolbar", "Customize reader shortcuts") { tab = ReaderSettingsTab.TOOLBAR }
                    }
                }
                ReaderSettingsTab.PAGES -> {
                    ReaderToggle("Show page number", options.pageNumber) { options.pageNumber = it }
                    ReaderToggle("Keep screen awake", awake, onAwake)
                    ReaderToggle("Fullscreen", fullscreen, onFullscreen)
                    ReaderToggle("Hide controls when scrolling", options.autoHide) { options.autoHide = it }
                    ReaderToggle("Auto-scroll webtoon (hide controls to start)", options.autoScroll) { options.autoScroll = it }
                    ReaderToggle("Volume keys turn pages", options.volume) { options.volume = it }
                    ReaderToggle("Incognito · pause reading history", options.incognito) { options.incognito = it }
                    ReaderToggle("Protect reader screenshots", options.secureScreen) { options.secureScreen = it }
                    if (mode != ReadingMode.WEBTOON) {
                        ReaderToggle("Shift double pages", options.shift) { options.shift = it }
                        ReaderToggle("Reverse double pages", options.reverseSpread) { options.reverseSpread = it }
                        if (options.layout == ReaderLayout.BOOK) Text("Book mode adapts to a vertical fold or a wide screen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (options.transition == ReaderTransition.CURL && mode == ReadingMode.VERTICAL) Text("Page curl is available in right-to-left and left-to-right reading, in either screen orientation.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("Pinch or double-tap to zoom. Swipe normally at 1× to turn pages or scroll.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ReaderChoices("Tap zones", ReaderTapZones.entries, options.zones, { it.label }) { options.zones = it }
                    ReaderToggle("Invert tap zones", options.invertZones) { options.invertZones = it }
                    Text("Side padding · ${options.padding.roundToInt()} dp", style = MaterialTheme.typography.titleSmall)
                    Slider(options.padding, { options.padding = it }, valueRange = 0f..32f)
                    Text("Page gap · ${options.gap.roundToInt()} dp", style = MaterialTheme.typography.titleSmall)
                    Slider(options.gap, { options.gap = it }, valueRange = 0f..32f)
                }
                ReaderSettingsTab.FILTERS -> {
                    ReaderSettingChoice("Background", ReaderBackground.entries, background, { it.label }, onBackground)
                    ReaderToggle("Grayscale", options.grayscale) { options.grayscale = it }
                    ReaderToggle("Invert colours", options.invert) { options.invert = it }
                    Text("Warm reading filter", style = MaterialTheme.typography.titleSmall)
                    Slider(options.warm, { options.warm = it })
                    ReaderToggle("Custom brightness", brightness >= 0f) { onBrightness(if (it) .5f else -1f) }
                    if (brightness >= 0f) Slider(brightness, onBrightness, valueRange = .05f..1f)
                    if (Build.VERSION.SDK_INT >= 31) {
                        ReaderToggle("Ambient lighting", ambient, onAmbient)
                        if (ambient) Slider(ambientStrength, onAmbientStrength, valueRange = .15f..0.85f)
                    }
                }
                ReaderSettingsTab.TOOLBAR -> {
                    ReaderToggle("Chapter list", options.chapterShortcut) { options.chapterShortcut = it }
                    if (Build.VERSION.SDK_INT >= 31) ReaderToggle("Ambient shortcut", options.ambientShortcut) { options.ambientShortcut = it }
                    if (Build.VERSION.SDK_INT >= 28) {
                        ReaderToggle("Magnifier shortcut", options.magnifierShortcut) { options.magnifierShortcut = it }
                        ReaderToggle("Enable magnifier", magnify, onMagnify)
                    }
                    ReaderToggle("Chapter bookmark", options.bookmarkShortcut) { options.bookmarkShortcut = it }
                    ReaderToggle("Page bookmark", options.pageBookmarkShortcut) { options.pageBookmarkShortcut = it }
                }
            }
        }
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSurface(tab: ReaderSettingsTab, onTab: (ReaderSettingsTab) -> Unit, onDismiss: () -> Unit, content: @Composable (Boolean) -> Unit) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = configuration.screenWidthDp >= 680
    val colors = MaterialTheme.colorScheme
    if (wide) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(Modifier.widthIn(max = 980.dp).fillMaxWidth(.94f).fillMaxHeight(.90f),
                color = colors.surface, contentColor = colors.onSurface, shape = RoundedCornerShape(28.dp)) {
                Column(Modifier.padding(20.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Reader settings", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close reader settings") }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Row(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Column(Modifier.width(180.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(ReaderSettingsTab.GENERAL to "Reading", ReaderSettingsTab.FILTERS to "Appearance",
                                ReaderSettingsTab.PAGES to "Advanced", ReaderSettingsTab.TOOLBAR to "Toolbar").forEach { (choice, label) ->
                                Surface(onClick = { onTab(choice) }, shape = RoundedCornerShape(16.dp),
                                    color = if (tab == choice) colors.primaryContainer else colors.surface,
                                    contentColor = if (tab == choice) colors.onPrimaryContainer else colors.onSurface) {
                                    Text(label, Modifier.fillMaxWidth().padding(14.dp), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                        key(tab) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { content(true) } }
                    }
                }
            }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surface, contentColor = colors.onSurface, tonalElevation = 0.dp,
            shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Reader settings", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close reader settings") }
                }
                key(tab) { Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 18.dp)) { content(false) } }
            }
        }
    }
}

@Composable
private fun ReaderSettingsGroup(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(.5.dp, colors.outlineVariant)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                Text(label, style = MaterialTheme.typography.titleSmall, color = colors.primary)
            }
            content()
        }
    }
}

@Composable
private fun ReaderSettingsLink(label: String, summary: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun <T> ReaderSettingChoice(label: String, choices: List<T>, selected: T, name: (T) -> String, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        ReaderSettingsLink(label, name(selected)) { open = true }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.heightIn(max = 360.dp)) {
            choices.forEach { option ->
                DropdownMenuItem(text = { Text(name(option)) }, onClick = { open = false; change(option) },
                    trailingIcon = { if (selected == option) Icon(Icons.Default.Check, "Selected") })
            }
        }
    }
}

@Composable
private fun ReaderToggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = change)
    }
}

@Composable
private fun readerChoiceColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ReaderChoices(label: String, choices: List<T>, selected: T, name: (T) -> String, change: (T) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { choice -> FilterChip(selected = choice == selected, onClick = { change(choice) }, label = { Text(name(choice)) }, shape = CircleShape, colors = readerChoiceColors()) }
    }
}

/** All reading modes share zoom arbitration without blocking ordinary scrolling. */
@Composable
private fun ReaderImage(page: MangaPage, modifier: Modifier, fit: Boolean, onTap: (Float, Float) -> Unit, magnifierActive: Boolean, options: ReaderPreferences, onLoaded: () -> Unit, alignment: Alignment = Alignment.Center, interactive: Boolean = true) {
    var zoom by remember(page) { mutableFloatStateOf(1f) }
    var pan by remember(page) { mutableStateOf(Offset.Zero) }
    var measured by remember(page) { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    val zoomScope = rememberCoroutineScope()
    var zoomAnimation by remember(page) { mutableStateOf<Job?>(null) }
    var zoomAnimationTarget by remember(page) { mutableStateOf<Float?>(null) }
    val tap by rememberUpdatedState(onTap)
    val loaded by rememberUpdatedState(onLoaded)
    var imageReady by remember(page) { mutableStateOf(false) }
    LaunchedEffect(imageReady, interactive) { if (imageReady && interactive) loaded() }
    val context = LocalContext.current
    val gate = LocalReaderZoomGate.current
    val artwork = if (fit) LocalReaderArtwork.current else null
    fun cancelZoomAnimation() {
        zoomAnimation?.cancel()
        zoomAnimation = null
        zoomAnimationTarget = null
        gate?.update(page, zoom > 1.001f)
    }
    LaunchedEffect(page, magnifierActive, interactive) {
        if (magnifierActive || !interactive) {
            cancelZoomAnimation()
            zoom = 1f
            pan = Offset.Zero
            gate?.update(page, false)
        }
    }
    DisposableEffect(page, gate, interactive, magnifierActive) {
        onDispose {
            zoomAnimation?.cancel()
            zoomAnimation = null
            zoomAnimationTarget = null
            if (interactive) gate?.update(page, false)
        }
    }
    fun applyZoom(next: Float, focus: Offset, drag: Offset, startZoom: Float = zoom, startPan: Offset = pan) {
        val target = next.coerceIn(1f, 4f)
        pan = Offset(
            readerZoomAxis(startPan.x, startZoom, target, focus.x, measured.width.toFloat(), drag.x),
            readerZoomAxis(startPan.y, startZoom, target, focus.y, measured.height.toFloat(), drag.y),
        )
        zoom = target
        gate?.update(page, zoomAnimationTarget != null || target > 1.001f)
    }
    fun animateDoubleTap(focus: Offset) {
        val target = readerDoubleTapZoomTarget(zoom, zoomAnimationTarget)
        cancelZoomAnimation()
        val startZoom = zoom
        val startPan = pan
        zoomAnimationTarget = target
        // Prevent page turns throughout both zoom-in and zoom-out, including the first frame.
        gate?.update(page, true)
        zoomAnimation = zoomScope.launch {
            // Use the same starting transform for every frame, avoiding accumulated pan drift
            // when zooming against the page edges. Compose handles the device's motion scale.
            animate(startZoom, target, animationSpec = tween(240, easing = FastOutSlowInEasing)) { value, _ ->
                applyZoom(value, focus, Offset.Zero, startZoom, startPan)
            }
            zoomAnimationTarget = null
            applyZoom(target, focus, Offset.Zero, startZoom, startPan)
            zoomAnimation = null
        }
    }
    // A page at its natural scale must not consume a one-finger swipe: Compose's parent
    // pager or LazyColumn owns that gesture. Pinches and zoomed panning remain local.
    val transforms = if (!magnifierActive && interactive) Modifier.pointerInput(page, gate) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var captured = false
            var accumulated = Offset.Zero
            do {
                val event = awaitPointerEvent()
                if (event.changes.any { it.isConsumed && it.position != it.previousPosition }) break
                val count = event.changes.count { it.pressed }
                if (count == 0) break
                if (readerOwnsTransform(count, zoom, zoomAnimationTarget != null)) {
                    val drag = event.calculatePan()
                    accumulated += drag
                    if (count >= 2 || captured || accumulated.getDistance() > viewConfiguration.touchSlop) {
                        captured = true
                        if (zoomAnimationTarget != null) cancelZoomAnimation()
                        val focus = event.calculateCentroid(useCurrent = false)
                        if (focus != Offset.Unspecified) applyZoom(zoom * event.calculateZoom(), focus, drag)
                        event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    } else Modifier
    val imageModifier = modifier.onSizeChanged { size ->
        val interrupted = zoomAnimationTarget != null && measured != size
        if (interrupted) cancelZoomAnimation()
        measured = size
        if (interrupted) applyZoom(zoom, Offset(size.width / 2f, size.height / 2f), Offset.Zero)
    }.clipToBounds().then(transforms)
        .then(if (interactive) Modifier.pointerInput(page, gate, magnifierActive) {
            detectTapGestures(
                onDoubleTap = if (magnifierActive) null else ({ point -> animateDoubleTap(point) }),
                onTap = { point -> tap(point.x / measured.width.coerceAtLeast(1), point.y / measured.height.coerceAtLeast(1)) },
            )
        } else Modifier)
        .drawWithContent {
            val dimensions = artwork?.size(page)
            val horizontal = when (alignment) { Alignment.CenterEnd -> 1f; Alignment.CenterStart -> 0f; else -> .5f }
            val bounds = if (fit && zoom <= 1.001f && imageReady && dimensions != null) readerArtworkRect(dimensions, size, options.scale, horizontal) else null
            if (bounds != null) {
                clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
                    // Crop only actual artwork, with filter layer applied in the same geometry.
                    if (!options.grayscale && !options.invert && options.warm == 0f) this@drawWithContent.drawContent() else {
                        val filterPaint = Paint().apply { colorFilter = ColorFilter.colorMatrix(options.matrix()) }
                        drawContext.canvas.saveLayer(bounds, filterPaint)
                        try { this@drawWithContent.drawContent() } finally { drawContext.canvas.restore() }
                    }
                }
            } else if (!options.grayscale && !options.invert && options.warm == 0f) drawContent() else {
                val paint = Paint().apply { colorFilter = ColorFilter.colorMatrix(options.matrix()) }
                drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
                try { drawContent() } finally { drawContext.canvas.restore() }
            }
        }
    val contentModifier = (if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
        .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y }
    Box(imageModifier, contentAlignment = Alignment.Center) {
        if (page.decode != null) {
            val lowMemory = remember(context) { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.let { it.isLowRamDevice || it.memoryClass < 192 } ?: true }
            EnginePageBitmap(page, contentModifier, if (fit) options.scale.scale else ContentScale.FillWidth,
                if (fit) { if (lowMemory) 1600 else 2048 } else { if (lowMemory) 2048 else 3072 },
                if (fit) { if (lowMemory) 3000 else 4096 } else { if (lowMemory) 4096 else 8192 }, { imageReady = true }, alignment, interactive, recordArtwork = fit)
        } else {
            var retry by remember(page.imageUrl) { mutableIntStateOf(0) }
            val lowMemory = remember(context) { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.let { it.isLowRamDevice || it.memoryClass < 192 } ?: true }
            val request = remember(context, page, retry, fit, lowMemory) {
                ImageRequest.Builder(context).data(page.imageUrl).headers(page.headers.toHeaders())
                    .size(if (lowMemory) 1600 else 2048, if (fit) { if (lowMemory) 3000 else 4096 } else 8192)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request, imageLoader = MangaNetwork.imageLoader(context),
                onSuccess = { success ->
                    success.result.drawable.let { drawable -> artwork?.register(page, drawable.intrinsicWidth, drawable.intrinsicHeight, (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap) }
                    imageReady = true
                }, contentDescription = "Page ${page.index + 1}",
                modifier = contentModifier, contentScale = if (fit) options.scale.scale else ContentScale.FillWidth, alignment = alignment,
                loading = { Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } },
                error = { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { Button(onClick = { retry++ }, enabled = interactive) { Text("Retry page") } } },
            )
        }
    }
}

/** Decoded pixels stay within the engine path; never hand a remote URL to Coil. */
@Composable
private fun EnginePageBitmap(page: MangaPage, modifier: Modifier, scale: ContentScale,
    width: Int, height: Int, onLoaded: () -> Unit = {}, alignment: Alignment = Alignment.Center, interactive: Boolean = true, recordArtwork: Boolean = false) {
    var retry by remember(page) { mutableIntStateOf(0) }
    val cache = LocalReaderBitmapCache.current
    val artwork = if (recordArtwork) LocalReaderArtwork.current else null
    var bitmap by remember(page, width, height, retry) { mutableStateOf(cache?.peek(page, width, height)) }
    var failed by remember(page, width, height, retry) { mutableStateOf(false) }
    val callback by rememberUpdatedState(onLoaded)
    val providerState = LocalMangaProviderState.current
    val reportContext = LocalContext.current
    LaunchedEffect(page, width, height, retry) {
        var decoded: android.graphics.Bitmap? = null
        var published = false
        try {
            decoded = cache?.load(page, width, height) ?: requireNotNull(page.decode).invoke(width, height)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            bitmap = decoded
            artwork?.register(page, decoded.width, decoded.height, decoded)
            published = true
            callback()
            kotlinx.coroutines.awaitCancellation()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { failed = true }
        finally {
            bitmap = null
            // Once presented, let Android release the bitmap when Compose/RenderThread drop it.
            // Recycling a rendered bitmap while a frame is in flight can crash hardware drawing.
            if (!published && cache == null) decoded?.recycle()
        }
    }
    val value = bitmap
    when {
        value != null -> Image(value.asImageBitmap(), "Page ${page.index + 1}", modifier = modifier, contentScale = scale, alignment = alignment)
        failed -> Box(modifier.heightIn(min = 100.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(onClick = { retry++ }, enabled = interactive) { Text("Retry page") }
                val id = page.sourceId
                val diagnostic = id?.let { providerState.diagnostics[it] }
                diagnostic?.let { Text(it.reason.replace('_', ' '), style = MaterialTheme.typography.labelSmall) }
                if (id != null) CopyProviderDiagnostics(id)
            }
        }
        else -> Box(modifier.heightIn(min = 100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

/** Hold the prior ambient image until its successor has actually decoded. */
@Composable
private fun ReaderAmbientBitmap(page: MangaPage, modifier: Modifier) {
    val cache = LocalReaderBitmapCache.current
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(page, cache) {
        try {
            bitmap = cache?.load(page, 160, 240) ?: requireNotNull(page.decode).invoke(160, 240)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { /* retain previous backdrop */ }
    }
    androidx.compose.animation.Crossfade(targetState = bitmap, modifier = modifier, animationSpec = tween(250), label = "reader ambient") { image ->
        if (image != null) Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun CopyProviderDiagnostics(id: String) {
    val context = LocalContext.current
    val state = LocalMangaProviderState.current
    if (id in state.sources) TextButton(onClick = { ProviderDiagnosticJournal.copy(context, state, id) }) { Text("Copy diagnostics") }
}

@Composable
private fun MangaError(message: String, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(message, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = retry) { Text("Try again") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MangaChapterPicker(chapters: List<MangaChapter>, current: MangaChapter, store: MangaReadingStore, title: MangaTitle, onDismiss: () -> Unit, onSelect: (MangaChapter) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var newest by rememberSaveable { mutableStateOf(true) }
    val groups = remember(chapters, query, newest) {
        val entries = if (newest) chapters else chapters.reversed()
        entries.filter { it.label().contains(query, true) || it.title.contains(query, true) }
            .groupBy { it.chapterNumber ?: "special:" + it.title.ifBlank { it.id } }.values.toList()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Chapters", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { newest = !newest }) { Text(if (newest) "Newest" else "Oldest") }
            }
            PageSearchField(query, { query = it }, "Find chapter", "Clear search")
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 440.dp)) {
                items(groups) { releases ->
                    val first = releases.first()
                    var expanded by remember(first.id) { mutableStateOf(releases.any { it.id == current.id }) }
                    val active = releases.any { it.id == current.id }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (active) glassSelectionColor() else Color.Transparent)
                        .clickable { if (releases.size == 1) onSelect(first) else expanded = !expanded }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(first.label(), style = MaterialTheme.typography.titleSmall)
                            Text(if (releases.size > 1) "${releases.size} releases" else first.scanlationGroups.joinToString(", ").ifBlank { first.language },
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (active) Icons.Default.CheckCircle else if (releases.size > 1) Icons.Default.ExpandMore else Icons.Default.ChevronRight, null)
                        if (releases.size == 1) {
                            var saved by remember(first.id) { mutableStateOf(store.isChapterBookmarked(title, first.id)) }
                            IconButton(onClick = { saved = !saved; store.bookmarkChapter(title, first.id, saved) }) { Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Bookmark chapter") }
                        }
                    }
                    if (expanded && releases.size > 1) releases.forEach { release ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp).clip(RoundedCornerShape(10.dp)).clickable { onSelect(release) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(release.scanlationGroups.joinToString(", ").ifBlank { "Release " + (releases.indexOf(release) + 1) }, style = MaterialTheme.typography.bodyMedium)
                                Text(java.util.Locale.forLanguageTag(release.language).getDisplayLanguage().ifBlank { release.language }, style = MaterialTheme.typography.labelSmall)
                            }
                            var saved by remember(release.id) { mutableStateOf(store.isChapterBookmarked(title, release.id)) }
                            IconButton(onClick = { saved = !saved; store.bookmarkChapter(title, release.id, saved) }) { Icon(if (saved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Bookmark chapter") }
                            if (release.id == current.id) Icon(Icons.Default.Check, "Current release", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                }
            }
        }
    }
}

private fun healthError(error: Throwable): String = "Could not load this source. Check your connection, retry, or select a different provider."
