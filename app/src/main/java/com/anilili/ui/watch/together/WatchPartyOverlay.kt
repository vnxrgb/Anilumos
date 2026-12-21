package com.anilili.ui.watch.together

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlin.math.roundToInt

private data class FlyingPartyComment(val chat: PartyChat, val lane: Int)

/**
 * Live-only comments. The relay and chat history remain independent; opening the dock, leaving
 * the room or disabling the toggle removes the overlay and never replays old messages.
 * At most three lanes animate; bursts can be read in the full history instead.
 */
@Composable
internal fun WatchPartyOverlay(
    session: WatchPartySession,
    controlsVisible: Boolean,
    modifier: Modifier = Modifier,
    tvMode: Boolean = false,
) {
    val room = session.ui
    val commentsEnabled = session.floatingComments
    var flying by remember(room.code) { mutableStateOf(emptyList<FlyingPartyComment>()) }
    var draft by remember(room.code) { mutableStateOf("") }
    val composing = !tvMode && session.quickComposerVisible
    val keyboard = LocalSoftwareKeyboardController.current
    val requestFocus = remember { FocusRequester() }
    val ready = room.relays > 0 && (room.hosting || room.hostReady)
    val send: () -> Unit = {
        if (ready && draft.isNotBlank() && session.chat(draft)) {
            draft = ""
            keyboard?.hide()
            session.closeQuickComposer()
        }
    }
    BackHandler(enabled = composing) { keyboard?.hide(); session.closeQuickComposer() }
    LaunchedEffect(composing) {
        if (composing) {
            requestFocus.requestFocus()
            delay(100)
            keyboard?.show()
        }
    }
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val screenWidth = with(density) { maxWidth.roundToPx() }
        val lanes = if (maxHeight < 145.dp) 1 else if (maxHeight < 220.dp) 2 else 3
        val top = if (tvMode) 48.dp else if (controlsVisible) 44.dp else 10.dp
        val laneSpacing = 21.dp
        LaunchedEffect(session, room.code, commentsEnabled, lanes) {
            flying = emptyList()
            if (commentsEnabled) session.liveChat.collect { line ->
                val lane = (0 until lanes).firstOrNull { index -> flying.none { it.lane == index } }
                if (lane != null) flying = flying + FlyingPartyComment(line, lane)
            }
        }
        if (commentsEnabled) flying.forEach { entry ->
            key(entry.chat.id) {
                FloatingPartyComment(
                    entry.chat, screenWidth,
                    with(density) { (top + laneSpacing * entry.lane).roundToPx() },
                    Modifier.widthIn(max = maxWidth * .85f),
                    onFinished = { flying = flying.filterNot { it.chat.id == entry.chat.id } },
                )
            }
        }

        if (tvMode) {
            if (controlsVisible || room.requests.isNotEmpty() || !room.synced && !room.hosting) {
                Surface(Modifier.align(Alignment.TopEnd).padding(top = 76.dp, end = 24.dp), shape = CircleShape, color = Color.Black.copy(alpha = .68f), contentColor = Color.White) {
                    Text(if (room.requests.isNotEmpty()) "Join request · Open Watch together" else "●  Watch together · ${room.memberCount} · ${if (room.synced) "Synced" else room.status}", Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
            }
        } else if (composing) {
            Surface(
                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 12.dp, vertical = 9.dp).widthIn(max = 410.dp).fillMaxWidth(.94f),
                shape = RoundedCornerShape(26.dp), color = Color.Black.copy(alpha = .84f),
                contentColor = Color.White,
            ) {
                Row(Modifier.padding(5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PartyMessageInput(draft, { draft = it }, send, Modifier.weight(1f).focusRequester(requestFocus), overVideo = true)
                    FilledIconButton(onClick = send, enabled = ready && draft.isNotBlank(), modifier = Modifier.size(42.dp)) {
                        Icon(Icons.Default.Send, "Send message", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { keyboard?.hide(); session.closeQuickComposer() }, modifier = Modifier.size(38.dp)) {
                        Icon(Icons.Default.Close, "Close quick chat", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        } else if (room.requests.isNotEmpty() || !controlsVisible) {
            val request = room.requests.isNotEmpty()
            Row(
                Modifier.align(if (request && controlsVisible) Alignment.TopCenter else Alignment.BottomEnd)
                    .padding(top = if (request && controlsVisible) 48.dp else 0.dp, end = 12.dp, bottom = 10.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = .60f))
                    .border(1.dp, Color.White.copy(alpha = .26f), CircleShape)
                    .clickable { if (request) session.openPanel() else session.openQuickComposer() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Icon(Icons.Default.ChatBubbleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(if (request) "Join request" else "Chat", color = Color.White, style = MaterialTheme.typography.labelMedium)
                Box(Modifier.width(1.dp).height(15.dp).background(Color.White.copy(alpha = .25f)))
                Box(Modifier.size(7.dp).background(if (ready) Color(0xFF68BA90) else Color.Gray, CircleShape))
                Text(if (request) room.requests.size.toString() else room.memberCount.toString(), color = Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun FloatingPartyComment(
    chat: PartyChat,
    viewportWidth: Int,
    topPx: Int,
    modifier: Modifier,
    onFinished: () -> Unit,
) {
    var measuredWidth by remember(chat.id) { mutableIntStateOf(0) }
    var progress by remember(chat.id) { mutableFloatStateOf(0f) }
    var stationary by remember(chat.id) { mutableStateOf(false) }
    val edgePadding = with(LocalDensity.current) { 12.dp.roundToPx() }
    val finished by rememberUpdatedState(onFinished)
    LaunchedEffect(chat.id, viewportWidth, measuredWidth) {
        if (measuredWidth <= 0 || viewportWidth <= 0) return@LaunchedEffect
        progress = 0f
        val duration = floatingCommentDurationMillis(viewportWidth, measuredWidth)
        // A live comment needs real reading time, not the system UI transition scale.
        // Still honour disabled motion by leaving readable stationary comments for the same time.
        stationary = currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f
        if (stationary) {
            delay(duration)
        } else {
            val startedAt = withFrameNanos { it }
            do {
                progress = withFrameNanos { now -> floatingCommentProgress(now - startedAt, duration) }
            } while (progress < 1f)
        }
        finished()
    }
    val text = chat.message.replace(Regex("\\s+"), " ").take(110)
    Text(
        "${if (chat.mine) "You" else chat.name}: $text",
        modifier = modifier
            .offset {
                val x = if (stationary) (viewportWidth - measuredWidth - edgePadding).coerceAtLeast(0)
                    else (viewportWidth - (viewportWidth + measuredWidth) * progress).roundToInt()
                IntOffset(x, topPx)
            }
            .onSizeChanged { measuredWidth = it.width },
        color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            shadow = Shadow(Color.Black, Offset(1.5f, 1.5f), 5f),
        ),
    )
}
