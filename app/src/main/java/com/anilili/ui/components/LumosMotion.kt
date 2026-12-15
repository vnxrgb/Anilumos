package com.anilili.ui.components

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val LumosIgnitionMillis = 1400
internal const val LumosOrbitExitMillis = 420
internal const val LumosOrbitPeriodMillis = 1550
internal const val LumosOrbitReturnMillis = 300
private val Purple = Color(0xFF6D3DF2)
private val Gold = Color(0xFFFFD23F)
private val RestDot = Offset(90f, 104f)
private val OrbitCenter = Offset(90f, 90f)
private const val Radius = 72f

/** Normalized to the original brand geometry; the animated tile never changes theme colors. */
internal fun lumosOrbitPosition(emerge: Float, turn: Float): Offset {
    if (emerge < 1f) return Offset(90f, 104f + 58f * emerge.coerceIn(0f, 1f))
    val angle = PI / 2 + 2 * PI * turn
    return Offset(90f + Radius * cos(angle).toFloat(), 90f + Radius * sin(angle).toFloat())
}

/** The sole dot always starts at its current orbit position and ends at the brand's own dot. */
internal fun lumosReturnPosition(emerge: Float, turn: Float, progress: Float): Offset {
    val orbit = lumosOrbitPosition(emerge, turn)
    return orbit + (RestDot - orbit) * progress.coerceIn(0f, 1f)
}

internal fun lumosPhase(p: Float, start: Float, end: Float): Float =
    FastOutSlowInEasing.transform(((p - start) / (end - start)).coerceIn(0f, 1f))

@Composable
internal fun rememberLumosMotionEnabled(): Boolean {
    val context = LocalContext.current
    return if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
    else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
}

private fun DrawScope.normalized(block: DrawScope.() -> Unit) {
    val factor = size.minDimension / 180f
    val dx = (size.width - 180f * factor) / 2
    val dy = (size.height - 180f * factor) / 2
    withTransform({
        translate(dx, dy)
        scale(factor, factor, pivot = Offset.Zero)
    }, block)
}

private fun DrawScope.brandTile(alpha: Float = 1f) {
    drawRoundRect(Purple.copy(alpha = alpha), topLeft = Offset(40f, 40f),
        size = Size(100f, 100f), cornerRadius = CornerRadius(22f))
}

private fun DrawScope.brandTrace(progress: Float, alpha: Float = 1f) {
    // One continuous line from the left foot, via the apex, to the right foot.
    val p = progress.coerceIn(0f, 1f) * 2f
    val left = Offset(68f, 114f)
    val tip = Offset(90f, 66f)
    val right = Offset(112f, 114f)
    if (p > 0f) drawLine(Color.White.copy(alpha = alpha), left,
        left + (tip - left) * p.coerceAtMost(1f), 12f, StrokeCap.Round)
    if (p > 1f) drawLine(Color.White.copy(alpha = alpha), tip,
        tip + (right - tip) * (p - 1f), 12f, StrokeCap.Round)
}

private fun DrawScope.goldenDot(position: Offset, scale: Float = 1f, alpha: Float = 1f, glow: Float = 0f) {
    if (glow > 0f) drawCircle(Gold.copy(alpha = .15f * glow), 11f * scale, position)
    drawCircle(Gold.copy(alpha = alpha), 6.5f * scale, position)
}

@Composable
internal fun LumosIgnitionMark(progress: State<Float>, modifier: Modifier = Modifier, tileSize: Dp = 104.dp) {
    Canvas(modifier.size(tileSize * 1.8f).semantics { contentDescription = "AniLumos" }) {
        val p = progress.value
        val tile = lumosPhase(p, 0f, .22f)
        val trace = lumosPhase(p, .08f, .49f)
        val settle = lumosPhase(p, .49f, .65f)
        val ripple = lumosPhase(p, .54f, .94f)
        val shine = lumosPhase(p, .55f, .9f)
        val dotPosition = when {
            p < .08f -> Offset(68f, 114f)
            trace < .5f -> Offset(68f, 114f) + (Offset(90f, 66f) - Offset(68f, 114f)) * (trace * 2f)
            trace < 1f -> Offset(90f, 66f) + (Offset(112f, 114f) - Offset(90f, 66f)) * ((trace - .5f) * 2f)
            else -> Offset(112f, 114f) + (RestDot - Offset(112f, 114f)) * settle
        }
        normalized {
            if (ripple > 0f && ripple < 1f) {
                drawCircle(Purple.copy(alpha = .28f * (1f - ripple)),
                    48f + 38f * ripple, OrbitCenter, style = Stroke(1.3f))
            }
            val pulse = sin(ripple * PI).toFloat().coerceAtLeast(0f)
            if (pulse > 0f) drawCircle(
                Brush.radialGradient(listOf(Purple.copy(alpha = .24f * pulse), Color.Transparent),
                    center = OrbitCenter, radius = 89f),
                radius = 89f, center = OrbitCenter,
            )
            val scale = .94f + .06f * tile + .025f * pulse
            withTransform({ scale(scale, scale, pivot = OrbitCenter) }) {
                brandTile(tile)
                brandTrace(trace)
                if (p >= .08f) goldenDot(dotPosition, .85f + .15f * settle, glow = 1f - settle)
                if (shine > 0f && shine < 1f) {
                    val clip = Path().apply { addRoundRect(RoundRect(Rect(40f, 40f, 140f, 140f), CornerRadius(22f))) }
                    clipPath(clip) {
                        val x = 10f + 155f * shine
                        drawLine(Color.White.copy(alpha = .11f * sin(shine * PI).toFloat()),
                            Offset(x - 32f, 40f), Offset(x + 32f, 140f), 15f)
                    }
                }
            }
        }
    }
}

/**
 * Full-screen loading only. One dot, one draw node, no assets or network.
 * The frame clock and coroutine are cancelled with the loading composition.
 */
@Composable
fun LumosOrbitIndicator(modifier: Modifier = Modifier, tileSize: Dp = 88.dp, loading: Boolean = true, onReturned: () -> Unit = {}) {
    val enabled = rememberLumosMotionEnabled()
    val emerge = remember { Animatable(0f) }
    val turn = remember { Animatable(0f) }
    val returning = remember { Animatable(0f) }
    val latestOnReturned = rememberUpdatedState(onReturned)
    LaunchedEffect(enabled, loading) {
        if (!loading) {
            val leftLogo = emerge.value > .01f
            if (enabled && leftLogo) {
                returning.animateTo(1f, tween(LumosOrbitReturnMillis, easing = FastOutSlowInEasing))
                // Let the fully restored mark be drawn before its parent starts fading.
                withFrameNanos { }
            } else returning.snapTo(1f)
            latestOnReturned.value()
            return@LaunchedEffect
        }
        returning.snapTo(0f)
        emerge.snapTo(0f)
        turn.snapTo(0f)
        if (!enabled) return@LaunchedEffect
        emerge.animateTo(1f, tween(LumosOrbitExitMillis, easing = FastOutSlowInEasing))
        while (isActive) {
            // Re-check the platform switch so disabling motion during a load cannot busy-loop.
            if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) {
                emerge.snapTo(0f)
                turn.snapTo(0f)
                break
            }
            turn.snapTo(0f)
            turn.animateTo(1f, tween(LumosOrbitPeriodMillis, easing = LinearEasing))
            // On devices that change duration scale mid-animation, also avoid a tight loop.
            delay(1)
        }
    }
    Canvas(modifier.size(tileSize * 1.8f).semantics { contentDescription = "Loading" }) {
        val e = emerge.value
        val t = turn.value
        val r = returning.value
        normalized {
            brandTile()
            brandTrace(1f)
            if (e >= 1f && r < 1f) {
                // Short continuous trail, not a second yellow dot.
                val angle = 90f + 360f * t
                for (i in 0 until 8) {
                    drawArc(
                        color = Purple.copy(alpha = (.05f + .045f * i) * (1f - r)),
                        startAngle = angle - 96f + i * 12f, sweepAngle = 12.5f, useCenter = false,
                        topLeft = Offset(18f, 18f), size = Size(144f, 144f),
                        style = Stroke(1.2f + .12f * i, cap = StrokeCap.Round),
                    )
                }
            }
            goldenDot(lumosReturnPosition(e, t, r), glow = (if (e >= 1f) 1f else e) * (1f - r))
        }
    }
}
