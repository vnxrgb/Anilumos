package com.anilili.manga

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.request.ImageRequest
import coil.request.SuccessResult
import okhttp3.Headers.Companion.toHeaders
import com.anilili.data.profiles.Profiles
import com.anilili.data.translation.*
import com.anilili.ui.components.TranslationAttribution
import com.anilili.ui.components.TranslationLanguageChoice
import com.anilili.ui.components.TranslationDialog
import com.anilili.ui.components.TranslationMobileData
import kotlinx.coroutines.*

/** Explicit current-page operation. Reuses the reviewed decoder or existing local image loader. */
@Composable
internal fun MangaPageTranslationDialog(page: MangaPage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val profile = remember { Profiles.activeId.value }
    val activeProfile by Profiles.activeId.collectAsState()
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { translationPrefs(context) }
    val sourceLanguages = listOf("auto") + ocrLanguages
    var from by remember { mutableStateOf(translationLanguagePreference(context, "manga_source", "auto", sourceLanguages)) }
    var to by remember { mutableStateOf(translationLanguagePreference(context, "manga_target", "en", translationLanguages)) }
    var mobileData by remember { mutableStateOf(prefs.getBoolean("mobile_data", false)) }
    var stage by remember { mutableStateOf("Loading page image") }
    var progress by remember { mutableStateOf(0 to 0) }
    var failed by remember { mutableStateOf(false) }
    var image by remember(page) { mutableStateOf<Bitmap?>(null) }
    var results by remember(page) { mutableStateOf<List<TranslatedRegion>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeProfile) { if (activeProfile != profile) onDismiss() }
    DisposableEffect(page) { onDispose { job?.cancel() } }
    TranslationDialog(title = "Translate page", onDismiss = onDismiss, maxDialogWidth = 1160.dp,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("On-device translation. Original artwork is preserved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val original: @Composable () -> Unit = {
                        TranslationLanguageChoice("Page language", from, sourceLanguages, !busy) { from = it; results = emptyList(); notice = null; failed = false; prefs.edit().putString("manga_source", it).apply() }
                    }
                    val destination: @Composable () -> Unit = {
                        TranslationLanguageChoice("Translate to", to, translationLanguages, !busy) { to = it; results = emptyList(); notice = null; failed = false; prefs.edit().putString("manga_target", it).apply() }
                    }
                    if (maxWidth >= 440.dp) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { original() }
                        Box(Modifier.weight(1f)) { destination() }
                    } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { original(); destination() }
                }
                TranslationMobileData(mobileData, !busy) { mobileData = it; prefs.edit().putBoolean("mobile_data", it).apply() }
                Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
                    busy = true; notice = null; results = emptyList(); failed = false; progress = 0 to 0; stage = "Loading page image"
                    job = scope.launch {
                        var owned: Bitmap? = null
                        try {
                            val bitmap = image ?: withContext(Dispatchers.IO) {
                                val decoded = page.decode?.invoke(1600, 3000) ?: run {
                                    val request = ImageRequest.Builder(context).data(page.imageUrl).headers(page.headers.toHeaders())
                                        .allowHardware(false).size(1600, 3000).build()
                                    val result = MangaNetwork.imageLoader(context).execute(request) as? SuccessResult
                                        ?: error("Page image unavailable")
                                    (result.drawable as? BitmapDrawable)?.bitmap?.copy(Bitmap.Config.ARGB_8888, false)
                                        ?: error("Unsupported page image")
                                }
                                owned = decoded
                                decoded
                            }
                            stage = "Recognizing page text"
                            val regions = DeviceTranslation.recognize(context, bitmap, from)
                            check(regions.isNotEmpty()) { "No text detected" }
                            val source = if (from == "auto") detectTranslationScript(regions.joinToString(" ") { it.original }) ?: "en" else from
                            check(source != to) { "Choose a different target language" }
                            val translated = DeviceTranslation.translate(context, regions.map { it.original }, source, to, allowMobileData = mobileData, onStage = { stage = it }) { done, total -> progress = done to total }
                            ensureActive(); check(profile == Profiles.activeId.value)
                            image = bitmap; owned = null
                            results = regions.zip(translated).map { (region, text) -> TranslatedRegion(region, text) }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: Exception) { reportTranslationFailure(stage, error); failed = true; notice = translationFailure(stage, error) }
                        finally {
                            // Only unpublished images are recycled; the preview holds its own displayed reference.
                            owned?.recycle(); busy = false
                        }
                    }
                }) { Text(if (failed) "Retry translation" else "Translate with Google") }
                if (busy) {
                    if (progress.second > 0) LinearProgressIndicator(progress = { progress.first.toFloat() / progress.second }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (progress.second == 0) stage else "${progress.first} / ${progress.second} text regions", color = MaterialTheme.colorScheme.onSurface)
                    TextButton(onClick = { job?.cancel() }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurface) }
                }
                notice?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
                val preview = image
                if (preview != null && results.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Show translated overlay", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Switch(showOverlay, onCheckedChange = { showOverlay = it })
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val wide = maxWidth >= 760.dp
                        val artwork: @Composable () -> Unit = {
                            BoxWithConstraints(Modifier.fillMaxWidth().height(if (wide) 560.dp else 420.dp)) {
                                val ratio = preview.width.toFloat() / preview.height.coerceAtLeast(1)
                                val width = minOf(maxWidth, maxHeight * ratio)
                                val height = width / ratio
                                Box(Modifier.align(Alignment.Center).size(width, height)) {
                                    Image(preview.asImageBitmap(), "Original page", Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                                    if (showOverlay) results.forEach { entry ->
                                        val r = entry.region
                                        val w = width * (r.right - r.left)
                                        val h = height * (r.bottom - r.top)
                                        if (w >= 8.dp && h >= 8.dp) Box(Modifier.offset(x = width * r.left, y = height * r.top).size(w, h)
                                            .background(Color.White.copy(alpha = .94f)), contentAlignment = Alignment.Center) {
                                            Text(entry.translated, fontSize = 9.sp, lineHeight = 10.sp, color = Color.Black,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, maxLines = (h.value / 10).toInt().coerceAtLeast(1))
                                        }
                                    }
                                }
                            }
                        }
                        val transcript: @Composable () -> Unit = {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Recognized text and translation", style = MaterialTheme.typography.titleSmall)
                                results.forEach { entry ->
                                    Text(entry.region.original, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(entry.translated)
                                }
                            }
                        }
                        if (wide) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) { artwork(); TranslationAttribution() }
                                Column(Modifier.weight(1f)) { transcript() }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { artwork(); TranslationAttribution(); transcript() }
                        }
                    }
                    Text("Automatic translation may be inaccurate. Google disclaims warranties relating to accuracy, reliability, merchantability, fitness for purpose and noninfringement.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirm = { TextButton(onClick = onDismiss) { Text("Close", color = MaterialTheme.colorScheme.onSurface) } })
}
