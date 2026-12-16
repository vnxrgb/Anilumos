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
    var settling by mutableStateOf(false)
        private set
    val moving: Boolean get() = direction != 0
    val target: Int get() = (current + direction).coerceIn(0, (count - 1).coerceAtLeast(0))

    fun begin(step: Int): Boolean {
        if (moving || settling || step !in listOf(-1, 1) || current + step !in 0 until count) return false
        direction = step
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
    onEmptyTap: () -> Unit,
    page: @Composable (group: Int, left: Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val emptyTap by rememberUpdatedState(onEmptyTap)
    val dragModifier = Modifier.pointerInput(state, rtl) {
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
                        if (!correctHalf || !state.begin(step)) break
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
        // Preserve a separate, stationary physical slot on each side.
        @Composable
        fun Sheet(left: Boolean, group: Int, rotating: Boolean = false, angle: Float = 0f) {
            val w = if (left) leftWidth else rightWidth
            val x = if (left) 0.dp else leftWidth + gap
            Box(
                Modifier.offset(x = x).width(w).fillMaxHeight()
                    .then(if (rotating) Modifier.graphicsLayer {
                        transformOrigin = TransformOrigin(if (left) 1f else 0f, .5f)
                        rotationY = angle
                        cameraDistance = (size.width * 3f).coerceAtLeast(1f)
                        clip = false
                    } else Modifier)
                    .background(background)
                    .then(if (rotating) Modifier.drawWithContent {
                        drawContent()
                        val strength = (.30f * sin(p * Math.PI).toFloat()).coerceIn(0f, .30f)
                        val shades = listOf(Color.Black.copy(alpha = strength), Color.White.copy(alpha = strength * .30f), Color.Transparent)
                        drawRect(Brush.horizontalGradient(if (left) shades.reversed() else shades))
                    } else Modifier)
                    .pointerInput(Unit) { detectTapGestures { emptyTap() } },
                contentAlignment = Alignment.Center,
            ) { key(group, left) { page(group, left) } }
        }
        if (!moving) {
            Sheet(true, state.current)
            Sheet(false, state.current)
        } else {
            Sheet(true, if (fromLeft) target else state.current)
            Sheet(false, if (fromLeft) state.current else target)
            val sign = if (fromLeft) 1f else -1f
            if (p < .5f) Sheet(fromLeft, state.current, true, sign * 180f * p)
            else Sheet(!fromLeft, target, true, -sign * 180f * (1f - p))
        }
    }
}
