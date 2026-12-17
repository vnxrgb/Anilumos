package com.anilili.ui.components

import com.anilili.ui.adaptive.LocalAppDeviceProfile
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import com.anilili.ui.tour.TourTarget
import com.anilili.ui.tour.tourTarget

import android.os.Build
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import com.anilili.data.settings.SettingsStore
import com.anilili.data.settings.GlassMaterial
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anilili.ui.nav.Routes
import com.anilili.ui.theme.LocalMidnightAccent
import com.anilili.ui.theme.Midnight

/** One destination; the label remains available to accessibility services. */
@Immutable
data class FloatingNavItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

/** The capsule's one height; scrolling no longer changes it. */
val FloatingNavBarExpandedHeight = 52.dp
val FloatingNavBarMargin = 9.dp
val TabletNavRailWidth = 92.dp
val TabletNavBarExpandedHeight = 68.dp

/** An idle icon's slot: the 48dp touch minimum, so the rest is free for the open pill's label. */
private val ItemSize = 48.dp
private val IconSize = 22.dp
private val BarPadding = 3.dp
private val BarShape = RoundedCornerShape(50)

/**
 * A quiet, softly shaded glass surface. The current destination opens into a filled pill carrying
 * its name, so the page is named without a second row of text under every icon; the pill springs
 * open and its neighbours slide aside, which is what makes a tab change read as movement.
 *
 * One fixed height. The bar used to trim to a compact height on a downward scroll and grow back
 * on an upward one, a leftover of the Nuvio-style labelled bar; on this pill design the 4 dp step
 * read only as the bar twitching under the thumb.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun FloatingNavigationBar(
    items: List<FloatingNavItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
    /** The content behind the bar, blurred through it on Android 12+; null keeps painted glass. */
    backdrop: HazeState? = null,
    collapsed: Boolean = false,
    compactRoutes: Set<String> = emptySet(),
) {
    val tablet = LocalAppDeviceProfile.current.isTablet
    val barHeight = if (tablet) TabletNavBarExpandedHeight else FloatingNavBarExpandedHeight
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = bottomInset.coerceAtLeast(0.dp) + FloatingNavBarMargin),
        contentAlignment = Alignment.BottomCenter,
    ) {
        val compact = collapsed && compactRoutes.size == 2
        val fold by animateFloatAsState(
            targetValue = if (compact) 1f else 0f,
            animationSpec = spring(dampingRatio = 1f, stiffness = 280f, visibilityThreshold = .001f),
            label = "dockFold",
        )
        val progress = fold.coerceIn(0f, 1f)
        val glassProgress = progress * progress * (3f - 2f * progress)
        val disappearingAlpha = (1f - progress * 1.4f).coerceIn(0f, 1f)
        val inner = (maxWidth - BarPadding * 2).coerceAtLeast(0.dp)
        val expandedItem = if (items.isEmpty()) ItemSize else inner / items.size
        val compactItem = barHeight.coerceAtMost(inner / 2)
        val widths = items.map { item ->
            val target = if (item.route in compactRoutes) compactItem else 0.dp
            expandedItem + (target - expandedItem) * progress
        }
        // Keep the layout full-width: only the glass surfaces fold, not the
        // coordinate system. The retained destinations travel to opposite edges.
        Box(
            modifier = Modifier.fillMaxWidth().height(barHeight),
            contentAlignment = Alignment.Center,
        ) {
            if (progress < 1f) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight()
                        .graphicsLayer { alpha = 1f - glassProgress }
                        .then(if (tablet) Modifier.clip(BarShape) else Modifier)
                        .opticalGlass(BarShape, enabled = backdrop != null, navigation = true),
                )
            }
            Layout(
                modifier = Modifier.fillMaxWidth().fillMaxHeight()
                    .padding(horizontal = BarPadding)
                    .selectableGroup(),
                content = {
                    items.forEachIndexed { index, item ->
                        val keep = item.route in compactRoutes
                        val width = widths[index]
                        Box(
                            Modifier.fillMaxHeight().clip(BarShape)
                                .graphicsLayer { alpha = if (keep) 1f else disappearingAlpha },
                        ) {
                            if (keep && progress > 0f) {
                                Box(
                                    Modifier.align(Alignment.Center)
                                        .size(compactItem)
                                        .graphicsLayer { alpha = glassProgress }
                                        .then(if (tablet) Modifier.clip(CircleShape) else Modifier)
                                        .opticalGlass(CircleShape, enabled = backdrop != null, navigation = true),
                                )
                            }
                            if (width > 0.dp && (keep || disappearingAlpha > 0f)) {
                                FloatingNavIcon(
                                    item = item,
                                    selected = item.route == selectedRoute,
                                    width = width,
                                    showLabel = floatingNavShowsCaption(expandedItem),
                                    labelProgress = progress,
                                    interactionEnabled = keep || !compact,
                                    onClick = { onSelect(item.route) },
                                    compactProgress = if (keep) progress else 0f,
                                    tablet = tablet,
                                )
                            } else if (width > 0.dp && progress < .98f) {
                                Icon(item.icon, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.align(Alignment.Center).size(IconSize))
                            }
                        }
                    }
                },
            ) { measurables, constraints ->
                val measured = measurables.mapIndexed { index, measurable ->
                    measurable.measure(Constraints.fixed(widths[index].roundToPx().coerceAtLeast(0), constraints.maxHeight))
                }
                val availableWidth = constraints.maxWidth
                val edgeInset = 16.dp.toPx().coerceAtMost((availableWidth - compactItem.toPx() * 2).coerceAtLeast(0f) / 2f)
                val discCenter = compactItem.toPx() / 2f + edgeInset
                layout(availableWidth, constraints.maxHeight) {
                    measured.forEachIndexed { index, placeable ->
                        val expandedCenter = availableWidth * (index + .5f) / items.size
                        val route = items[index].route
                        val compactCenter = when (route) {
                            Routes.HOME -> discCenter
                            Routes.SEARCH -> availableWidth - discCenter
                            else -> availableWidth * .5f
                        }
                        val center = expandedCenter * (1f - progress) + compactCenter * progress
                        placeable.place((center - placeable.width / 2f).roundToInt(), 0,
                            zIndex = if (route in compactRoutes) 1f else 0f)
                    }
                }
            }
        }
    }
}

/** The tablet's vertical version of the phone capsule; never part of the recorded backdrop. */
@Composable
fun FloatingTabletNavigationRail(
    items: List<FloatingNavItem>,
    selectedRoute: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
) {
    BoxWithConstraints(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical))
            .width(TabletNavRailWidth).fillMaxHeight()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        val itemHeight = ((maxHeight - 16.dp) / items.size.coerceAtLeast(1)).coerceIn(52.dp, 68.dp)
        val shape = RoundedCornerShape(50)
        // Draw the rim and elevation explicitly: the reserved gutter can contain only the canvas.
        Box(Modifier.fillMaxWidth().shadow(6.dp, shape, clip = false)
            .opticalGlass(shape, enabled = backdrop != null, navigation = true)
            .clip(shape).border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .14f), shape)) {
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxWidth().selectableGroup().verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items.forEach { item ->
                    Box(Modifier.fillMaxWidth().height(itemHeight), contentAlignment = Alignment.Center) {
                        FloatingNavIcon(item, item.route == selectedRoute, 74.dp, showLabel = true,
                            onClick = { onSelect(item.route) }, tablet = true)
                    }
                }
            }
        }
    }
}

/**
 * A round action floating beside the capsule, in the capsule's own glass, rim and shadow, so it
 * reads as part of the same chrome rather than a Material FAB dropped on top of it. Blurred exactly
 * when the capsule is: with Navigation glass off, or below Android 12, it is the painted glass too.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun FloatingNavDisc(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: HazeState? = null,
    icon: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(FloatingNavDiscSize)
            .opticalGlass(CircleShape, enabled = backdrop != null, navigation = true)
            .clickable(onClickLabel = contentDescription, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        icon()
    }
}

/**
 * On extremely narrow split-screen windows labels lose their slot before icons do.
 * Accessibility semantics still contain the full destination name.
 */
internal fun floatingNavShowsCaption(itemWidth: Dp): Boolean = itemWidth >= 58.dp

/** A touch under the capsule's 58dp, so the disc reads as its companion rather than its rival. */
val FloatingNavDiscSize = 48.dp

/**
 * Fixed-width navigation destination. Icons remain visible in every state, with a
 * small caption below; a translucent capsule highlights the selected tab without
 * forcing neighbouring items to shift as they did in the expanding-label version.
 */
@Composable
private fun FloatingNavIcon(
    item: FloatingNavItem,
    selected: Boolean,
    width: Dp,
    showLabel: Boolean,
    onClick: () -> Unit,
    compactProgress: Float = 0f,
    labelProgress: Float = 0f,
    interactionEnabled: Boolean = true,
    tablet: Boolean = false,
) {
    val iconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 1f else .86f)
    val shape = RoundedCornerShape(50)
    // A persistent, animated neutral selection wash; accent is reserved for the soft rim.
    val selectionAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "navSelectionWash",
    )
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                enabled = interactionEnabled,
                role = Role.Tab,
                onClick = onClick,
            )
            .then(when (item.label.lowercase()) {
                "home" -> Modifier.tourTarget(TourTarget.NAV_HOME)
                "my list" -> Modifier.tourTarget(TourTarget.NAV_LIST)
                "browse" -> Modifier.tourTarget(TourTarget.NAV_BROWSE)
                "downloads" -> Modifier.tourTarget(TourTarget.NAV_DOWNLOADS)
                "profile" -> Modifier.tourTarget(TourTarget.NAV_PROFILE)
                else -> Modifier
            })
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = if (tablet) 4.dp else 7.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .09f * selectionAlpha * (1f - compactProgress)))
                .padding(vertical = 1.dp),
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size((if (tablet) 26.dp else IconSize) + 4.dp * compactProgress),
            )
            if (showLabel && labelProgress < 1f) {
                val captionFraction = (1f - labelProgress * 1.6f).coerceIn(0f, 1f)
                Box(Modifier.height((if (tablet) 17.dp else 13.dp) * captionFraction).clip(shape)
                    .graphicsLayer { alpha = captionFraction }) {
                Text(
                    text = item.label,
                    color = iconColor,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (tablet) 12.sp else 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
                }
            }
        }
    }
}

/** Critically damped enough not to overshoot the bar's width, soft enough to read as motion. */
private val PillSpring = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
private val PillShape = RoundedCornerShape(50)
private val PillPadding = 14.dp

/** 35dp of pill in the 56dp bar. */
private val PillInset = 10.5.dp
