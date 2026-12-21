package com.anilili.ui.watch.together

import android.view.KeyEvent

/** Media buttons may arrive through either Compose or MediaSession. Both paths use
 * the same room permissions. Cleared on player disposal to restore normal playback. */
internal object TvPartyMediaKeys {
    var handler: ((Int) -> Unit)? = null
    fun consume(event: KeyEvent): Boolean {
        val handle = handler ?: return false
        if (!isTransport(event.keyCode)) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) handle(event.keyCode)
        return true
    }

    fun isTransport(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK,
        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_STOP -> true
        else -> false
    }
}
