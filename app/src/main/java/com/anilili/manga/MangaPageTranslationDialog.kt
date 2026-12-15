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
import com.anilili.data.profiles.Profiles
import com.anilili.data.translation.*
import com.anilili.ui.components.TranslationAttribution
import com.anilili.ui.components.TranslationLanguageChoice
import kotlinx.coroutines.*

/** Explicit current-page operation. Reuses the reviewed decoder or existing local image loader. */
@Composable
internal fun MangaPageTranslationDialog(page: MangaPage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val profile = remember { Profiles.activeId.value }
    val activeProfile by Profiles.activeId.collectAsState()
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf("ja") }
    var to by remember { mutableStateOf("en") }
    var image by remember(page) { mutableStateOf<Bitmap?>(null) }
    var results by remember(page) { mutableStateOf<List<TranslatedRegion>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(activeProfile) { if (activeProfile != profile) onDismiss() }
    DisposableEffect(page) { onDispose { job?.cancel() } }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Translate page") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Recognize text on the current page and translate it on this device. First use may download language models over Wi-Fi. The original artwork remains unchanged.")
                TranslationLanguageChoice("Page language", from, ocrLanguages, !busy) { from = it; results = emptyList() }
                TranslationLanguageChoice("Translate to", to, translationLanguages, !busy) { to = it; results = emptyList() }
                Button(enabled = !busy, onClick = {
                    busy = true; notice = null; results = emptyList()
                    job = scope.launch {
                        var owned: Bitmap? = null
                        try {
                            val bitmap = image ?: withContext(Dispatchers.IO) {
                                val decoded = page.decode?.invoke(1600, 3000) ?: run {
                                    val request = ImageRequest.Builder(context).data(page.imageUrl)
                                        .allowHardware(false).size(1600, 3000).build()
                                    val result = MangaNetwork.imageLoader(context).execute(request) as? SuccessResult
                                        ?: error("Page image unavailable")
                                    (result.drawable as? BitmapDrawable)?.bitmap?.copy(Bitmap.Config.ARGB_8888, false)
                                        ?: error("Unsupported page image")
                                }
                                owned = decoded
                                decoded
                            }
                            val regions = DeviceTranslation.recognize(context, bitmap, from)
                            check(regions.isNotEmpty()) { "No text detected" }
                            val translated = DeviceTranslation.translate(context, regions.map { it.original }, from, to)
                            ensureActive(); check(profile == Profiles.activeId.value)
                            image = bitmap; owned = null
                            results = regions.zip(translated).map { (region, text) -> TranslatedRegion(region, text) }
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: Exception) { notice = if (error.message == "No text detected") "No text detected on this page. Try the correct script." else "Could not translate the page. Check the page, selected language and Wi-Fi model download." }
                        finally {
                            // Only unpublished images are recycled; the preview holds its own displayed reference.
                            owned?.recycle(); busy = false
                        }
                    }
                }) { Text("Translate with Google") }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    TextButton(onClick = { job?.cancel() }) { Text("Cancel") }
                }
                notice?.let { Text(it) }
                val preview = image
                if (preview != null && results.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Show translated overlay", Modifier.weight(1f))
                        Switch(showOverlay, onCheckedChange = { showOverlay = it })
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().height(380.dp)) {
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
                    TranslationAttribution()
                    Text("Recognized text and translation", style = MaterialTheme.typography.titleSmall)
                    results.forEach { entry ->
                        Text(entry.region.original, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(entry.translated)
                    }
                    Text("Automatic translation may be inaccurate. Google disclaims warranties relating to accuracy, reliability, merchantability, fitness for purpose and noninfringement.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }, confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } })
}
