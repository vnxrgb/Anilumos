package com.anilili.ui.adaptive

/** Keep normal single Up presses and all other keys in their existing navigation paths. */
internal enum class TvHomeUpAction { PASS, CONSUME, TOP }

internal fun tvHomeUpAction(released: Boolean, repeatCount: Int, heldMs: Long, canceled: Boolean = false): TvHomeUpAction =
    when {
        canceled -> TvHomeUpAction.PASS
        released && heldMs >= 500L -> TvHomeUpAction.TOP
        !released && repeatCount > 0 -> TvHomeUpAction.CONSUME
        else -> TvHomeUpAction.PASS
    }
