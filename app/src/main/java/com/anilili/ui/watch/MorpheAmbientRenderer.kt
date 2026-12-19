package com.anilili.ui.watch

/*
 * AniLife Media3 adapter for the ambient-light math from Morphe.
 * The renderer implementation in AmbientLightMath.java is copyright 2026 Morphe,
 * GPL-3.0 with Section 7 terms; see licenses/morphe/GPL-3.0.txt and NOTICE.
 * This new adapter maps AniLife's PixelCopy frames to Morphe's spatial light grid.
 * Morphe and AniLife are independent projects; no Morphe branding is used.
 */

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt

/**
 * Computes the original spatial light-field (sharp near the picture, blurred farther away).
 * Lives on a background dispatcher; the Media3 SurfaceView itself is never modified.
 * This adapter owns its smoothing buffers and must only be called from one sampling coroutine.
 */
internal data class SpatialAmbientFrame(val image: ImageBitmap, val darkCover: Float, val lightCover: Float)

// The containing watch page supplies actual inline player geometry, including the system inset.
data class AmbientPageGeometry(val width: Int, val height: Int, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val valid: Boolean get() = width > 0 && height > 0 && left >= 0 && top >= 0 && right in (left + 1)..width && bottom in (top + 1)..height
}

internal class MorpheAmbientRenderer(
    private val performanceMode: Boolean = false,
    geometry: AmbientPageGeometry? = null,
) {
    private val width = 48
    private val height = 27
    private val gridWidth = 64
    private val gridHeight = 88
    private val nearExact = FloatArray(width * height * 3)
    private val near = IntArray(width * height)
    private val far = IntArray(width * 2)
    private val nearLinear = FloatArray(width * height * 3)
    private val farLinear = FloatArray(width * 2 * 3)
    private val grid = FloatArray(gridWidth * gridHeight * 3)
    private val soft = FloatArray(grid.size)
    private val scratch = FloatArray(grid.size)
    private val encoded = FloatArray(grid.size)
    private val presented = FloatArray(grid.size)
    private val imagePixels = IntArray(gridWidth * gridHeight)
    // Keep the spatial field visible throughout the watch page; the UI applies strength and contrast.
    private val pageLinear = FloatArray(3)
    private val page = geometry?.takeIf { !performanceMode && it.valid }
        ?: AmbientPageGeometry(640, 1320, 0, 48, 640, 408)
    private val virtualWidth = page.width
    private val virtualHeight = page.height
    private val picture = intArrayOf(page.left, page.top, page.right, page.bottom)
    private val blur = if (performanceMode) 0.30f else 0.62f
    private val frameBounds = intArrayOf(0, 0, 96, 54)
    private val fullPicture = intArrayOf(0, 0, width, height)
    private val pageSpace = floatArrayOf(
        page.left.toFloat() * gridWidth / virtualWidth, page.top.toFloat() * gridHeight / virtualHeight,
        page.right.toFloat() * gridWidth / virtualWidth, page.bottom.toFloat() * gridHeight / virtualHeight,
    )
    private var hasFrame = false
    private var lastFrame: IntArray? = null

    fun render(frame: IntArray): SpatialAmbientFrame? {
        if (frame.size != 96 * 54) return null
        // Reject dark/protected frames. Preserve the previous light instead of flashing gray.
        val previous = lastFrame
        var sum = 0L
        var changed = 0L
        for (i in frame.indices step 8) {
            val p = frame[i]
            sum += ((p shr 16) and 255) + ((p shr 8) and 255) + (p and 255)
            if (previous != null) {
                val q = previous[i]
                changed += kotlin.math.abs(((p shr 16) and 255) - ((q shr 16) and 255))
                changed += kotlin.math.abs(((p shr 8) and 255) - ((q shr 8) and 255))
                changed += kotlin.math.abs((p and 255) - (q and 255))
            }
        }
        if (sum < frame.size / 8L * 12L) return null
        if (previous != null && changed < frame.size / 8L * 3L) return null

        AmbientLightMath.downsample(frame, 96, frameBounds, near, width, height)
        val bounds = AmbientLightMath.pictureBounds(near, width, height) ?: return null
        if ((bounds[2] - bounds[0]) < width / 2 || (bounds[3] - bounds[1]) < height / 2) return null

        // Morphe's scene-cut behavior: snap to a different scene but ease normal motion.
        val sceneCut = previous != null && changed > frame.size / 8L * 70L
        // Keep a share of the prior frame to soften motion between captures.
        // Retain a little even at scene cuts so bright flashes don't pop abruptly.
        AmbientLightMath.blend(nearExact, near, if (!hasFrame) 0f else if (sceneCut) 0.12f else 0.58f, near)
        hasFrame = true
        lastFrame = frame

        AmbientLightMath.downsample(near, width, fullPicture, far, width, 2)
        AmbientLightMath.toLinear(near, nearLinear)
        AmbientLightMath.toLinear(far, farLinear)
        // The port's shared interpolation scratch arrays are not thread-safe.
        synchronized(AmbientLightMath::class.java) {
            AmbientLightMath.render(
                nearLinear, width, height, farLinear, width, 2,
                picture, virtualWidth, virtualHeight, blur,
                grid, gridWidth, gridHeight,
            )
            // The page is near-black; preserve small linear-light values like Morphe.
            pageLinear[0] = 0.002f
            pageLinear[1] = 0.002f
            pageLinear[2] = 0.002f
            AmbientLightMath.soften(
                grid, soft, scratch, gridWidth, gridHeight,
                pageSpace, pageLinear, blur,
            )
        }
        AmbientLightMath.encode(grid, encoded, presented, gridWidth, gridHeight, pageSpace)
        // Reject invalid colour frames before rounding or feeding them into temporal history.
        if (encoded.any { !it.isFinite() }) {
            encoded.fill(0f)
            presented.fill(0f)
            grid.fill(0f)
            soft.fill(0f)
            scratch.fill(0f)
            nearExact.fill(0f)
            nearLinear.fill(0f)
            farLinear.fill(0f)
            hasFrame = false
            lastFrame = null
            return null
        }
        encoded.copyInto(presented)
        for (y in 0 until gridHeight) {
            val alpha = 255
            for (x in 0 until gridWidth) {
                val n = (y * gridWidth + x) * 3
                val r = (encoded[n].coerceIn(0f, 1f) * 255).roundToInt()
                val g = (encoded[n + 1].coerceIn(0f, 1f) * 255).roundToInt()
                val b = (encoded[n + 2].coerceIn(0f, 1f) * 255).roundToInt()
                imagePixels[y * gridWidth + x] = (alpha shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val darkCover = if (performanceMode) 0f else AmbientLightMath.readabilityCover(grid, gridWidth, gridHeight,
            pageSpace[3].toInt(), pageSpace[1].toInt(), pageSpace[0].toInt(), pageSpace[2].toInt(), true)
        val lightCover = if (performanceMode) 0f else AmbientLightMath.readabilityCover(grid, gridWidth, gridHeight,
            pageSpace[3].toInt(), pageSpace[1].toInt(), pageSpace[0].toInt(), pageSpace[2].toInt(), false)
        return SpatialAmbientFrame(
            Bitmap.createBitmap(imagePixels, gridWidth, gridHeight, Bitmap.Config.ARGB_8888).asImageBitmap(),
            darkCover, lightCover,
        )
    }
}
