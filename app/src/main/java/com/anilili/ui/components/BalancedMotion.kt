package com.anilili.ui.components

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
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

internal enum class ArtworkMotionKind { POSTER, SPOTLIGHT }

internal data class PosterFlight(val id: Int, val url: String, val from: Rect, val started: Long, val kind: ArtworkMotionKind = ArtworkMotionKind.POSTER, val reverse: Boolean = false)

internal class PosterMotionState {
    var flight by mutableStateOf<PosterFlight?>(null)
        private set
    var target by mutableStateOf<Rect?>(null)
        private set
    var overlayReady by mutableStateOf(false)
    private var reverseSpotlight: Pair<PosterFlight, Rect>? = null
    private var previousDetailId: Int? = null
    fun start(id: Int, url: String?, bounds: Rect?, kind: ArtworkMotionKind = ArtworkMotionKind.POSTER) {
        clear()
        reverseSpotlight = null
        if (url.isNullOrBlank() || bounds == null || bounds.width < 2f || bounds.height < 2f) return
        flight = PosterFlight(id, url, bounds, SystemClock.elapsedRealtime(), kind)
    }
    fun arrive(id: Int, bounds: Rect, kind: ArtworkMotionKind, reverse: Boolean = false) {
        val cached = reverseSpotlight
        if (!reverse && kind == ArtworkMotionKind.SPOTLIGHT && cached != null && cached.first.id == id) {
            reverseSpotlight = if (bounds.width < 2f || bounds.height < 2f) null else cached.first to bounds
        }
        val current = flight ?: return
        if (current.id != id || current.kind != kind || current.reverse != reverse || target != null || bounds.width < 2f || bounds.height < 2f ||
            SystemClock.elapsedRealtime() - current.started > 500L) return
        target = bounds
    }

    fun complete(expected: PosterFlight, destination: Rect) {
        if (flight != expected) return
        if (expected.kind == ArtworkMotionKind.SPOTLIGHT && !expected.reverse) {
            reverseSpotlight = expected to destination
        }
        clear()
    }

    /** Only return along the direct Details -> Home path; unrelated navigation discards it. */
    fun routeChanged(home: Boolean, detailId: Int?) {
        val cached = reverseSpotlight
        if (home && previousDetailId != null && cached != null && cached.first.id == previousDetailId) {
            clear()
            val (old, destination) = cached
            flight = old.copy(from = destination, started = SystemClock.elapsedRealtime(), reverse = true)
            target = old.from
            reverseSpotlight = null
        } else if ((!home && detailId == null) || (detailId != null && cached != null && cached.first.id != detailId)) {
            reverseSpotlight = null
        }
        previousDetailId = detailId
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
                    motion.complete(flight, target)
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
                    .clip(RoundedCornerShape(if (flight.kind == ArtworkMotionKind.SPOTLIGHT) 8.dp else 18.dp)),
            )
        }
    }
}

/** Destination keeps its normal layout while the matching poster is drawn in the host. */
@Composable
internal fun Modifier.posterMotionDestination(id: Int, kind: ArtworkMotionKind = ArtworkMotionKind.POSTER, reverse: Boolean = false): Modifier {
    val motion = LocalPosterMotion.current ?: return this
    return onGloballyPositioned { motion.arrive(id, it.boundsInWindow(), kind, reverse) }
        .graphicsLayer { alpha = if (motion.flight?.id == id && motion.flight?.kind == kind && motion.flight?.reverse == reverse && motion.overlayReady) 0f else 1f }
}
