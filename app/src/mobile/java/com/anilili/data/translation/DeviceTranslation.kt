package com.anilili.data.translation

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import com.anilili.data.device.readTelevisionSignals
import com.anilili.data.device.televisionSignal
import com.anilili.data.settings.FormFactorPreference
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine

/** One handheld-only worker; no page pixels or caption text are sent to a translation service. */
internal object DeviceTranslation {
    private val gate = Mutex()

    fun available(context: Context): Boolean {
        val config = context.applicationContext.resources.configuration
        val mode = config.uiMode and Configuration.UI_MODE_TYPE_MASK
        return Build.VERSION.SDK_INT >= 23 &&
            mode !in setOf(Configuration.UI_MODE_TYPE_CAR, Configuration.UI_MODE_TYPE_APPLIANCE, Configuration.UI_MODE_TYPE_WATCH) &&
            televisionSignal(mode, config.screenWidthDp, readTelevisionSignals(context), FormFactorPreference.AUTOMATIC) == null
    }

    private fun initialize(context: Context) {
        check(available(context)) { "Translation is only available on supported handheld devices." }
        // Standard ML Kit provider initializes the context once.
    }

    // A native Task may keep reading its bitmap after cancellation. Wait for completion before
    // closing the recognizer/translator or allowing the owner to release the image.
    private suspend fun <T> Task<T>.finish(): T = withContext(NonCancellable) {
        suspendCoroutine { continuation ->
            addOnCompleteListener(java.util.concurrent.Executor { it.run() }) { task ->
                if (task.isSuccessful) continuation.resume(task.result)
                else continuation.resumeWithException(task.exception ?: IllegalStateException("Translation task cancelled"))
            }
        }
    }

    /** Bundled language identification is offline; unsupported or uncertain sources stay manual. */
    suspend fun identifySource(context: Context, texts: List<String>): String? = withContext(Dispatchers.IO) {
        initialize(context)
        val sample = texts.asSequence().filter { it.any(Char::isLetter) }.take(80)
            .joinToString(" ").take(6000)
        if (sample.isBlank()) return@withContext null
        val client = com.google.mlkit.nl.languageid.LanguageIdentification.getClient(
            com.google.mlkit.nl.languageid.LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(.65f).build()
        )
        try {
            val language = client.identifyLanguage(sample).finish()
            currentCoroutineContext().ensureActive()
            translationSourceHint(language)
        } finally { client.close() }
    }

    suspend fun translate(context: Context, texts: List<String>, from: String, to: String,
        allowMobileData: Boolean = false,
        onStage: (String) -> Unit = {},
        onProgress: (Int, Int) -> Unit = { _, _ -> }): List<String> = withContext(Dispatchers.IO) {
        validateTranslationInput(texts)
        initialize(context)
        val actualFrom = if (from == "auto") identifySource(context, texts) ?: error("Source language unclear") else from
        val source = TranslateLanguage.fromLanguageTag(actualFrom) ?: error("Unsupported source language")
        val target = TranslateLanguage.fromLanguageTag(to) ?: error("Unsupported target language")
        if (source == target || texts.isEmpty()) return@withContext texts
        gate.withLock {
            val client = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build())
            try {
                withContext(Dispatchers.Main.immediate) { onStage("Preparing language models") }
                // Already installed models need no network. Do not wait indefinitely for Wi-Fi.
                val manager = RemoteModelManager.getInstance()
                var missing = false
                for (language in listOf(source, target).distinct().filter { it != TranslateLanguage.ENGLISH }) {
                    if (!manager.isModelDownloaded(TranslateRemoteModel.Builder(language).build()).finish()) missing = true
                }
                if (missing && !allowMobileData) {
                    val network = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    val wifi = runCatching { network?.getNetworkCapabilities(network.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }.getOrNull()
                    if (wifi == false) error("Wi-Fi required for language models")
                }
                val conditions = DownloadConditions.Builder().apply { if (!allowMobileData) requireWifi() }.build()
                client.downloadModelIfNeeded(conditions).finish()
                currentCoroutineContext().ensureActive()
                withContext(Dispatchers.Main.immediate) { onStage("Translating") }
                var characters = 0L
                val translated = ArrayList<String>(texts.size)
                withContext(Dispatchers.Main.immediate) { onProgress(0, texts.size) }
                for ((index, value) in texts.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val result = client.translate(value).finish()
                    currentCoroutineContext().ensureActive()
                    require(result.length <= 32_768 && Charsets.UTF_8.newEncoder().canEncode(result))
                    characters += result.length
                    require(characters <= 2_000_000)
                    translated += result
                    withContext(Dispatchers.Main.immediate) { onProgress(index + 1, texts.size) }
                }
                translated
            } finally { client.close() }
        }
    }

    suspend fun recognize(context: Context, bitmap: Bitmap, language: String): List<TranslationRegion> = withContext(Dispatchers.IO) {
        initialize(context)
        require(bitmap.width > 0 && bitmap.height > 0 && bitmap.width.toLong() * bitmap.height <= 12_000_000L)
        if (language == "auto") {
            // Try scripts sequentially, not concurrently; keep only one bounded result.
            val candidates = listOf("ja", "ko", "zh", "hi", "en")
            var best = emptyList<TranslationRegion>()
            for (candidate in candidates) {
                currentCoroutineContext().ensureActive()
                val regions = try { recognize(context, bitmap, candidate) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { android.util.Log.w("AniLumosTranslation", "OCR script $candidate failed: ${error.javaClass.simpleName}"); continue }
                val detected = detectTranslationScript(regions.joinToString(" ") { it.original })
                if (regions.isNotEmpty() && detected == candidate) return@withContext regions
                if (regions.sumOf { it.original.length } > best.sumOf { it.original.length }) best = regions
            }
            return@withContext best
        }
        gate.withLock {
            val recognizer = when (language) {
                "ja" -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
                "zh" -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                "ko" -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
                "hi", "mr" -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
                else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            }
            try {
                val software = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: error("Unsupported page image")
                val result = try { recognizer.process(InputImage.fromBitmap(software, 0)).finish() }
                    finally { if (software !== bitmap) software.recycle() }
                currentCoroutineContext().ensureActive()
                result.textBlocks.take(200).mapNotNull { block ->
                    val bounds = block.boundingBox ?: return@mapNotNull null
                    val text = block.text.trim().take(16_384)
                    if (text.isEmpty() || bounds.width() <= 0 || bounds.height() <= 0) return@mapNotNull null
                    TranslationRegion(text,
                        (bounds.left.toFloat() / bitmap.width).coerceIn(0f, 1f),
                        (bounds.top.toFloat() / bitmap.height).coerceIn(0f, 1f),
                        (bounds.right.toFloat() / bitmap.width).coerceIn(0f, 1f),
                        (bounds.bottom.toFloat() / bitmap.height).coerceIn(0f, 1f))
                }
            } finally { recognizer.close() }
        }
    }
}
