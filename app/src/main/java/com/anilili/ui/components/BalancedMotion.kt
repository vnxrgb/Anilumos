package com.anilili.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.anilili.ui.adaptive.LocalAppDeviceProfile

/** Shared timing for high-frequency app interactions. No perpetual decorative motion. */
internal object LumosMotionTiming {
    const val PRESS = 90
    const val RELEASE = 180
    const val CONTROL = 200
    const val REVEAL = 220
    const val ARTWORK = 240
    const val NAVIGATION = 320
    const val HERO_NAVIGATION = 340
    const val RESIZE = 260
}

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
            progress.animateTo(1f, tween(LumosMotionTiming.REVEAL, delayMillis = delayMillis.coerceIn(0, 100),
                easing = FastOutSlowInEasing))
        }
    }
    return graphicsLayer {
        alpha = .84f + .16f * progress.value
        translationY = (1f - progress.value) * travelDp.dp.toPx()
    }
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
        animationSpec = tween(if (motion) LumosMotionTiming.ARTWORK else 0, easing = FastOutSlowInEasing),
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
