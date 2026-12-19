package com.anilili.ui.watch.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun WatchPartyLobbyAction(tint: Color = MaterialTheme.colorScheme.onSurface) {
    val open = LocalOpenWatchPartyLobby.current ?: return
    IconButton(onClick = open) {
        Icon(Icons.Default.Group, contentDescription = "Watch together", tint = tint)
    }
}

private fun copyInvite(context: Context, code: String) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
        ?.setPrimaryClip(ClipData.newPlainText("Watch together invitation", code))
}

private fun shareInvite(context: Context, code: String) {
    val invite = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join my AniLumos watch party!\n\nanilife://party/$code\n\nRoom code: $code\nOpen Watch together in AniLumos and enter the code if the link does not open.")
    }
    context.startActivity(Intent.createChooser(invite, "Invite friends"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WatchPartyLobbySheet(session: WatchPartySession, initialInvite: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Watch together", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
            }
            if (session.ui.active) {
                Text(session.ui.status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                if (!session.ui.hostReady) LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = { session.leave() }) { Text(if (session.ui.hosting) "End room" else if (session.ui.hostReady) "Leave room" else "Cancel") }
            } else {
                WatchPartyEntry(session, initialInvite, allowHost = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WatchPartyEntry(
    session: WatchPartySession,
    initialInvite: String = "",
    allowHost: Boolean,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var invite by rememberSaveable(initialInvite) { mutableStateOf(initialInvite) }
    val colors = MaterialTheme.colorScheme
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Watch anime with friends", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) },
            placeholder = { Text("Display name (optional)") },
            singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
        )
        if (allowHost) {
            Button(onClick = { session.create(name) }, enabled = session.canHost, modifier = Modifier.fillMaxWidth()) {
                Text("Create a room")
            }
        }
        OutlinedTextField(
            value = invite, onValueChange = { invite = it.take(96) },
            placeholder = { Text("Room code or invite link") },
            singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { session.join(invite, name) },
            enabled = RoomCode.parse(invite) != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Join room") }
        if (!allowHost) Text("To host a room, open an episode and tap Watch together in the player.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (session.ui.status.isNotBlank()) Text(session.ui.status, color = colors.error, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
internal fun WatchPartyPanel(session: WatchPartySession, modifier: Modifier = Modifier) {
    val room = session.ui
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val messages = rememberLazyListState()
    var draft by rememberSaveable(room.code) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var copied by remember(room.code) { mutableStateOf(false) }
    val ready = room.active && room.relays > 0 && (room.hosting || room.hostReady)
    Surface(modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 280.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 5.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Watch together", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (room.active) {
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.MoreVert, "Room options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Copy room code") }, onClick = { copyInvite(context, room.code); menu = false })
                                DropdownMenuItem(text = { Text("Share invite") }, onClick = { shareInvite(context, room.code); menu = false })
                                DropdownMenuItem(text = { Text("Resync playback") }, enabled = ready, onClick = { session.resync(); menu = false })
                                DropdownMenuItem(text = { Text(if (room.hosting) "End room" else if (room.hostReady) "Leave room" else "Cancel joining", color = colors.error) }, onClick = { menu = false; session.leave(); session.closePanel() })
                            }
                        }
                    }
                    IconButton(onClick = session::closePanel, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Close, "Close chat panel") }
                }
                if (!room.active) {
                    WatchPartyEntry(session, allowHost = true, modifier = Modifier.weight(1f).fillMaxWidth())
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).background(if (room.synced || room.hosting && room.relays > 0) Color(0xFF68BA90) else colors.onSurfaceVariant, CircleShape))
                        Text(room.status, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (room.hosting) "Host" else "${room.memberCount} watching", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                    if (!compact) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            room.participants.take(3).forEach { name ->
                                Box(Modifier.size(25.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            Text("${room.memberCount} in room", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
                            IconButton(onClick = session::resync, enabled = ready, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Refresh, "Resync playback", modifier = Modifier.size(19.dp)) }
                        }
                        Surface(shape = RoundedCornerShape(15.dp), color = colors.surfaceVariant.copy(alpha = .55f), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (copied) "Copied" else room.code, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { copyInvite(context, room.code); copied = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.ContentCopy, "Copy room code", modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { shareInvite(context, room.code) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Share, "Share invite", modifier = Modifier.size(19.dp)) }
                            }
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = .55f))
                    LazyColumn(
                        state = messages,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 5.dp),
                    ) {
                        if (room.chat.isEmpty()) item {
                            Text(if (ready) "Say hi to your friends." else "Waiting to connect…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        items(room.chat, key = { it.id }) { line ->
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start) {
                                Text(if (line.mine) "You" else line.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 5.dp))
                                Surface(shape = RoundedCornerShape(15.dp), color = if (line.mine) colors.primaryContainer else colors.surfaceVariant, contentColor = if (line.mine) colors.onPrimaryContainer else colors.onSurfaceVariant) {
                                    Text(line.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 270.dp).padding(horizontal = 12.dp, vertical = 7.dp))
                                }
                            }
                        }
                    }
                    LaunchedEffect(room.chat.lastOrNull()?.id) {
                        if (room.chat.isNotEmpty()) messages.scrollToItem(room.chat.lastIndex)
                    }
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = draft, onValueChange = { draft = it.take(500) },
                            placeholder = { Text("Message", style = MaterialTheme.typography.bodySmall) },
                            shape = RoundedCornerShape(24.dp), singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledIconButton(onClick = { session.chat(draft); draft = "" }, enabled = ready && draft.isNotBlank(), modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Default.Send, "Send message", modifier = Modifier.size(19.dp))
                        }
                    }
                }
            }
        }
    }
}
