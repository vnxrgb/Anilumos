package com.anilili.ui.adaptive

/** Decide from usable window constraints rather than the hardware's nominal screen size. */
internal fun tabletWatchTwoPane(width: Float, height: Float, tablet: Boolean): Boolean =
    tablet && width >= 900f && height >= 360f && width > height

/** A details pane beside the video must not inherit the full tablet's episode column count. */
internal fun tabletEpisodeColumns(width: Float): Int =
    ((width - 32f + 8f) / 56f).toInt().coerceIn(3, 6)
