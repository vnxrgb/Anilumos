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
    java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.ENGLISH).ifBlank { code }

internal fun validateTranslationInput(texts: List<String>) {
    require(texts.size <= 3000 && texts.sumOf { it.length.toLong() } <= 250_000 &&
        texts.all { it.length <= 16_384 && Charsets.UTF_8.newEncoder().canEncode(it) })
}
