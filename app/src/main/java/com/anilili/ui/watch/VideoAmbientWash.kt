package com.anilili.ui.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.FilterQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Colours are sampled from the live picture, not guessed from the episode poster. */
data class VideoAmbientPalette(
    val left: Color,
    val right: Color,
    val center: Color = left,
    val spatialLight: ImageBitmap? = null,
    val leftEdge: List<Color> = emptyList(),
    val rightEdge: List<Color> = emptyList(),
    val topEdge: List<Color> = emptyList(),
    val bottomEdge: List<Color> = emptyList(),
    val spatialDarkCover: Float = 0f,
    val spatialLightCover: Float = 0f,
) {
    companion object {
        val Empty = VideoAmbientPalette(Color.Transparent, Color.Transparent, Color.Transparent)
    }
}

/**
 * Native-player-only sampling for the ambient wash *below* a windowed video.
 * PixelCopy reads a tiny 96x54 SurfaceView frame, downsampled by the Morphe renderer; the displayed
 * video, subtitles and controls are never blurred, reparented or screenshotted.
 * DRM/secure surfaces, unsupported decoders and older Android versions fail closed.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun NativeVideoAmbientSampler(
    playerView: PlayerView?,
    active: Boolean,
    performanceMode: Boolean,
    geometry: AmbientPageGeometry?,
    onPalette: (VideoAmbientPalette) -> Unit,
) {
    val device = com.anilili.ui.adaptive.LocalAppDeviceProfile.current
    val currentCallback by rememberUpdatedState(onPalette)
    val context = LocalContext.current
    // Hardware capability does not change while this composable is mounted.
    val lowMemoryDevice = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE)
            as? ActivityManager)?.isLowRamDevice == true
    }
    val sampleInterval = ambientSampleInterval(performanceMode, device.isTv, lowMemoryDevice || device.useLowCostTvEffects)
    val renderGeometry = if (performanceMode) null else geometry
    LaunchedEffect(playerView, active, sampleInterval, performanceMode, renderGeometry) {
        if (!active || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@LaunchedEffect
        val surface = playerView?.videoSurfaceView as? SurfaceView ?: return@LaunchedEffect
        val handler = Handler(Looper.getMainLooper())
        var spatialRenderer = MorpheAmbientRenderer(performanceMode, renderGeometry)
        var unusableFrames = 0
        fun noUsableFrame(): VideoAmbientPalette? {
            if (performanceMode || ++unusableFrames != 3) return null
            spatialRenderer = MorpheAmbientRenderer(performanceMode, renderGeometry)
            return VideoAmbientPalette.Empty
        }
        while (isActive) {
            if (surface.holder.surface.isValid && surface.width > 0 && surface.height > 0 &&
                surface.isShown && playerView?.player?.isPlaying == true) {
                // PixelCopy is asynchronous. Keep the tiny destination bitmap alive
                // until its callback actually finishes, even when navigating away
                // cancels the sampler mid-request. Never run getPixels or the
                // Morphe CPU light-field calculations on the UI thread.
                val bitmap = withContext(Dispatchers.Default) {
                    Bitmap.createBitmap(96, 54, Bitmap.Config.ARGB_8888)
                }
                var requestPending = false
                var requestFinished = false
                var recycleAfterCopy = false
                val sampledLight = try {
                    val copyResult = suspendCancellableCoroutine<Int?> { continuation ->
                        try {
                            synchronized(bitmap) { requestPending = true }
                            PixelCopy.request(surface, bitmap, { result ->
                                synchronized(bitmap) {
                                    requestFinished = true
                                    if (recycleAfterCopy && !bitmap.isRecycled) bitmap.recycle()
                                }
                                // The callback deliberately does no pixel reading or
                                // rendering: it only wakes the sampling coroutine.
                                if (continuation.isActive) continuation.resume(result)
                            }, handler)
                        } catch (_: Exception) {
                            synchronized(bitmap) { requestPending = false }
                            if (continuation.isActive) continuation.resume(null)
                        }
                    }
                    if (copyResult == PixelCopy.SUCCESS) withContext(Dispatchers.Default) {
                        val pixels = IntArray(bitmap.width * bitmap.height)
                        bitmap.getPixels(
                            pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height,
                        )
                        val usable = pixels.indices.step(8).any { index ->
                            val p = pixels[index]
                            ((p ushr 16) and 255) + ((p ushr 8) and 255) + (p and 255) > 30
                        }
                        if (!usable) return@withContext noUsableFrame()
                        unusableFrames = 0
                        val spatialLight = spatialRenderer.render(pixels)
                        spatialLight?.let { light ->
                            // Keep edge colours for fullscreen sidebars without a second capture.
                            val colours = extractAmbientPalette(bitmap)
                            VideoAmbientPalette(
                                left = colours?.left ?: Color.Transparent,
                                right = colours?.right ?: Color.Transparent,
                                center = colours?.center ?: Color.Transparent,
                                spatialLight = light.image,
                                spatialDarkCover = light.darkCover,
                                spatialLightCover = light.lightCover,
                                leftEdge = colours?.leftEdge.orEmpty(),
                                rightEdge = colours?.rightEdge.orEmpty(),
                                topEdge = colours?.topEdge.orEmpty(),
                                bottomEdge = colours?.bottomEdge.orEmpty(),
                            )
                        }
                    } else noUsableFrame()
                } finally {
                    synchronized(bitmap) {
                        if (!requestPending || requestFinished) {
                            if (!bitmap.isRecycled) bitmap.recycle()
                        } else {
                            // Cancelled before PixelCopy's callback. Recycle only
                            // *after* SurfaceFlinger stops writing the destination.
                            recycleAfterCopy = true
                        }
                    }
                }
                if (sampledLight != null) {
                    currentCallback(sampledLight)
                }
            }
            // Morphe's light updates multiple times per second. A short cadence plus
            // GPU crossfades avoids the visibly stepped 260ms bitmap replacement.
            // The renderer skips unchanged frames; constrained devices use a slower cadence.
            // All CPU bitmap work now runs off main; no extra video decoder is used.
            delay(sampleInterval)
        }
    }
}

/** Average the live picture, preserve brightness, and gently lift chroma for a recognizable wash. */
private fun extractAmbientPalette(bitmap: Bitmap): VideoAmbientPalette? {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) return null

    fun average(startX: Int, endX: Int, startY: Int = 2, endY: Int = height * 4 / 5): Color {
        var red = 0f
        var green = 0f
        var blue = 0f
        var totalWeight = 0f
        // Ignore extreme letterboxing, subtitles and fully black video frames.
        for (y in startY until endY step 2) {
            for (x in startX until endX step 2) {
                val pixel = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(pixel).toFloat() / 255f
                val g = android.graphics.Color.green(pixel).toFloat() / 255f
                val b = android.graphics.Color.blue(pixel).toFloat() / 255f
                val peak = maxOf(r, g, b)
                if (peak < 0.045f) continue
                // Weighted colour regions preserve saturated highlights without
                // a single small bright pixel dominating the entire glow.
                val low = minOf(r, g, b)
                val weight = 0.35f + (peak - low) * 1.25f
                red += r * r * weight
                green += g * g * weight
                blue += b * b * weight
                totalWeight += weight
            }
        }
        if (totalWeight <= 0f) return Color.Transparent
        fun channel(sum: Float): Float =
            kotlin.math.sqrt(sum / totalWeight).coerceIn(0f, 0.82f)
        return Color(channel(red), channel(green), channel(blue))
    }
    val left = average(0, width / 3)
    val center = average(width / 3, width * 2 / 3)
    val right = average(width * 2 / 3, width)
    if (listOf(left, center, right).all { it.alpha == 0f }) return null
    val fallback = listOf(center, left, right).first { it.alpha > 0f }
    return VideoAmbientPalette(
        left = if (left.alpha == 0f) fallback else left,
        center = if (center.alpha == 0f) fallback else center,
        right = if (right.alpha == 0f) fallback else right,
        leftEdge = (0..2).map { average(2, width / 4, it * height / 3, (it + 1) * height / 3).let { c -> if (c.alpha == 0f) fallback else c } },
        rightEdge = (0..2).map { average(width * 3 / 4, width - 2, it * height / 3, (it + 1) * height / 3).let { c -> if (c.alpha == 0f) fallback else c } },
        topEdge = (0..2).map { average(it * width / 3, (it + 1) * width / 3, 2, height / 4).let { c -> if (c.alpha == 0f) fallback else c } },
        bottomEdge = (0..2).map { average(it * width / 3, (it + 1) * width / 3, height * 3 / 4, height - 2).let { c -> if (c.alpha == 0f) fallback else c } },
    )
}

/**
 * YouTube-style watch-page ambience. The artwork stays sharp in the native player above;
 * only the area BELOW it receives a long, softly blended wash from the current video.
 * The first screenful is visibly atmospheric, then falls off toward the episode list.
 *
 * No blur, capture, or translucency is applied to the video, controls, subtitles or DRM
 * surface. This is a small set of GPU gradients on the existing watch-page background.
 */
@Composable
internal fun Modifier.videoAmbientWash(
    palette: VideoAmbientPalette,
    intensity: Float = 0.75f,
    performanceMode: Boolean = false,
): Modifier {
    val page = MaterialTheme.colorScheme.background
    val lightPage = page.luminance() > .5f
    val cover by animateFloatAsState(
        if (lightPage) palette.spatialLightCover else palette.spatialDarkCover,
        tween(160), label = "ambientReadabilityCover",
    )
    val left by animateColorAsState(palette.left, tween(450), label = "ambientLeft")
    val right by animateColorAsState(palette.right, tween(450), label = "ambientRight")
    val middle by animateColorAsState(palette.center, tween(450), label = "ambientMiddle")

    // Morphe's spatial field is a small bitmap, not a Compose Color. The old code
    // replaced that bitmap instantly each capture (~4 times/s), making an otherwise
    // accurate lighting effect visibly stutter. Interpolate successive fields on the
    // GPU while PixelCopy and Morphe's blur calculations run on their own cadence.
    var displayedLight by remember { mutableStateOf<ImageBitmap?>(null) }
    var previousLight by remember { mutableStateOf<ImageBitmap?>(null) }
    val blend = remember { Animatable(1f) }
    val ambientLayerPaint = remember { Paint() }
    // Lift shadows uniformly without inverting hues or discarding spatial color differences.
    val daylightFilter = remember { ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        .72f, 0f, 0f, 0f, 71f,
        0f, .72f, 0f, 0f, 71f,
        0f, 0f, .72f, 0f, 71f,
        0f, 0f, 0f, 1f, 0f,
    ))) }
    LaunchedEffect(palette.spatialLight, performanceMode) {
        val next = palette.spatialLight
        if (next == null) {
            previousLight = null
            displayedLight = null
            blend.snapTo(1f)
        } else if (displayedLight !== next) {
            previousLight = displayedLight
            displayedLight = next
            blend.snapTo(if (previousLight == null) 1f else 0f)
            if (previousLight != null) {
                // A finished fade must precede the next 125ms video capture.
                // Interrupting a 155ms fade every 125ms was creating visible pulses.
                blend.animateTo(1f, tween(if (performanceMode) 150 else 70, easing = LinearEasing))
                previousLight = null
            }
        }
    }
    return this.drawBehind {
        val target = displayedLight ?: palette.spatialLight
        if (target != null) {
            val sizePx = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            val strength = if (performanceMode) {
                intensity.coerceIn(0f, 1f) * if (lightPage) .55f else .62f
            } else immersiveAmbientAlpha(intensity, cover)
            val fraction = blend.value
            val outgoing = previousLight
            // Blend into a transparent offscreen layer using additive ("plus")
            // compositing. Drawing two semi-transparent lights with SrcOver
            // reduced their combined alpha in the middle of every crossfade:
            // the resulting rapid dim/restore was the reported blinking.
            // Plus produces a true weighted interpolation of premultiplied
            // colors and alpha. Apply strength ONCE to the combined result.
            ambientLayerPaint.alpha = strength
            ambientLayerPaint.colorFilter = if (performanceMode && lightPage) daylightFilter else null
            drawContext.canvas.saveLayer(size.toRect(), ambientLayerPaint)
            try {
                if (outgoing != null) {
                    drawImage(
                        image = outgoing,
                        dstSize = sizePx,
                        alpha = (1f - fraction).coerceIn(0f, 1f),
                        blendMode = BlendMode.Plus,
                        filterQuality = FilterQuality.Medium,
                    )
                }
                drawImage(
                    image = target,
                    dstSize = sizePx,
                    alpha = if (outgoing == null) 1f else fraction.coerceIn(0f, 1f),
                    blendMode = BlendMode.Plus,
                    filterQuality = FilterQuality.Medium,
                )
            } finally {
                drawContext.canvas.restore()
            }
            return@drawBehind
        }
        if (left.alpha <= 0f && right.alpha <= 0f && middle.alpha <= 0f) return@drawBehind

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind
        val strength = intensity.coerceIn(0f, 1f) * if (lightPage) .38f else .55f
        val leftBloom = left
        val rightBloom = right
        val middleBloom = middle
        // Layer three broad, feathered colour blooms instead of a solid tinted slab.
        // The video itself is never blurred; only the watch-page background is painted.
        val reach = maxOf(w * 1.20f, h * 0.42f)
        val center = Color(
            red = (leftBloom.red + middleBloom.red + rightBloom.red) / 3f,
            green = (leftBloom.green + middleBloom.green + rightBloom.green) / 3f,
            blue = (leftBloom.blue + middleBloom.blue + rightBloom.blue) / 3f,
        )
        drawRect(
            brush = Brush.verticalGradient(
                0f to center.copy(alpha = 0.16f * strength),
                0.32f to center.copy(alpha = 0.06f * strength),
                0.75f to Color.Transparent,
                1f to Color.Transparent,
                startY = 0f,
                endY = maxOf(w * 1.8f, h * 0.70f),
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                *arrayOf(
                    0f to leftBloom.copy(alpha = 0.64f * strength),
                    0.24f to leftBloom.copy(alpha = 0.36f * strength),
                    0.52f to leftBloom.copy(alpha = 0.14f * strength),
                    0.85f to Color.Transparent,
                    1f to Color.Transparent,
                ),
                center = Offset(-w * 0.03f, h * 0.04f),
                radius = reach,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                *arrayOf(
                    0f to rightBloom.copy(alpha = 0.61f * strength),
                    0.24f to rightBloom.copy(alpha = 0.33f * strength),
                    0.52f to rightBloom.copy(alpha = 0.13f * strength),
                    0.85f to Color.Transparent,
                    1f to Color.Transparent,
                ),
                center = Offset(w * 1.03f, h * 0.04f),
                radius = reach,
            ),
        )
        drawRect(
            brush = Brush.radialGradient(
                *arrayOf(
                    0f to middleBloom.copy(alpha = 0.42f * strength),
                    0.38f to middleBloom.copy(alpha = 0.20f * strength),
                    0.80f to Color.Transparent,
                    1f to Color.Transparent,
                ),
                center = Offset(w * 0.5f, h * 0.04f),
                radius = maxOf(w * 0.72f, h * 0.36f),
            ),
        )
    }
}

/**
 * Soft live-frame glow ONLY in true side letterboxes in landscape Fit mode.
 * Drawn above Media3's black bars but before the player controls. No second decoder,
 * blur layer, image replacement, or touch interception. Never obscures the video.
 */
@Composable
internal fun FullscreenSideAmbient(
    palette: VideoAmbientPalette,
    videoAspectRatio: Float,
    enabled: Boolean,
    intensity: Float,
    modifier: Modifier = Modifier,
) {
    val left by animateColorAsState(palette.left, tween(450), label = "fullscreenAmbientLeft")
    val right by animateColorAsState(palette.right, tween(450), label = "fullscreenAmbientRight")
    val middle by animateColorAsState(palette.center, tween(450), label = "fullscreenAmbientMiddle")
    if (!enabled || videoAspectRatio <= 0f) return
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val pictureWidth = h * videoAspectRatio
        val side = (w - pictureWidth) / 2f
        if (side <= 2f) return@Canvas
        val power = intensity.coerceIn(0f, 1f)
        if (left.alpha == 0f && right.alpha == 0f) return@Canvas
        if (power <= 0f) return@Canvas
        // Fullscreen ambience should feel like the colours of the picture are
        // spreading into the letterboxes, not like a thin tinted border.
        // Keep the entire effect clipped outside the real video and captions.
        fun lifted(color: Color): Color = Color(
            red = (color.red * 0.90f + 0.10f).coerceIn(0f, 1f),
            green = (color.green * 0.90f + 0.10f).coerceIn(0f, 1f),
            blue = (color.blue * 0.90f + 0.10f).coerceIn(0f, 1f),
            alpha = color.alpha,
        )
        val leftGlow = lifted(left)
        val rightGlow = lifted(right)
        val middleGlow = lifted(middle)
        val reach = maxOf(h * 0.62f, side * 2.4f)
        clipRect(left = 0f, top = 0f, right = side, bottom = h) {
            // A low-intensity floor prevents large black dead zones at the outer edge.
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to leftGlow.copy(alpha = 0.16f * power),
                    0.48f to leftGlow.copy(alpha = 0.44f * power),
                    1f to leftGlow.copy(alpha = 0.91f * power),
                    startX = 0f, endX = side,
                ),
                size = Size(side, h),
            )
            // Wide diffused colour blooms, gently influenced by the frame centre.
            drawRect(
                brush = Brush.radialGradient(
                    0f to middleGlow.copy(alpha = 0.36f * power),
                    0.50f to leftGlow.copy(alpha = 0.22f * power),
                    1f to Color.Transparent,
                    center = Offset(side * 1.08f, h * 0.50f),
                    radius = reach,
                ),
                size = Size(side, h),
            )
        }
        clipRect(left = w - side, top = 0f, right = w, bottom = h) {
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to rightGlow.copy(alpha = 0.91f * power),
                    0.52f to rightGlow.copy(alpha = 0.44f * power),
                    1f to rightGlow.copy(alpha = 0.16f * power),
                    startX = w - side, endX = w,
                ),
                topLeft = Offset(w - side, 0f),
                size = Size(side, h),
            )
            drawRect(
                brush = Brush.radialGradient(
                    0f to middleGlow.copy(alpha = 0.36f * power),
                    0.50f to rightGlow.copy(alpha = 0.22f * power),
                    1f to Color.Transparent,
                    center = Offset(w - side * 1.08f, h * 0.50f),
                    radius = reach,
                ),
                topLeft = Offset(w - side, 0f),
                size = Size(side, h),
            )
        }
    }
}

/** Reuse the already sampled palette in the inset, without capturing or moving the video.
 * The contrast wash deliberately uses the same page base as the watch details.
 */
@Composable
internal fun Modifier.ambientStatusBarWash(
    palette: VideoAmbientPalette,
    intensity: Float,
    base: Color,
): Modifier {
    val inset = WindowInsets.statusBars.getTop(LocalDensity.current)
    val light = base.luminance() > .5f
    fun tint(color: Color): Color {
        if (color.alpha == 0f) return base
        // Bound the wash so system glyphs retain a predictable contrast on every frame.
        val target = if (light) lerp(color, Color.White, .78f) else lerp(color, Color.Black, .65f)
        return lerp(base, target, intensity.coerceIn(0f, 1f))
    }
    val left by animateColorAsState(tint(palette.left), tween(450), label = "statusAmbientLeft")
    val center by animateColorAsState(tint(palette.center), tween(450), label = "statusAmbientCenter")
    val right by animateColorAsState(tint(palette.right), tween(450), label = "statusAmbientRight")
    return drawBehind {
        val height = inset.toFloat().coerceAtMost(size.height)
        if (height > 0f && size.width > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(left, center, right), startX = 0f, endX = size.width),
                size = Size(size.width, height),
            )
        }
    }
}

@Composable
internal fun AmbientStatusBarContrast(activity: android.app.Activity?, active: Boolean, base: Color) {
    val window = activity?.window
    DisposableEffect(window, active) {
        val controller = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        val previous = controller?.isAppearanceLightStatusBars
        onDispose { if (active && previous != null) controller?.isAppearanceLightStatusBars = previous }
    }
    SideEffect {
        if (active && window != null) {
            WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = base.luminance() > .5f
        }
    }
}

/** Draw only in the unused margins of a fitted native video, never over the picture. */
@Composable
internal fun WindowedFitAmbient(
    palette: VideoAmbientPalette,
    videoAspectRatio: Float,
    enabled: Boolean,
    intensity: Float,
    modifier: Modifier = Modifier,
    performanceMode: Boolean = false,
    fullscreen: Boolean = false,
) {
    val base = if (fullscreen || com.anilili.ui.adaptive.LocalAppDeviceProfile.current.isTv) Color.Black else MaterialTheme.colorScheme.background
    val lightPage = base.luminance() > .5f
    // Animate three independent edge regions instead of a single averaged sidebar color.
    val edges = listOf(palette.leftEdge, palette.rightEdge, palette.topEdge, palette.bottomEdge)
    val animated = ArrayList<List<Color>>(4)
    for (edge in 0..3) {
        val fallback = when (edge) { 0 -> palette.left; 1 -> palette.right; else -> palette.center }
        val values = (0..2).map { slot ->
            val color = edges[edge].getOrNull(slot) ?: fallback
            val value by animateColorAsState(color, tween(450), label = "fitEdge-$edge-$slot")
            value
        }
        animated.add(values)
    }
    if (!enabled || !videoAspectRatio.isFinite() || videoAspectRatio <= 0f) return
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || palette.left.alpha == 0f) return@Canvas
        val pictureWidth = minOf(w, h * videoAspectRatio)
        val pictureHeight = minOf(h, w / videoAspectRatio)
        val x = (w - pictureWidth) / 2f
        val y = (h - pictureHeight) / 2f
        val power = intensity.coerceIn(0f, 1f)
        if (power <= 0f) return@Canvas
        fun toned(c: Color) = lerp(base, if (lightPage) lerp(c, Color.White, .28f) else c, power * if (performanceMode) .60f else .88f)
        val left = Brush.verticalGradient(animated[0].map(::toned), startY = y, endY = h - y)
        val right = Brush.verticalGradient(animated[1].map(::toned), startY = y, endY = h - y)
        val top = Brush.horizontalGradient(animated[2].map(::toned), startX = x, endX = w - x)
        val bottom = Brush.horizontalGradient(animated[3].map(::toned), startX = x, endX = w - x)
        if (x > 2f) {
            clipRect(0f, 0f, x, h) { drawRect(left); drawRect(Brush.horizontalGradient(listOf(base.copy(alpha = .32f), Color.Transparent), 0f, x)) }
            clipRect(w - x, 0f, w, h) { drawRect(right); drawRect(Brush.horizontalGradient(listOf(Color.Transparent, base.copy(alpha = .32f)), w - x, w)) }
        }
        if (y > 2f) {
            clipRect(x, 0f, w - x, y) { drawRect(top); drawRect(Brush.verticalGradient(listOf(base.copy(alpha = .42f), Color.Transparent), 0f, y)) }
            clipRect(x, h - y, w - x, h) { drawRect(bottom); drawRect(Brush.verticalGradient(listOf(Color.Transparent, base.copy(alpha = .42f)), h - y, h)) }
        }
    }
}
