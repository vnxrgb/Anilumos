package com.anilili.manga

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

/** Physical slots are always left/right; reading direction controls which sheet turns. */
internal fun readerBookPage(pages: List<Int>, left: Boolean, rtl: Boolean, reverse: Boolean, cover: Boolean): Int? {
    if (pages.size >= 2) return pages[if (left xor rtl xor reverse) 0 else 1]
    if (pages.isEmpty()) return null
    val onLeft = if (cover) rtl xor reverse else !rtl xor reverse
    return pages.first().takeIf { left == onLeft }
}

internal fun readerBookMovesLeft(direction: Int, rtl: Boolean): Boolean = (direction < 0) xor rtl

/** One committed spread; a drag is temporary until its settling animation finishes. */
internal class ReaderBookTurnState(initial: Int, private val count: Int) {
    var current by mutableIntStateOf(initial.coerceIn(0, (count - 1).coerceAtLeast(0)))
        private set
    var direction by mutableIntStateOf(0)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var grabY by mutableFloatStateOf(.5f)
        private set
    var settling by mutableStateOf(false)
        private set
    val moving: Boolean get() = direction != 0
    val target: Int get() = (current + direction).coerceIn(0, (count - 1).coerceAtLeast(0))

    fun begin(step: Int, touchY: Float = .5f): Boolean {
        if (moving || settling || step !in listOf(-1, 1) || current + step !in 0 until count) return false
        direction = step
        grabY = touchY.coerceIn(0f, 1f)
        progress = 0f
        return true
    }

    fun drag(value: Float) {
        if (moving && !settling) progress = value.coerceIn(0f, 1f)
    }

    suspend fun finish(commit: Boolean) {
        if (!moving || settling) return
        settling = true
        try {
            val end = if (commit) 1f else 0f
            animate(progress, end, animationSpec = tween(durationMillis = (100 + abs(end - progress) * 260).toInt(), easing = FastOutSlowInEasing)) { value, _ ->
                progress = value.coerceIn(0f, 1f)
            }
            if (commit) current = target
        } finally {
            direction = 0
            progress = 0f
            settling = false
        }
    }

    suspend fun goTo(index: Int) {
        val next = index.coerceIn(0, count - 1)
        if (moving || settling || next == current) return
        val step = next - current
        if (abs(step) == 1 && begin(step)) finish(true) else current = next
    }
}

/**
 * Separate page surfaces, with the outgoing sheet on the fore-edge side and its real reverse
 * (the opposite page of the next spread) on the other side of the spine. The uncovered page
 * changes under the moving sheet, while the other page stays stationary until covered.
 */
@Composable
internal fun ReaderBookTurn(
    state: ReaderBookTurnState,
    rtl: Boolean,
    modifier: Modifier,
    gap: Dp,
    leftWeight: Float,
    rightWeight: Float,
    background: Color,
    canTurn: Boolean = true,
    scale: ReaderScale,
    filter: FloatArray?,
    bitmapFor: (group: Int, left: Boolean) -> Bitmap?,
    onEmptyTap: () -> Unit,
    page: @Composable (group: Int, left: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val emptyTap by rememberUpdatedState(onEmptyTap)
    val dragModifier = if (!canTurn) Modifier else Modifier.pointerInput(state, rtl) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            var captured = false
            var step = 0
            var initial = 0f
            try {
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } > 1) break
                    val change = event.changes.firstOrNull { it.id == first.id } ?: break
                    if (change.isConsumed && change.position != change.previousPosition) break
                    val dx = change.position.x - first.position.x
                    val dy = change.position.y - first.position.y
                    if (!captured && change.pressed && abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                        step = if ((dx < 0f) xor rtl) 1 else -1
                        val movingLeft = readerBookMovesLeft(step, rtl)
                        // Grab the outer half of the appropriate physical sheet.
                        val correctHalf = if (movingLeft) first.position.x <= size.width / 2f else first.position.x >= size.width / 2f
                        if (!correctHalf || !state.begin(step, first.position.y / size.height.coerceAtLeast(1))) break
                        captured = true
                        initial = dx
                    }
                    if (captured) {
                        val directed = (dx - initial) * if ((step > 0) xor rtl) -1f else 1f
                        state.drag(directed / (size.width * .48f).coerceAtLeast(1f))
                        change.consume()
                    }
                    if (!change.pressed) {
                        if (captured) {
                            val commit = state.progress >= .30f
                            captured = false
                            scope.launch { state.finish(commit) }
                        }
                        break
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                if (captured) scope.launch { state.finish(false) }
            }
        }
    }
    BoxWithConstraints(modifier.then(dragModifier).clipToBounds()) {
        val total = (maxWidth - gap).coerceAtLeast(1.dp)
        val leftWidth = total * (leftWeight / (leftWeight + rightWeight).coerceAtLeast(.001f))
        val rightWidth = total - leftWidth
        val moving = state.moving
        val fromLeft = readerBookMovesLeft(state.direction, rtl)
        val target = state.target
        val p = state.progress
        val density = LocalDensity.current
        val leftPx = with(density) { leftWidth.toPx() }
        val rightPx = with(density) { rightWidth.toPx() }
        val gapPx = with(density) { gap.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        // Freeze both textures at the start of a turn. No per-frame bitmap copying.
        val textures = remember(moving, state.current, target, fromLeft, leftPx, rightPx, gapPx, heightPx, scale) {
            if (!moving) null else {
                val front = bitmapFor(state.current, fromLeft)?.let {
                    prepareReaderBookTexture(it, if (fromLeft) leftPx else rightPx, heightPx,
                        if (fromLeft) 0f else leftPx + gapPx, fromLeft, scale)
                }
                val back = bitmapFor(target, !fromLeft)?.let {
                    prepareReaderBookTexture(it, if (fromLeft) rightPx else leftPx, heightPx,
                        if (fromLeft) leftPx + gapPx else 0f, !fromLeft, scale)
                }
                if (front != null && back != null) ReaderBookTextures(front, back) else null
            }
        }
        // Every physical face has one stable identity. Compose both faces throughout
        // the turn; only their visibility/transform changes at the spine.
        val faces = if (moving) listOf(state.current, target).distinct().sorted() else listOf(state.current)
        for (group in faces) for (left in listOf(true, false)) key(group, left) {
            val front = moving && group == state.current && left == fromLeft
            val back = moving && group == target && left != fromLeft
            val rotating = front || back
            val sign = if (fromLeft) 1f else -1f
            val angle = if (front) sign * 180f * p.coerceAtMost(.5f) else if (back) -sign * 180f * (1f - p.coerceAtLeast(.5f)) else 0f
            val visible = !rotating || (front && p < .5f) || (back && p >= .5f)
            val w = if (left) leftWidth else rightWidth
            val x = if (left) 0.dp else leftWidth + gap
            Box(
                Modifier.offset(x = x).width(w).fillMaxHeight().zIndex(if (rotating) 2f else 0f)
                    .graphicsLayer {
                        // Both faces use the same physical spine, even if the hinge has width.
                        val halfGap = gap.toPx() * .5f / size.width.coerceAtLeast(1f)
                        transformOrigin = TransformOrigin(if (left) 1f + halfGap else -halfGap, .5f)
                        rotationY = angle
                        cameraDistance = (size.width * 6f).coerceAtLeast(1f)
                        alpha = if (visible && !(rotating && textures != null)) 1f else 0f
                        clip = false
                    }
                    // Page margins stay transparent: only the image should turn.
                    .then(if (rotating && textures == null) Modifier.drawWithContent {
                        drawContent()
                        val strength = (.20f * sin(p * Math.PI).toFloat()).coerceIn(0f, .20f)
                        val shades = listOf(Color.Black.copy(alpha = strength), Color.Transparent)
                        val bitmap = bitmapFor(group, left)
                        if (bitmap != null) {
                            val rect = readerArtworkRect(Size(bitmap.width.toFloat(), bitmap.height.toFloat()), size, scale, if (left) 1f else 0f)
                            clipRect(rect.left, rect.top, rect.right, rect.bottom) {
                                drawRect(Brush.horizontalGradient(if (left) shades.reversed() else shades))
                            }
                        }
                    } else Modifier)
                    .then(if (!moving && group == state.current) Modifier.pointerInput(Unit) { detectTapGestures { emptyTap() } } else Modifier),
                contentAlignment = Alignment.Center,
            ) { page(group, left) }
        }
        if (textures != null) ReaderBookMesh(textures, fromLeft, p, state.grabY, filter, Modifier.matchParentSize().zIndex(3f))
    }
}
