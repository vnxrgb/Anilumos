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

/**
 * Pager remains the sole swipe/settling engine. Pin the incoming page under the outgoing
 * paper, reveal it along a curved edge and shade the folded paper. No screenshot, per-frame
 * bitmap or second image decoder is allocated. Cancelling a drag reverses the same geometry.
 */
@Composable
internal fun ReaderCurlPage(
    pager: PagerState,
    index: Int,
    reverse: Boolean,
    backdrop: Color,
    double: Boolean,
    content: @Composable () -> Unit,
) {
    val target by remember(pager) {
        derivedStateOf {
            val travel = readerCurlTravel(pager.currentPage, pager.currentPageOffsetFraction, pager.settledPage)
            when {
                travel > .001f -> pager.settledPage + 1
                travel < -.001f -> pager.settledPage - 1
                else -> pager.settledPage
            }.coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0))
        }
    }
    val outgoing = index == pager.settledPage
    val visible = outgoing || index == target
    Box(
        Modifier.fillMaxSize()
            .zIndex(if (outgoing) 2f else if (visible) 1f else 0f)
            .graphicsLayer {
                // Pager physically translates its children; cancel that offset only while
                // showing a sheet. The native pager continues to own hit testing and progress.
                val logicalOffset = index - pager.currentPage - pager.currentPageOffsetFraction
                translationX = -logicalOffset * size.width * if (reverse) -1f else 1f
                alpha = if (visible) 1f else 0f
            }
            .drawWithContent {
                if (!visible) return@drawWithContent
                if (!outgoing) {
                    drawRect(backdrop)
                    drawContent()
                    return@drawWithContent
                }
                val travel = readerCurlTravel(pager.currentPage, pager.currentPageOffsetFraction, pager.settledPage)
                val progress = abs(travel)
                if (progress <= .001f || size.width <= 0f || size.height <= 0f) {
                    drawContent()
                    return@drawWithContent
                }
                val right = (travel > 0f) != reverse
                val geometry = readerCurlGeometry(progress, double)
                val edge = geometry.edge * size.width
                val band = geometry.band * size.width
                val bend = geometry.bend * size.width
                val height = size.height
                fun x(value: Float) = if (right) value else size.width - value
                val front = Path().apply {
                    moveTo(x(0f), 0f)
                    lineTo(x(edge), 0f)
                    quadraticTo(x(edge + bend), height * .52f, x(edge - bend * .36f), height)
                    lineTo(x(0f), height)
                    close()
                }
                // Underlying artwork is the actual adjacent page. The front has a curved edge;
                // the narrow visible reverse of the turning sheet has its own paper lighting.
                clipPath(front) {
                    drawRect(backdrop)
                    this@drawWithContent.drawContent()
                    val start = x((edge - band * .75f).coerceAtLeast(0f))
                    val end = x(edge + bend)
                    if (abs(end - start) > .5f) {
                        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .27f)),
                            startX = start, endX = end))
                    }
                }
                val shadow = Path().apply {
                    moveTo(x(edge), 0f)
                    quadraticTo(x(edge + bend + band * .65f), height * .52f, x(edge - bend * .36f + band * .45f), height)
                    lineTo(x(edge - bend * .36f), height)
                    quadraticTo(x(edge + bend), height * .52f, x(edge), 0f)
                    close()
                }
                if (band > .5f) {
                    drawPath(shadow, Brush.horizontalGradient(listOf(Color.Black.copy(alpha = .25f), Color.Transparent),
                        startX = x(edge), endX = x(edge + band + bend)))
                    val paper = Path().apply {
                        moveTo(x(edge), 0f)
                        quadraticTo(x(edge + bend), height * .52f, x(edge - bend * .36f), height)
                        quadraticTo(x(edge - band - bend * .25f), height * .72f, x(edge - band), height * .20f)
                        quadraticTo(x(edge - band * .65f), height * .04f, x(edge), 0f)
                        close()
                    }
                    drawPath(paper, Brush.horizontalGradient(
                        listOf(Color(0xFF97928C), Color(0xFFF0EEE9), Color(0xFFD0CBC4)),
                        startX = x(edge - band), endX = x(edge + bend)))
                }
            },
    ) { content() }
}
