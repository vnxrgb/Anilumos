package com.anilili.ui.watch

/** A fullscreen action changes geometry, never room membership or playback. */
internal data class WatchFullscreenChange(
    val fullscreen: Boolean,
    val closePanel: Boolean = false,
    val reopenPanel: Boolean = false,
    val returnRoom: String? = null,
    val returnFullscreen: Boolean = false,
)

/**
 * The visible dock always wins the meaning of the expand button. Remember the previous
 * orientation lease so returning to chat never unexpectedly rotates a landscape phone.
 * Only restore the panel if the same room is still active.
 */
internal fun watchFullscreenToggle(
    fullscreen: Boolean,
    partyDocked: Boolean,
    roomCode: String,
    returnRoom: String?,
    returnFullscreen: Boolean,
): WatchFullscreenChange = when {
    partyDocked -> WatchFullscreenChange(
        fullscreen = true,
        closePanel = true,
        returnRoom = roomCode.takeIf { it.isNotEmpty() },
        returnFullscreen = fullscreen,
    )
    fullscreen && returnRoom != null && returnRoom == roomCode -> WatchFullscreenChange(
        fullscreen = returnFullscreen,
        reopenPanel = true,
    )
    else -> WatchFullscreenChange(fullscreen = !fullscreen)
}
