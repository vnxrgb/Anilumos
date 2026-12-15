package com.anilili.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import kotlinx.coroutines.delay

/** Draw-only entrance: no changes to layout, input, focus, or list measurement. */
@Composable
internal fun Modifier.balancedReveal(key: Any?, delayMillis: Int = 0, travelDp: Float = 6f, once: Boolean = false): Modifier {
    val device = LocalAppDeviceProfile.current
    val motion = rememberLumosMotionEnabled() && !device.useLowCostTvEffects
    var revealed by rememberSaveable(key) { mutableStateOf(false) }
    val progress = remember(key, motion) { Animatable(if (motion && !(once && revealed)) 0f else 1f) }
    LaunchedEffect(progress) {
        if (motion && progress.value < 1f) {
            revealed = true
            progress.animateTo(1f, tween(220, delayMillis = delayMillis.coerceIn(0, 100),
                easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer {
        alpha = .72f + .28f * progress.value
        translationY = (1f - progress.value) * travelDp.dp.toPx()
    }
}

internal data class PosterFlight(val id: Int, val url: String, val from: Rect, val started: Long)

internal class PosterMotionState {
    var flight by mutableStateOf<PosterFlight?>(null)
        private set
    var target by mutableStateOf<Rect?>(null)
        private set
    var overlayReady by mutableStateOf(false)
    fun start(id: Int, url: String?, bounds: Rect?) {
        clear()
        if (url.isNullOrBlank() || bounds == null || bounds.width < 2f || bounds.height < 2f) return
        flight = PosterFlight(id, url, bounds, SystemClock.elapsedRealtime())
    }
    fun arrive(id: Int, bounds: Rect) {
        val current = flight ?: return
        if (current.id != id || target != null || bounds.width < 2f || bounds.height < 2f ||
            SystemClock.elapsedRealtime() - current.started > 500L) return
        target = bounds
    }

    fun clear() {
        overlayReady = false
        target = null
        flight = null
    }
}

internal val LocalPosterMotion = staticCompositionLocalOf<PosterMotionState?> { null }

/** Single transient artwork layer. Only the tapped card can initiate a flight. */
@Composable
internal fun PosterMotionHost(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val device = LocalAppDeviceProfile.current
    val enabled = !device.isTv && rememberLumosMotionEnabled()
    val motion = remember { PosterMotionState() }
    var origin by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(enabled) { if (!enabled) motion.clear() }
    val flight = motion.flight
    LaunchedEffect(flight) {
        if (flight != null) {
            delay(1000)
            if (motion.flight == flight) motion.clear()
        }
    }
    Box(modifier.onGloballyPositioned { origin = it.positionInWindow() }) {
        CompositionLocalProvider(LocalPosterMotion provides motion.takeIf { enabled }) {
            content()
        }
        val target = motion.target
        if (enabled && flight != null && target != null) {
            val density = LocalDensity.current
            val width = with(density) { flight.from.width.toDp() }
            val height = with(density) { flight.from.height.toDp() }
            val progress = remember(flight, target) { Animatable(0f) }
            LaunchedEffect(flight, target, motion.overlayReady) {
                if (motion.overlayReady) {
                    progress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                    if (motion.flight == flight) motion.clear()
                }
            }
            AsyncImage(
                model = flight.url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { if (motion.flight == flight) motion.overlayReady = true },
                onError = { if (motion.flight == flight) motion.clear() },
                modifier = Modifier.align(Alignment.TopStart)
                    .size(width, height)
                    .graphicsLayer {
                        val t = progress.value
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = flight.from.left - origin.x + (target.left - flight.from.left) * t
                        translationY = flight.from.top - origin.y + (target.top - flight.from.top) * t
                        scaleX = 1f + (target.width / flight.from.width - 1f) * t
                        scaleY = 1f + (target.height / flight.from.height - 1f) * t
                        alpha = if (motion.overlayReady) 1f else 0f
                    }
                    .clip(RoundedCornerShape(18.dp)),
            )
        }
    }
}

/** Destination keeps its normal layout while the matching poster is drawn in the host. */
@Composable
internal fun Modifier.posterMotionDestination(id: Int): Modifier {
    val motion = LocalPosterMotion.current ?: return this
    return onGloballyPositioned { motion.arrive(id, it.boundsInWindow()) }
        .graphicsLayer { alpha = if (motion.flight?.id == id && motion.overlayReady) 0f else 1f }
}

/** Keep the regular artwork visible until its HD replacement is decoded.
 * Both layers use the destination's own crop and mask; there is no moving bitmap overlay.
 */
@Composable
internal fun HeroArtworkHandoff(
    fallback: String?,
    enhanced: String?,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.Center,
) {
    val motion = rememberLumosMotionEnabled() && !LocalAppDeviceProfile.current.useLowCostTvEffects
    val upgrade = enhanced?.takeIf { it != fallback }
    if (fallback == null || upgrade == null) {
        AsyncImage(model = fallback ?: upgrade, contentDescription = null,
            modifier = modifier, contentScale = ContentScale.Crop, alignment = alignment)
        return
    }
    var ready by remember(fallback, upgrade) { mutableStateOf(false) }
    val blend by animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = tween(if (motion) 240 else 0, easing = FastOutSlowInEasing),
        label = "heroArtworkHandoff",
    )
    Box(modifier) {
        AsyncImage(model = fallback, contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (blend >= 1f) 0f else 1f },
            contentScale = ContentScale.Crop, alignment = alignment)
        AsyncImage(model = upgrade, contentDescription = null,
            onSuccess = { ready = true }, onError = { ready = false },
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (ready) blend else 0f },
            contentScale = ContentScale.Crop, alignment = alignment)
    }
}
