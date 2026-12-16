package com.anilili.manga

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint as NativePaint
import android.graphics.Path as NativePath
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

internal data class ReaderBookTexture(val image: Bitmap, val rect: Rect)
internal data class ReaderBookTextures(val front: ReaderBookTexture, val back: ReaderBookTexture)

/** Crop once at turn start if Fit width/height or Original size intentionally clips the image. */
internal fun prepareReaderBookTexture(bitmap: Bitmap, width: Float, height: Float, x: Float, left: Boolean, scale: ReaderScale): ReaderBookTexture? {
    if (bitmap.isRecycled || width < 1f || height < 1f) return null
    val source = Size(bitmap.width.toFloat(), bitmap.height.toFloat())
    val viewport = Size(width, height)
    val alignment = if (left) 1f else 0f
    val full = readerArtworkUnclipped(source, viewport, scale, alignment)
    val visible = readerArtworkRect(source, viewport, scale, alignment)
    if (visible.width < 1f || visible.height < 1f || full.width <= 0f || full.height <= 0f) return null
    val sx = ((visible.left - full.left) / full.width * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
    val sy = ((visible.top - full.top) / full.height * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
    val ex = ((visible.right - full.left) / full.width * bitmap.width).roundToInt().coerceIn(sx + 1, bitmap.width)
    val ey = ((visible.bottom - full.top) / full.height * bitmap.height).roundToInt().coerceIn(sy + 1, bitmap.height)
    val texture = if (sx == 0 && sy == 0 && ex == bitmap.width && ey == bitmap.height) bitmap else
        runCatching { Bitmap.createBitmap(bitmap, sx, sy, ex - sx, ey - sy) }.getOrNull() ?: return null
    return ReaderBookTexture(texture, Rect(visible.left + x, visible.top, visible.right + x, visible.bottom))
}

/** Local bending angle from spine to fore-edge; both endpoints are perfectly flat. */
internal fun readerBookBendAngle(progress: Float, distance: Float, grabY: Float): Float {
    val p = progress.coerceIn(0f, 1f)
    val corner = abs(grabY.coerceIn(0f, 1f) - .5f) * 2f
    return (PI * p + sin(PI * p) * (.95 + .20 * corner) * (distance.coerceIn(0f, 1f) - .5f)).toFloat()
}

private const val COLS = 18
private const val ROWS = 6
private fun vertex(row: Int, col: Int) = (row * (COLS + 1) + col) * 2
private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

/**
 * Bounded two-sided textured sheet. Each column follows a continuous arc and the mesh is
 * projected from the same physical spine. Near the curl, front and reverse strips coexist,
 * rather than swapping the entire texture at the midpoint. No new bitmap per frame.
 */
@Composable
internal fun ReaderBookMesh(textures: ReaderBookTextures, fromLeft: Boolean, progress: Float,
    grabY: Float, filter: FloatArray?, modifier: Modifier) {
    val paint = remember(filter) { NativePaint(NativePaint.ANTI_ALIAS_FLAG or NativePaint.FILTER_BITMAP_FLAG).apply {
        if (filter != null) colorFilter = ColorMatrixColorFilter(filter)
    } }
    val shadow = remember { NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(36, 0, 0, 0) } }
    val vertices = remember { FloatArray((COLS + 1) * (ROWS + 1) * 2) }
    val frontVerts = remember { FloatArray(vertices.size) }
    val backVerts = remember { FloatArray(vertices.size) }
    val frontColors = remember { IntArray(vertices.size / 2) }
    val backColors = remember { IntArray(vertices.size / 2) }
    val depths = remember { FloatArray(COLS + 1) }
    val directions = remember { FloatArray(COLS) }
    val offsets = remember { FloatArray(COLS + 1) }
    val strip = remember { NativePath() }
    Canvas(modifier) {
        val p = progress.coerceIn(0f, 1f)
        val front = textures.front
        val back = textures.back
        val w = mix(front.rect.width, back.rect.width, p)
        val h = mix(front.rect.height, back.rect.height, p)
        val frontSpine = if (fromLeft) front.rect.right else front.rect.left
        val backSpine = if (fromLeft) back.rect.left else back.rect.right
        val spine = mix(frontSpine, backSpine, p)
        val centerY = mix(front.rect.center.y, back.rect.center.y, p)
        val side = if (fromLeft) -1f else 1f
        offsets[0] = 0f; depths[0] = 0f
        for (col in 0 until COLS) {
            val u = (col + .5f) / COLS
            val angle = readerBookBendAngle(p, u, grabY)
            directions[col] = cos(angle)
            offsets[col + 1] = offsets[col] + w / COLS * directions[col]
            depths[col + 1] = depths[col] + w / COLS * sin(angle)
        }
        for (row in 0..ROWS) for (col in 0..COLS) {
            val v = row.toFloat() / ROWS
            val u = col.toFloat() / COLS
            val z = depths[col].coerceAtLeast(0f)
            val perspective = 1f / (1f + z / (size.width * 2.5f).coerceAtLeast(1f))
            val corner = (grabY - .5f) * 2f
            val lift = corner * (v - .5f) * z * .16f
            val i = vertex(row, col)
            val x = spine + side * offsets[col] * perspective
            val y = centerY + (v - .5f) * h * perspective + lift
            vertices[i] = x; vertices[i + 1] = y
            val fi = vertex(row, if (fromLeft) COLS - col else col)
            val bi = vertex(row, if (fromLeft) col else COLS - col)
            frontVerts[fi] = x; frontVerts[fi + 1] = y
            backVerts[bi] = x; backVerts[bi + 1] = y
            val shade = (255 - 48 * abs(sin(readerBookBendAngle(p, u, grabY)))).roundToInt().coerceIn(180, 255)
            val color = android.graphics.Color.rgb(shade, shade, shade)
            frontColors[fi / 2] = color; backColors[bi / 2] = color
        }
        fun makeStrip(col: Int) {
            strip.reset()
            strip.moveTo(vertices[vertex(0, col)], vertices[vertex(0, col) + 1])
            for (row in 1..ROWS) strip.lineTo(vertices[vertex(row, col)], vertices[vertex(row, col) + 1])
            for (row in ROWS downTo 0) strip.lineTo(vertices[vertex(row, col + 1)], vertices[vertex(row, col + 1) + 1])
            strip.close()
        }
        drawIntoCanvas { canvas ->
            val native: NativeCanvas = canvas.nativeCanvas
            if (p > .01f && p < .99f) {
                native.save()
                native.translate(0f, 4.dp.toPx())
                for (col in 0 until COLS) { makeStrip(col); native.drawPath(strip, shadow) }
                native.restore()
            }
            // Draw the farthest strip first; nearer paper covers it naturally.
            for (col in (0 until COLS).sortedBy { (depths[it] + depths[it + 1]) * .5f }) {
                makeStrip(col)
                val frontFacing = directions[col] >= 0f
                native.save()
                native.clipPath(strip)
                native.drawBitmapMesh(if (frontFacing) front.image else back.image, COLS, ROWS,
                    if (frontFacing) frontVerts else backVerts, 0,
                    if (frontFacing) frontColors else backColors, 0, paint)
                native.restore()
            }
        }
    }
}
