package com.anilili.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.anilili.ui.theme.appCanvas
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import androidx.compose.ui.graphics.luminance

/**
 * Static companion to the optical floating chrome. Content is inside the recorded
 * source layer, so sampling that layer here would create a feedback loop.
 * Use an even translucent material with a fine uniform rim instead.
 */
@Composable
fun Modifier.glassCard(
    shape: Shape = RoundedCornerShape(22.dp),
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
): Modifier {
    val tv = LocalAppDeviceProfile.current.isTv
    val lightTv = tv && MaterialTheme.colorScheme.surface.luminance() > .5f
    return clip(shape)
        .background(tint.copy(alpha = if (tv) .96f else .78f), shape)
        .border(if (tv) 1.dp else .5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = if (lightTv) .30f else .16f), shape)
}

@Composable
fun glassPanelColor(): Color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (LocalAppDeviceProfile.current.isTv) 1f else .92f)

@Composable
fun glassSelectionColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (LocalAppDeviceProfile.current.isTv) .22f else .14f)

@Composable
fun glassRimColor(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (LocalAppDeviceProfile.current.isTv && MaterialTheme.colorScheme.surface.luminance() > .5f) .34f else .15f)

/** No artificial background blooms; keep existing wallpaper. */
@Composable
fun Modifier.glassAtmosphere(): Modifier = this.appCanvas()
