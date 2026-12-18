package com.anilili.manga

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** A fold is window-relative. Keep a real hinge clear, not just a decorative center seam. */
internal data class ReaderBookPanes(val leftWeight: Float, val rightWeight: Float, val gapPx: Float, val hingeAware: Boolean)

internal fun readerBookPanes(width: Float, hingeLeft: Float?, hingeRight: Float?, padding: Float, gap: Float): ReaderBookPanes {
    val usable = (width - 2f * padding).coerceAtLeast(1f)
    if (hingeLeft != null && hingeRight != null && hingeRight >= hingeLeft) {
        val left = hingeLeft - padding
        val right = width - padding - hingeRight
        if (left >= usable * .18f && right >= usable * .18f) {
            return ReaderBookPanes(left / usable, right / usable, hingeRight - hingeLeft, true)
        }
    }
    return ReaderBookPanes(1f, 1f, gap.coerceIn(0f, usable * .2f), false)
}

internal fun readerBookIsSpread(widthDp: Float, heightDp: Float, hingeAware: Boolean): Boolean =
    if (hingeAware) widthDp >= 440f else widthDp >= 600f && (widthDp > heightDp || widthDp >= 720f)

/** Keep the direction stable even when Pager changes currentPage halfway through a drag. */
internal fun readerCurlTravel(current: Int, offset: Float, settled: Int): Float =
    (current - settled + offset).coerceIn(-1f, 1f)

internal data class ReaderCurlGeometry(val edge: Float, val band: Float, val bend: Float)

internal fun readerCurlGeometry(progress: Float, double: Boolean): ReaderCurlGeometry {
    val p = progress.coerceIn(0f, 1f)
    val wave = sin(p * PI).toFloat().coerceAtLeast(0f)
    return ReaderCurlGeometry(1f - p, wave * if (double) .085f else .16f, wave * .07f)
}

/** Instant mode consumes only ordinary one-finger page swipes; the image still owns zoom/pan. */
internal fun Modifier.readerInstantSwipe(vertical: Boolean, reverse: Boolean, turn: (Int) -> Unit): Modifier =
    pointerInput(vertical, reverse) {
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            var captured = false
            var distance = 0f
            do {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) break
                val change = event.changes.firstOrNull { it.id == first.id } ?: break
                val delta = change.position - first.position
                val along = if (vertical) delta.y else delta.x
                val across = if (vertical) delta.x else delta.y
                if (change.isConsumed && change.position != change.previousPosition) break
                if (!captured && abs(along) > viewConfiguration.touchSlop && abs(along) > abs(across)) captured = true
                if (captured) {
                    distance = along
                    change.consume()
                }
                if (!change.pressed) {
                    if (captured && abs(distance) >= viewConfiguration.touchSlop * 2f) {
                        val direction = if (distance < 0f) 1 else -1
                        turn(if (!vertical && reverse) -direction else direction)
                    }
                    break
                }
            } while (event.changes.any { it.pressed })
        }
    }
