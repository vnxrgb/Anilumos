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
import com.anilili.ui.components.TranslationDialog
import com.anilili.ui.components.TranslationMobileData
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
    val prefs = remember(context) { translationPrefs(context) }
    val sourceLanguages = listOf("auto") + translationLanguages
    var from by remember { mutableStateOf(translationLanguagePreference(context, "subtitle_source", "auto", sourceLanguages)) }
    var target by remember { mutableStateOf(translationLanguagePreference(context, "subtitle_target", "es", translationLanguages)) }
    var mobileData by remember { mutableStateOf(prefs.getBoolean("mobile_data", false)) }
    var stage by remember { mutableStateOf("Loading subtitle track") }
    var failed by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    var notice by remember { mutableStateOf<String?>(null) }
    fun reset() { pending?.delete(); pending = null; notice = null; failed = false }
    LaunchedEffect(activeProfile, choices) { if (activeProfile != profile || selected != null && selected !in choices) onClose() }
    DisposableEffect(Unit) { onDispose { job?.cancel(); pending?.delete() } }
    TranslationDialog(title = "Translate subtitles", onDismiss = onClose,
        content = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("Choose a subtitle track and language. Translation stays on this device; original subtitles remain available.", color = MaterialTheme.colorScheme.onSurface)
                choices.forEach { track ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RadioButton(selected == track, onClick = { reset(); selected = track }, enabled = !busy)
                        TextButton(onClick = { reset(); selected = track }, enabled = !busy) { Text(track.label, color = MaterialTheme.colorScheme.onSurface) }
                    }
                }
                TranslationLanguageChoice("Original language", from, sourceLanguages, !busy) { reset(); from = it; prefs.edit().putString("subtitle_source", it).apply() }
                TranslationLanguageChoice("Translate to", target, translationLanguages, !busy) { reset(); target = it; prefs.edit().putString("subtitle_target", it).apply() }
                TranslationMobileData(mobileData, !busy) { mobileData = it; prefs.edit().putBoolean("mobile_data", it).apply() }
                Button(colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface), enabled = !busy && selected != null && from != target, onClick = {
                    val track = selected ?: return@Button
                    reset(); busy = true; progress = 0 to 0; stage = "Loading subtitle track"
                    job = scope.launch {
                        var file: File? = null
                        var keep = false
                        try {
                            val text = withContext(Dispatchers.IO) { loadSubtitleText(context, track) } ?: error("Subtitle is unavailable")
                            stage = "Parsing subtitle track"
                            val output = translateSubtitleText(text) { lines ->
                                val originalLanguage = if (from == "auto") translationSourceHint(track.language, track.label) ?: detectTranslationScript(lines.joinToString(" ")) ?: error("Source language unclear") else from
                                check(originalLanguage != target) { "Choose a different target language" }
                                DeviceTranslation.translate(context, lines, originalLanguage, target, allowMobileData = mobileData, onStage = { stage = it }) { done, total -> progress = done to total }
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
                        catch (error: Exception) { reportTranslationFailure(stage, error); failed = true; notice = translationFailure(stage, error) }
                        finally {
                            if (!keep) withContext(NonCancellable + Dispatchers.IO) { file?.delete() }
                            busy = false
                        }
                    }
                }) { Text(if (failed) "Retry translation" else "Translate with Google", color = MaterialTheme.colorScheme.surface) }
                if (busy) {
                    if (progress.second > 0) LinearProgressIndicator(progress = { progress.first.toFloat() / progress.second }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(if (progress.second == 0) stage else "${progress.first} / ${progress.second} unique lines", color = MaterialTheme.colorScheme.onSurface)
                    TextButton(onClick = { job?.cancel() }) { Text("Cancel translation", color = MaterialTheme.colorScheme.onSurface) }
                }
                notice?.let { Text(it, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) }
                pending?.let {
                    TranslationAttribution()
                    Text("Automatic translation may be inaccurate. Google disclaims warranties relating to accuracy, reliability, merchantability, fitness for purpose and noninfringement.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirm = {
            TextButton(enabled = !busy && pending != null, onClick = {
                val file = pending ?: return@TextButton
                if (profile != Profiles.activeId.value || selected !in currentChoices) return@TextButton
                pending = null
                onAttach(AttachedSubtitle(SubtitleItem(Uri.fromFile(file).toString(), "Google Translate · " + translationLanguageName(target), target, MimeTypes.APPLICATION_SUBRIP)))
                onClose()
            }) { Text("Use translated captions", color = if (!busy && pending != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = .38f)) }
        }, dismiss = { TextButton(onClick = onClose) { Text("Close", color = MaterialTheme.colorScheme.onSurface) } })
}
