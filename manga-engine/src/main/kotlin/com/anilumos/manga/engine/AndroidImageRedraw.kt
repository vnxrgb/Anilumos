package com.anilumos.manga.engine

import android.graphics.Bitmap as AndroidBitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect as AndroidRect
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.bitmap.Rect
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/** Android adapter for the pinned parser's authorized image rendering callback.
 * Do not downsample before the callback: its rectangles are in source pixels. */
internal object AndroidImageRedraw {
    private const val MAX_PIXELS = 8_000_000L
    private const val MAX_BYTES = 16 * 1024 * 1024
    private val lock = Any()
    private val allocations = ThreadLocal<MutableList<AndroidBitmap>>()

    internal fun validateSize(width: Int, height: Int) {
        if (width !in 1..16384 || height !in 1..16384 || width.toLong() * height > MAX_PIXELS)
            throw IOException("Image transform exceeds pixel budget")
    }

    private class Adapter(val image: AndroidBitmap) : Bitmap {
        override val width get() = image.width
        override val height get() = image.height
        override fun drawBitmap(sourceBitmap: Bitmap, src: Rect, dst: Rect) {
            val source = (sourceBitmap as? Adapter)?.image ?: throw IOException("Unknown bitmap adapter")
            fun valid(rect: Rect, w: Int, h: Int) =
                rect.left >= 0 && rect.top >= 0 && rect.right <= w && rect.bottom <= h &&
                    rect.right > rect.left && rect.bottom > rect.top
            if (!valid(src, source.width, source.height) || !valid(dst, width, height))
                throw IOException("Image transform rectangle outside bitmap")
            Canvas(image).drawBitmap(source, AndroidRect(src.left, src.top, src.right, src.bottom),
                AndroidRect(dst.left, dst.top, dst.right, dst.bottom), null)
        }
    }

    fun create(width: Int, height: Int): Bitmap {
        validateSize(width, height)
        val owned = allocations.get() ?: throw IOException("No active image transform")
        if (owned.size >= 2) throw IOException("Image transform allocation limit")
        return Adapter(AndroidBitmap.createBitmap(width, height, AndroidBitmap.Config.ARGB_8888).also { owned.add(it) })
    }

    fun redraw(response: Response, transform: (Bitmap) -> Bitmap): Response = synchronized(lock) {
        response.use {
            val bytes = PageDelivery.readImage(response)
            val rendered = try { render(bytes, transform) } catch (e: Exception) {
                val format = listOf("avif", "webp", "jpeg", "png", "gif").firstOrNull { PageDelivery.matchesImageHeader(bytes, it) } ?: "unknown"
                throw ProviderCompatibilityException("IMAGE_TRANSFORM", "IMAGE_DECODE",
                    imageFormat = format, imageBytes = bytes.size.toLong(), transform = "FAILED").also { it.initCause(e) }
            }
            response.newBuilder()
                .removeHeader("Content-Encoding").removeHeader("Transfer-Encoding")
                .header("Content-Type", "image/png").header("Content-Length", rendered.size.toString())
                .body(rendered.toResponseBody("image/png".toMediaType())).build()
        }
    }

    internal fun render(bytes: ByteArray, transform: (Bitmap) -> Bitmap): ByteArray = synchronized(lock) {
        if (bytes.isEmpty() || bytes.size > MAX_BYTES) throw IOException("Invalid transform image size")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        validateSize(bounds.outWidth, bounds.outHeight)
        val owned = mutableListOf<AndroidBitmap>()
        allocations.set(owned)
        try {
            val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
                inPreferredConfig = AndroidBitmap.Config.ARGB_8888
                inScaled = false
            }) ?: throw IOException("Image transform decode failed")
            owned.add(source)
            validateSize(source.width, source.height)
            val output = (transform(Adapter(source)) as? Adapter)?.image ?: throw IOException("Unknown transformed bitmap")
            if (output !in owned || output.width != source.width || output.height != source.height)
                throw IOException("Unexpected transformed bitmap dimensions")
            val data = ByteArrayOutputStream()
            val bounded = object : OutputStream() {
                override fun write(b: Int) {
                    if (data.size() >= MAX_BYTES) throw IOException("Transformed image exceeds byte budget")
                    data.write(b)
                }
                override fun write(b: ByteArray, off: Int, len: Int) {
                    if (len > MAX_BYTES - data.size()) throw IOException("Transformed image exceeds byte budget")
                    data.write(b, off, len)
                }
            }
            if (!output.compress(AndroidBitmap.CompressFormat.PNG, 100, bounded))
                throw IOException("Image transform encoding failed")
            data.toByteArray()
        } finally {
            allocations.remove()
            owned.forEach { if (!it.isRecycled) it.recycle() }
        }
    }
}
