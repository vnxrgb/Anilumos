package com.anilili.manga

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import java.lang.ref.WeakReference

/** The visible image rect, not the viewport, with deliberate scaling and crop preserved. */
internal fun readerArtworkUnclipped(source: Size, viewport: Size, scale: ReaderScale, horizontal: Float = .5f): Rect {
    if (source.width <= 0f || source.height <= 0f || viewport.width <= 0f || viewport.height <= 0f) return Rect.Zero
    val sx = viewport.width / source.width
    val sy = viewport.height / source.height
    val factor = when (scale) {
        ReaderScale.FIT -> minOf(sx, sy)
        ReaderScale.WIDTH -> sx
        ReaderScale.HEIGHT -> sy
        ReaderScale.ORIGINAL -> 1f
        ReaderScale.STRETCH -> 1f
    }
    val w = if (scale == ReaderScale.STRETCH) viewport.width else source.width * factor
    val h = if (scale == ReaderScale.STRETCH) viewport.height else source.height * factor
    val x = (viewport.width - w) * horizontal.coerceIn(0f, 1f)
    val y = (viewport.height - h) / 2f
    return Rect(x, y, x + w, y + h)
}

internal fun readerArtworkRect(source: Size, viewport: Size, scale: ReaderScale, horizontal: Float = .5f): Rect {
    val raw = readerArtworkUnclipped(source, viewport, scale, horizontal)
    return Rect(raw.left.coerceAtLeast(0f), raw.top.coerceAtLeast(0f),
        raw.right.coerceAtMost(viewport.width), raw.bottom.coerceAtMost(viewport.height))
}

internal class ReaderArtworkRegistry {
    private val sizes = mutableStateMapOf<MangaPage, Size>()
    private val bitmaps = mutableStateMapOf<MangaPage, WeakReference<Bitmap>>()
    fun register(page: MangaPage, width: Int, height: Int, bitmap: Bitmap? = null) {
        if (width > 0 && height > 0) sizes[page] = Size(width.toFloat(), height.toFloat())
        if (bitmap != null && bitmaps[page]?.get() !== bitmap) bitmaps[page] = WeakReference(bitmap)
    }
    fun size(page: MangaPage): Size? = sizes[page]
    fun bitmap(page: MangaPage): Bitmap? = bitmaps[page]?.get()?.takeUnless { it.isRecycled }
}
internal val LocalReaderArtwork = staticCompositionLocalOf<ReaderArtworkRegistry?> { null }
