package com.anilili.ui.watch

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Only a physical phone owns orientation. Wide landscape phone windows are not tablets. */
internal fun playerManagesOrientation(smallestWidthDp: Int, isTv: Boolean, multiWindow: Boolean): Boolean =
    !isTv && !multiWindow && smallestWidthDp in 1..599

internal fun playerRequestedOrientation(fullscreen: Boolean): Int =
    if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

@Composable
internal fun PlayerOrientationEffect(
    activity: Activity?,
    fullscreen: Boolean,
    isTv: Boolean,
    inPictureInPicture: Boolean = false,
) {
    val configuration = LocalConfiguration.current
    val smallestWidth = configuration.smallestScreenWidthDp.takeIf { it > 0 }
        ?: minOf(configuration.screenWidthDp, configuration.screenHeightDp)
    val pip = inPictureInPicture || (Build.VERSION.SDK_INT >= 26 && activity?.isInPictureInPictureMode == true)
    // PiP is technically a multi-window mode; keep the orientation lease in that transition.
    val multiWindow = Build.VERSION.SDK_INT >= 24 && activity?.isInMultiWindowMode == true && !pip
    val manage = activity != null && playerManagesOrientation(smallestWidth, isTv, multiWindow)
    // Own the orientation for the lifetime of this player, not each fullscreen toggle.
    // Releasing it during the rotation itself can restore portrait while the player is fullscreen.
    DisposableEffect(activity, manage) {
        val previous = activity?.requestedOrientation
        onDispose {
            if (manage && activity != null && previous != null) {
                activity.requestedOrientation = previous
            }
            if (!isTv && activity != null) {
                WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    LaunchedEffect(activity, manage, fullscreen, pip) {
        if (manage && activity != null && !pip) {
            val target = playerRequestedOrientation(fullscreen)
            if (activity.requestedOrientation != target) activity.requestedOrientation = target
        }
    }
}
