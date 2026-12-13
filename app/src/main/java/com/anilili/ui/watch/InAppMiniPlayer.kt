package com.anilili.ui.watch

import android.view.LayoutInflater
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.anilili.data.library.LibraryStore
import com.anilili.playback.PlaybackService
import com.anilili.ui.nav.Routes
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class MiniEpisode(
    val animeId: Int, val provider: String, val category: String,
    val episode: String, val number: Double, val streamId: String,
)

/** Holds only an episode identity, not a View, Activity, or second player. */
internal object InAppMiniPlayer {
    private val _episode = mutableStateOf<MiniEpisode?>(null)
    val episode: State<MiniEpisode?> = _episode

    fun minimize(episode: MiniEpisode): Boolean {
        val player = PlaybackService.localPlayerForMiniPlayer() ?: return false
        if (player.currentMediaItem?.mediaId != episode.streamId ||
            player.playbackState != Player.STATE_READY) return false
        _episode.value = episode
        return true
    }

    fun owns(streamId: String?): Boolean =
        streamId != null && _episode.value?.streamId == streamId

    fun save(episode: MiniEpisode, player: Player) {
        if (player.currentMediaItem?.mediaId == episode.streamId && player.duration > 0)
            LibraryStore.updateProgress(episode.animeId, episode.number,
                player.currentPosition.coerceAtLeast(0), player.duration)
    }

    fun close(pause: Boolean = true) {
        val current = _episode.value ?: return
        _episode.value = null
        PlaybackService.localPlayerForMiniPlayer()?.takeIf {
            it.currentMediaItem?.mediaId == current.streamId
        }?.let {
            save(current, it)
            if (pause) PlaybackService.pauseActivePlayback()
        }
    }

    fun expand(): String? {
        val current = _episode.value ?: return null
        val player = PlaybackService.localPlayerForMiniPlayer()?.takeIf {
            it.currentMediaItem?.mediaId == current.streamId
        }
        val route = Routes.watchFrom(current.animeId, current.provider, current.category,
            current.episode, player?.currentPosition)
        close(pause = false)
        return route
    }
}

/** Small texture surface; the full player's ambient sampler is not mounted here. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun InAppMiniPlayerHost(bottomSpace: Dp, onExpand: (String) -> Unit, modifier: Modifier = Modifier) {
    val episode by InAppMiniPlayer.episode
    val current = episode ?: return
    var player by remember(current) { mutableStateOf<Player?>(null) }
    var playing by remember(current) { mutableStateOf(false) }
    var progress by remember(current) { mutableFloatStateOf(0f) }
    LaunchedEffect(current) {
        // Wait for the departing full surface to release its video target.
        delay(400)
        var ticks = 0
        while (true) {
            val active = PlaybackService.localPlayerForMiniPlayer()
            if (active == null || active.currentMediaItem?.mediaId != current.streamId) {
                InAppMiniPlayer.close(pause = false)
                break
            }
            player = active
            playing = active.isPlaying
            progress = if (active.duration > 0) (active.currentPosition.toFloat() / active.duration).coerceIn(0f, 1f) else 0f
            if (ticks++ % 10 == 0 || active.playbackState == Player.STATE_ENDED)
                InAppMiniPlayer.save(current, active)
            delay(500)
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding().padding(bottom = bottomSpace + 8.dp)) {
        val width = (maxWidth * .55f).coerceIn(140.dp, 320.dp).coerceAtMost(maxWidth)
        val height = width * 9f / 16f
        val density = LocalDensity.current
        val maxX = with(density) { (maxWidth - width).toPx().coerceAtLeast(0f) }
        val maxY = with(density) { (maxHeight - height).toPx().coerceAtLeast(0f) }
        var x by remember(current) { mutableFloatStateOf(1f) }
        var y by remember(current) { mutableFloatStateOf(1f) }
        val shape = RoundedCornerShape(18.dp)
        Box(Modifier.offset { IntOffset((x * maxX).roundToInt(), (y * maxY).roundToInt()) }
            .width(width).height(height).shadow(10.dp, shape).clip(shape)
            .background(Color.Black).border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .45f), shape)) {
            val active = player
            AndroidView(
                factory = { context ->
                    (LayoutInflater.from(context).inflate(com.anilili.R.layout.in_app_mini_player, null) as PlayerView)
                },
                update = { it.player = active },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().pointerInput(maxX, maxY) {
                detectDragGestures { change, drag ->
                    change.consume()
                    if (maxX > 0) x = (x + drag.x / maxX).coerceIn(0f, 1f)
                    if (maxY > 0) y = (y + drag.y / maxY).coerceIn(0f, 1f)
                }
            })
            IconButton(onClick = { InAppMiniPlayer.close() }, modifier = Modifier.align(Alignment.TopEnd).size(40.dp)) {
                Icon(Icons.Default.Close, "Close mini-player", tint = Color.White)
            }
            IconButton(onClick = {
                active?.let { if (it.isPlaying) it.pause() else it.play() }
            }, modifier = Modifier.align(Alignment.Center).size(48.dp).background(Color.Black.copy(alpha = .38f), RoundedCornerShape(50))) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play", tint = Color.White)
            }
            IconButton(onClick = { InAppMiniPlayer.expand()?.let(onExpand) }, modifier = Modifier.align(Alignment.BottomEnd).size(40.dp)) {
                Icon(Icons.Default.Fullscreen, "Expand mini-player", tint = Color.White)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
                color = MaterialTheme.colorScheme.primary, trackColor = Color.White.copy(alpha = .24f))
        }
    }
}
