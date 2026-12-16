package com.anilili.data.translation

import android.content.Context
import android.graphics.Bitmap

/** Embedded devices do not package the handheld translation SDK. */
internal object DeviceTranslation {
    fun available(context: Context): Boolean = false
    suspend fun identifySource(context: Context, texts: List<String>): String? = null
    suspend fun translate(context: Context, texts: List<String>, from: String, to: String,
        allowMobileData: Boolean = false,
        onStage: (String) -> Unit = {},
        onProgress: (Int, Int) -> Unit = { _, _ -> }): List<String> = error("Translation is unavailable on TV")
    suspend fun recognize(context: Context, bitmap: Bitmap, language: String): List<TranslationRegion> =
        error("OCR is unavailable on TV")
}
