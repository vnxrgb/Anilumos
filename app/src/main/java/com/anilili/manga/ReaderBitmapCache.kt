package com.anilili.manga

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Chapter-scoped, byte-bounded decoded bitmap cache. Never recycle a displayed bitmap. */
internal class ReaderBitmapCache(maxBytes: Int) {
    private data class Key(val page: MangaPage, val width: Int, val height: Int)
    private val cache = object : LruCache<Key, Bitmap>(maxBytes) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val decodeLock = Mutex()
    fun peek(page: MangaPage, width: Int, height: Int): Bitmap? =
        cache.get(Key(page, width, height))?.takeUnless { it.isRecycled }
    suspend fun load(page: MangaPage, width: Int, height: Int): Bitmap = decodeLock.withLock {
        peek(page, width, height)?.let { return@withLock it }
        val value = withContext(Dispatchers.IO) { requireNotNull(page.decode).invoke(width, height) }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        cache.put(Key(page, width, height), value)
        value
    }
    fun clear() = cache.evictAll()
}
internal val LocalReaderBitmapCache = staticCompositionLocalOf<ReaderBitmapCache?> { null }

internal class ReaderZoomGate {
    private val pages = mutableStateMapOf<MangaPage, Boolean>()
    val zoomed: Boolean get() = pages.isNotEmpty()
    fun update(page: MangaPage, value: Boolean) {
        if (value) pages[page] = true else pages.remove(page)
    }
}
internal val LocalReaderZoomGate = staticCompositionLocalOf<ReaderZoomGate?> { null }
