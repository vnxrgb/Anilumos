package com.anilili.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anilili.ui.adaptive.UnscaledUi

const val LaunchSplashFadeMillis = 220

/** One native brand reveal; the existing intro preference and activity exit still apply. */
@Composable
fun AppLaunchSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    animateFlame: Boolean = true,
) {
    val animate = animateFlame && rememberLumosMotionEnabled()
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    val latestOnFinished = rememberUpdatedState(onFinished)
    LaunchedEffect(animate) {
        if (animate) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(LumosIgnitionMillis, easing = LinearEasing))
        } else {
            progress.snapTo(1f)
        }
        latestOnFinished.value()
    }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        UnscaledUi {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                LumosIgnitionMark(progress.asState())
                Text(
                    "AniLumos",
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.2.sp,
                    modifier = Modifier.graphicsLayer {
                        val reveal = lumosPhase(progress.value, .5f, .86f)
                        alpha = reveal
                        translationY = (1f - reveal) * 5.dp.toPx()
                    },
                )
            }
        }
    }
}
