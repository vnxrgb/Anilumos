package com.anilili.manga

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.anilili.ui.adaptive.LocalAppDeviceProfile
import com.anilili.ui.components.AnililiWordmark
import com.anilili.ui.tour.TourTarget
import com.anilili.ui.tour.tourTarget
import com.anilili.ui.components.glassRimColor
import com.anilili.ui.dialogs.popupGlass
import com.anilili.ui.dialogs.rememberPopupBackdrop

enum class ContentMode { ANIME, MANGA }
enum class MangaSection { HOME, BROWSE, LIBRARY, DOWNLOADS }

val LocalContentMode = staticCompositionLocalOf { ContentMode.ANIME }
val LocalSelectContentMode = staticCompositionLocalOf<(ContentMode) -> Unit> { {} }
val LocalContentModeSwitchEnabled = staticCompositionLocalOf { false }
internal val LocalOpenMangaDetails = staticCompositionLocalOf<((Int) -> Unit)?> { null }
internal val LocalOpenAnimeDetails = staticCompositionLocalOf<((Int) -> Unit)?> { null }

@Composable
fun ContentModeWordmark(textColor: Color, modifier: Modifier = Modifier) {
    if (!LocalContentModeSwitchEnabled.current) {
        AnililiWordmark(modifier.height(30.dp), textColor = textColor)
        return
    }
    val selected = LocalContentMode.current
    val select = LocalSelectContentMode.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }
    val tablet = LocalAppDeviceProfile.current.isTablet
    val shape = RoundedCornerShape(28.dp)
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "contentModeMenuArrow",
    )
    Box(modifier) {
        Row(
            Modifier.tourTarget(TourTarget.CONTENT_SWITCH).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClickLabel = "Switch between Anime and Manga") {
                    expanded = true
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            AnililiWordmark(Modifier.height(30.dp), textColor = textColor)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null,
                tint = textColor.copy(alpha = .78f), modifier = Modifier.size(18.dp).rotate(arrowRotation))
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(0.dp, 4.dp),
            shape = shape,
            containerColor = Color.Transparent,
            tonalElevation = 0.dp,
            shadowElevation = 6.dp,
        ) {
            // DropdownMenu owns the anchor, safe window positioning, dismissal and reveal animation.
            // Popups are separate windows: use the existing sampled glass backdrop rather than
            // recording another optical layer. Without a sample, keep an opaque theme surface.
            val backdrop = rememberPopupBackdrop()
            val colors = MaterialTheme.colorScheme
            val surface = colors.surfaceContainerHigh
            val light = surface.luminance() > .5f
            val tint = Brush.verticalGradient(
                if (backdrop == null) listOf(surface, surface)
                else listOf(
                    surface.copy(alpha = if (light) .85f else .76f),
                    surface.copy(alpha = if (light) .76f else .66f),
                ),
            )
            Column(
                Modifier.width(if (tablet) 216.dp else 184.dp)
                    .clip(shape)
                    .popupGlass(backdrop)
                    .background(tint, shape)
                    .border(1.dp, glassRimColor().copy(alpha = if (backdrop != null) .26f else .15f), shape)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ContentMode.entries.forEach { mode ->
                    val active = mode == selected
                    val label = if (mode == ContentMode.ANIME) "Anime" else "Manga"
                    DropdownMenuItem(
                        text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                        leadingIcon = {
                            Icon(if (mode == ContentMode.ANIME) Icons.Default.PlayArrow else Icons.Default.MenuBook,
                                contentDescription = null, tint = colors.onSurface, modifier = Modifier.size(22.dp))
                        },
                        trailingIcon = {
                            if (active) Icon(Icons.Default.Check, contentDescription = null,
                                tint = colors.primary, modifier = Modifier.size(20.dp))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.heightIn(min = if (tablet) 56.dp else 48.dp)
                            .clip(CircleShape)
                            .background(if (active) colors.primary.copy(alpha = if (light) .16f else .22f) else Color.Transparent)
                            .then(if (active) Modifier.border(.5.dp, colors.primary.copy(alpha = .34f), CircleShape) else Modifier)
                            .semantics { this.selected = active },
                        onClick = {
                            expanded = false
                            if (!active) {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                select(mode)
                            }
                        },
                    )
                }
            }
        }
    }
}
