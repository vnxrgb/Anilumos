package com.anilili.ui.watch

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.MimeTypes
import com.anilili.data.model.SubtitleItem
import com.anilili.data.profiles.Profiles
import com.anilili.data.translation.*
import com.anilili.playback.*
import com.anilili.ui.components.TranslationAttribution
import com.anilili.ui.components.TranslationLanguageChoice
import java.io.File
import kotlinx.coroutines.*

internal fun canTranslateSubtitle(track: SubtitleItem): Boolean =
    subtitleMimeTypeFor(track.url, track.mimeType) in setOf(MimeTypes.APPLICATION_SUBRIP, MimeTypes.TEXT_VTT)

@Composable
internal fun SubtitleTranslationDialog(subtitles: List<SubtitleItem>, onAttach: (AttachedSubtitle) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val profile = remember { Profiles.activeId.value }
    val activeProfile by Profiles.activeId.collectAsState()
    val choices = subtitles.filter(::canTranslateSubtitle).distinctBy { it.url }
    val currentChoices by rememberUpdatedState(choices)
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(choices.firstOrNull()) }
    var from by remember { mutableStateOf("en") }
    var target by remember { mutableStateOf("es") }
    var pending by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var notice by remember { mutableStateOf<String?>(null) }
    fun reset() { pending?.delete(); pending = null; notice = null }
    LaunchedEffect(activeProfile, choices) { if (activeProfile != profile || selected != null && selected !in choices) onClose() }
    DisposableEffect(Unit) { onDispose { job?.cancel(); pending?.delete() } }
    AlertDialog(onDismissRequest = { onClose() }, title = { Text("Translate subtitles") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Select an SRT or WebVTT track and its original language. First use may download language models over Wi-Fi. Caption text is translated on this device; originals stay available.")
                choices.forEach { track ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RadioButton(selected == track, onClick = { reset(); selected = track }, enabled = !busy)
                        TextButton(onClick = { reset(); selected = track }, enabled = !busy) { Text(track.label) }
                    }
                }
                TranslationLanguageChoice("Original language", from, translationLanguages, !busy) { reset(); from = it }
                TranslationLanguageChoice("Translate to", target, translationLanguages, !busy) { reset(); target = it }
                Button(enabled = !busy && selected != null && from != target, onClick = {
                    val track = selected ?: return@Button
                    reset(); busy = true; progress = 0 to 0
                    job = scope.launch {
                        var file: File? = null
                        var keep = false
                        try {
                            val text = withContext(Dispatchers.IO) { loadSubtitleText(context, track) } ?: error("Subtitle is unavailable")
                            val output = translateSubtitleText(text) { lines ->
                                DeviceTranslation.translate(context, lines, from, target) { done, total -> progress = done to total }
                            }
                            check(profile == Profiles.activeId.value && track in currentChoices)
                            withContext(Dispatchers.IO) {
                                file = context.subtitleCacheFile("translated.srt", MimeTypes.APPLICATION_SUBRIP)
                                requireNotNull(file).writeText(output, Charsets.UTF_8)
                            }
                            ensureActive()
                            check(profile == Profiles.activeId.value && track in currentChoices)
                            pending = file; keep = true
                            notice = "Translated track ready. Original captions are unchanged."
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { notice = "Translation could not finish. Check the track, language and Wi-Fi model download." }
                        finally {
                            if (!keep) withContext(NonCancellable + Dispatchers.IO) { file?.delete() }
                            busy = false
                        }
                    }
                }) { Text("Translate with Google") }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (progress.second == 0) "Preparing language models…" else "${progress.first} / ${progress.second} unique lines")
                    TextButton(onClick = { job?.cancel() }) { Text("Cancel translation") }
                }
                notice?.let { Text(it) }
                pending?.let {
                    TranslationAttribution()
                    Text("Automatic translation may be inaccurate. Google disclaims warranties relating to accuracy, reliability, merchantability, fitness for purpose and noninfringement.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && pending != null, onClick = {
                val file = pending ?: return@TextButton
                if (profile != Profiles.activeId.value || selected !in currentChoices) return@TextButton
                pending = null
                onAttach(AttachedSubtitle(SubtitleItem(Uri.fromFile(file).toString(), "Google Translate · " + translationLanguageName(target), target, MimeTypes.APPLICATION_SUBRIP)))
                onClose()
            }) { Text("Use translated captions") }
        }, dismissButton = { TextButton(onClick = onClose) { Text("Close") } })
}
