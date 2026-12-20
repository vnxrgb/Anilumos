package com.anilili.ui.watch.together

import kotlin.math.roundToLong

private const val BASE_COMMENT_MILLIS = 6_500L

/**
 * Short messages keep their familiar travel time; longer, wider lines get more reading time.
 * A line as wide as the viewport takes twice as long, keeping speed close to constant.
 * Entirely independent of refresh rate, display density, and system animation duration scale.
 */
internal fun floatingCommentDurationMillis(viewportWidthPx: Int, commentWidthPx: Int): Long {
    val widthFraction = (commentWidthPx.coerceAtLeast(0).toDouble() / viewportWidthPx.coerceAtLeast(1))
        .coerceIn(0.0, 1.0)
    return BASE_COMMENT_MILLIS + (BASE_COMMENT_MILLIS * widthFraction).roundToLong()
}

/** Calculate linear travel from the elapsed monotonic frame time, never the number of frames. */
internal fun floatingCommentProgress(elapsedNanos: Long, durationMillis: Long): Float =
    (elapsedNanos.coerceAtLeast(0).toDouble() / (durationMillis.coerceAtLeast(1) * 1_000_000.0))
        .coerceIn(0.0, 1.0).toFloat()
