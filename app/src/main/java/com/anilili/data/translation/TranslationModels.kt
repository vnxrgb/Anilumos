package com.anilili.data.translation

import android.graphics.Bitmap

internal data class TranslationRegion(
    val original: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

internal data class TranslatedRegion(val region: TranslationRegion, val translated: String)

internal val translationLanguages = listOf("en", "ja", "ko", "zh", "es", "fr", "de", "hi", "mr", "pt", "it", "ru", "ar", "id", "vi", "tr", "th", "uk", "bn")
internal val ocrLanguages = listOf("en", "ja", "ko", "zh", "hi", "mr", "es", "fr", "de", "pt", "it", "id", "vi", "tr")
internal fun translationLanguageName(code: String): String =
    if (code == "auto") "Auto detect" else java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { code }

internal fun validateTranslationInput(texts: List<String>) {
    require(texts.size <= 3000 && texts.sumOf { it.length.toLong() } <= 250_000 &&
        texts.all { it.length <= 16_384 && Charsets.UTF_8.newEncoder().canEncode(it) })
}

// Auto is a UI choice, never passed as a language tag to ML Kit.
internal fun translationSourceHint(language: String, label: String = ""): String? {
    val code = language.lowercase(java.util.Locale.ROOT).substringBefore('-').substringBefore('_')
    if (code in translationLanguages) return code
    val alternate = mapOf("ger" to "de", "fre" to "fr", "chi" to "zh", "dut" to "nl", "may" to "ms", "rum" to "ro")
    alternate[code]?.takeIf { it in translationLanguages }?.let { return it }
    if (code.length == 3) translationLanguages.firstOrNull {
        runCatching { java.util.Locale.forLanguageTag(it).getISO3Language().equals(code, ignoreCase = true) }.getOrDefault(false)
    }?.let { return it }
    val cleanLabel = label.substringBefore('(').substringBefore('·').trim()
    return translationLanguages.firstOrNull { translationLanguageName(it).equals(cleanLabel, ignoreCase = true) ||
        cleanLabel.startsWith(translationLanguageName(it) + " ", ignoreCase = true) }
}

internal fun detectTranslationScript(text: String): String? = when {
    text.any { it in '\u3040'..'\u30ff' } -> "ja"
    text.any { it in '\uac00'..'\ud7af' || it in '\u1100'..'\u11ff' } -> "ko"
    text.any { it in '\u4e00'..'\u9fff' } -> "zh"
    text.any { it in '\u0900'..'\u097f' } -> "hi"
    text.any { it in '\u0400'..'\u04ff' } -> "ru"
    text.any { it in '\u0600'..'\u06ff' } -> "ar"
    text.any { it in '\u0e00'..'\u0e7f' } -> "th"
    text.any { it in '\u0980'..'\u09ff' } -> "bn"
    else -> null
}

internal fun translationPrefs(context: android.content.Context) =
    context.getSharedPreferences("translation_options", android.content.Context.MODE_PRIVATE)

internal fun translationLanguagePreference(context: android.content.Context, key: String, fallback: String, allowed: List<String>): String =
    translationPrefs(context).getString(key, fallback)?.takeIf { it in allowed } ?: fallback

internal fun translationFailure(stage: String, error: Exception): String = when {
    error.message == "Wi-Fi required for language models" -> "Language models are not downloaded. Connect to Wi-Fi or allow mobile data, then retry."
    error.message == "No text detected" -> "No text detected. Choose the correct page language and retry on a page with readable text."
    error.message == "Page image unavailable" || error.message == "Unsupported page image" -> "Unable to read this page image. Reload the page and retry."
    error.message == "Subtitle is unavailable" -> "Unable to load this subtitle track. Try another track."
    error.message == "Choose a different target language" -> "Choose a different target language."
    error.message == "Source language unclear" -> "Source language could not be identified. Select the original language manually."
    stage == "Parsing subtitle track" -> "Could not parse subtitle timing or text. Choose another subtitle track."
    stage == "Preparing language models" -> "Language model download failed. Check your connection, available storage and mobile data setting, then retry."
    stage == "Recognizing page text" -> "Text recognition failed. Try selecting the page language manually."
    stage == "Translating" -> "Translation could not finish. Retry or choose another language."
    else -> "Could not prepare translation. Try again or choose a different source."
}

internal fun reportTranslationFailure(stage: String, error: Exception) {
    val type = error.javaClass.simpleName
    val code = runCatching { error.javaClass.getMethod("getErrorCode").invoke(error) as? Int }.getOrNull()
    android.util.Log.w("AniLumosTranslation", "$stage: $type code=$code")
    com.anilili.diagnostics.DiagnosticsLog.event("Translation stage=$stage error=$type code=$code")
}
