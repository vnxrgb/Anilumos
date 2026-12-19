package com.anilili.ui.watch

/** The classic field retains its old appearance, while lowering the capture rate to save power. */
internal fun ambientSampleInterval(performance: Boolean, isTv: Boolean, constrained: Boolean): Long =
    when {
        constrained && performance -> 900L
        constrained -> 450L
        performance && isTv -> 900L
        performance -> 400L
        isTv -> 250L
        else -> 100L
    }

/** Preserve the full light field until the scene needs a legibility cover. */
internal fun immersiveAmbientAlpha(strength: Float, readabilityCover: Float): Float =
    minOf(strength.coerceIn(0f, 1f), 1f - readabilityCover.coerceIn(0f, 1f))
