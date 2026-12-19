package com.anilili.ui.components

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.sqrt

/**
 * One spatially sampled artwork field for the complete page, independent of the player.
 * The previous colours stay visible while a new artwork loads.
 */
@Composable
internal fun ImmersiveArtworkAmbient(
    artwork: String?,
    fallback: Color,
    modifier: Modifier,
    imageLoader: ImageLoader,
) {
    val context = LocalContext.current
    var target by remember { mutableStateOf(List(6) { fallback }) }
    LaunchedEffect(artwork, fallback, imageLoader) {
        if (artwork.isNullOrBlank()) {
            target = List(6) { fallback }
            return@LaunchedEffect
        }
        try {
            // Avoid dispatching requests for transient rails during a fast fling.
            delay(120)
            val result = imageLoader.execute(
                ImageRequest.Builder(context).data(artwork).size(72, 48).allowHardware(false).build()
            ) as? SuccessResult ?: return@LaunchedEffect
            val bitmap = (result.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
            target = withContext(Dispatchers.Default) {
                val w = bitmap.width
                val h = bitmap.height
                List(6) { region ->
                    val column = region % 3
                    val row = region / 3
                    var red = 0f
                    var green = 0f
                    var blue = 0f
                    var total = 0f
                    for (y in (row * h / 2) until ((row + 1) * h / 2) step 2)
                        for (x in (column * w / 3) until ((column + 1) * w / 3) step 2) {
                            val p = bitmap.getPixel(x, y)
                            if ((p ushr 24) < 128) continue
                            val r = ((p ushr 16) and 255) / 255f
                            val g = ((p ushr 8) and 255) / 255f
                            val b = (p and 255) / 255f
                            val weight = .5f + maxOf(r, g, b) - minOf(r, g, b)
                            red += r * r * weight
                            green += g * g * weight
                            blue += b * b * weight
                            total += weight
                        }
                    if (total == 0f) fallback else Color(
                        sqrt(red / total).coerceIn(0f, 1f),
                        sqrt(green / total).coerceIn(0f, 1f),
                        sqrt(blue / total).coerceIn(0f, 1f),
                    )
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep the previous field when an artwork request fails.
        }
    }
    val animated = (0 until 6).map { index ->
        animateColorAsState(target[index], tween(500), label = "artworkAmbientRegion-$index")
    }
    val lightPage = MaterialTheme.colorScheme.background.luminance() > .5f
    Box(modifier.drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val strength = if (lightPage) .26f else .57f
        val radius = maxOf(size.width * .69f, size.height * .52f)
        // Keep the underlying theme visible while blending six independent colour regions.
        for (region in 0 until 6) {
            val color = animated[region].value
            val column = region % 3
            val row = region / 3
            val alpha = color.alpha * strength * if (row == 0) .82f else .58f
            drawRect(
                Brush.radialGradient(
                    0f to color.copy(alpha = alpha),
                    .45f to color.copy(alpha = alpha * .58f),
                    1f to Color.Transparent,
                    center = Offset(size.width * (.08f + column * .42f), size.height * if (row == 0) .03f else .68f),
                    radius = radius,
                ),
            )
        }
    })
}
