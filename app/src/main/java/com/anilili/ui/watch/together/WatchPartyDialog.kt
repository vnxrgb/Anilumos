package com.anilili.ui.watch.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
        ?.setPrimaryClip(ClipData.newPlainText("Watch together room code", code))
}

private fun shareInvite(context: Context, code: String, url: String?) {
    val link = url ?: "anilumos://party/$code"
    val invite = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join my AniLumos watch party!\n\n$link\n\nRoom code: $code\nOpen Watch together in AniLumos and enter the code if the link does not open.")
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
    val initialCode = remember(initialInvite) { RoomCode.parse(initialInvite)?.pretty ?: initialInvite }
    // Do not place a link's bearer key in a saved-state bundle or display it in the text field
    // for an invitation opened by Android. Preserve the original only while its code is unedited.
    var invite by remember(initialInvite) { mutableStateOf(initialCode) }
    val joinValue = if (initialInvite.isNotEmpty() && invite == initialCode) initialInvite else invite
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
            value = invite, onValueChange = { invite = it.take(160) },
            placeholder = { Text("Room code or invite link") },
            singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { session.join(joinValue, name) },
            enabled = RoomCode.parse(joinValue) != null,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Join room") }
        if (!allowHost) Text("Enter a friend's room code, or open their invite link.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (session.ui.status.isNotBlank()) Text(session.ui.status, color = colors.error, style = MaterialTheme.typography.bodySmall)
    }
}

/** A compact composer used in both the dock and the video overlay. */
@Composable
internal fun PartyMessageInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    overVideo: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val textColor = if (overVideo) Color.White else scheme.onSurface
    val hint = if (overVideo) Color.White.copy(alpha = .65f) else scheme.onSurfaceVariant
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = { onValueChange(it.take(500)) },
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp)
            .onFocusChanged { focused = it.isFocused }
            .background(if (overVideo) Color.White.copy(alpha = .09f) else scheme.surfaceVariant.copy(alpha = .20f), CircleShape)
            .border(1.dp, if (focused) scheme.primary else if (overVideo) Color.White.copy(alpha = .25f) else scheme.outlineVariant, CircleShape),
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = textColor),
        cursorBrush = SolidColor(scheme.primary),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        decorationBox = { inner ->
            Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text("Message", color = hint, style = MaterialTheme.typography.bodyMedium)
                inner()
            }
        },
    )
}

@Composable
internal fun WatchPartyPanel(session: WatchPartySession, modifier: Modifier = Modifier) {
    val room = session.ui
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val messages = rememberLazyListState()
    var draft by rememberSaveable(room.code) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var controlMenu by remember { mutableStateOf(false) }
    var copied by remember(room.code) { mutableStateOf(false) }
    val ready = room.active && room.relays > 0 && (room.hosting || room.hostReady)
    val send: () -> Unit = { if (ready && draft.isNotBlank() && session.chat(draft)) draft = "" }
    Surface(modifier.fillMaxSize(), color = colors.surface, contentColor = colors.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 260.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Watch together", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (room.active) {
                        Box {
                            IconButton(onClick = { controlMenu = false; menu = true }, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.MoreVert, "Room options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false; controlMenu = false }) {
                                if (controlMenu && room.hosting) {
                                    DropdownMenuItem(text = { Text("Playback controls", fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.ArrowBack, "Back") },
                                        onClick = { controlMenu = false })
                                    DropdownMenuItem(text = { Text(if (room.controlMode == "host") "Host only" else "Reclaim controls") },
                                        trailingIcon = { if (room.controlMode == "host") Icon(Icons.Default.Check, "Selected") },
                                        onClick = { session.setControlMode("host"); menu = false; controlMenu = false })
                                    DropdownMenuItem(text = { Text("Everyone") },
                                        trailingIcon = { if (room.controlMode == "everyone") Icon(Icons.Default.Check, "Selected") },
                                        onClick = { session.setControlMode("everyone"); menu = false; controlMenu = false })
                                    if (session.controlMembers.isNotEmpty()) {
                                        HorizontalDivider()
                                        session.controlMembers.forEach { (id, name) ->
                                            DropdownMenuItem(text = { Text("Give controls to $name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                trailingIcon = { if (room.controlMode == "selected" && room.controllerId == id) Icon(Icons.Default.Check, "Selected") },
                                                onClick = { session.setControlMode("selected", id); menu = false; controlMenu = false })
                                        }
                                    }
                                } else {
                                if (room.hosting) DropdownMenuItem(text = { Text("Playback controls") }, onClick = { controlMenu = true })
                                if (compact) {
                                    DropdownMenuItem(text = { Text("Copy room code") }, onClick = { copyInvite(context, room.code); menu = false })
                                    DropdownMenuItem(text = { Text("Share invite") }, onClick = { shareInvite(context, room.code, session.invitationUrl()); menu = false })
                                    DropdownMenuItem(text = { Text(if (session.floatingComments) "Hide floating comments" else "Show floating comments") }, onClick = { session.setFloatingComments(!session.floatingComments); menu = false })
                                }
                                DropdownMenuItem(text = { Text("Resync playback") }, enabled = ready, onClick = { session.resync(); menu = false })
                                DropdownMenuItem(text = { Text(if (room.hosting) "End room" else if (room.hostReady) "Leave room" else "Cancel joining", color = colors.error) }, onClick = { menu = false; session.leave(); session.closePanel() })
                                }
                            }
                        }
                    }
                    IconButton(onClick = session::closePanel, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Close, "Close chat panel") }
                }
                if (!room.active) {
                    WatchPartyEntry(session, allowHost = true, modifier = Modifier.weight(1f).fillMaxWidth())
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).background(if (room.synced || room.hosting && room.relays > 0) Color(0xFF68BA90) else colors.onSurfaceVariant, CircleShape))
                        Text("${room.status} · ${room.memberCount} watching", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (room.hosting) Text("Host", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                    if (!compact) {
                        Text(session.controlLabel, style = MaterialTheme.typography.labelSmall, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(start = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (copied) "Copied" else room.code, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { copyInvite(context, room.code); copied = true }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.ContentCopy, "Copy room code", modifier = Modifier.size(17.dp)) }
                                IconButton(onClick = { shareInvite(context, room.code, session.invitationUrl()) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Share, "Share invite", modifier = Modifier.size(19.dp)) }
                            }
                        }
                    }
                    room.requests.firstOrNull()?.let { request ->
                        Surface(shape = RoundedCornerShape(12.dp), color = colors.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 9.dp, vertical = 4.dp)) {
                                Text("${request.name} wants to join" + if (room.requests.size > 1) " (+${room.requests.size - 1})" else "", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = colors.onSecondaryContainer)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { session.denyJoin(request.id) }) { Text("Decline") }
                                    TextButton(onClick = { session.approveJoin(request.id) }) { Text("Allow") }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = .45f))
                    val reversed = room.chat.asReversed()
                    LazyColumn(
                        state = messages, reverseLayout = true,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        if (room.chat.isEmpty()) item {
                            Text(if (ready) "Say hi to your friends." else "Waiting to connect…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        itemsIndexed(reversed, key = { _, line -> line.id }) { index, line ->
                            if (line.activity) {
                                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp, horizontal = 5.dp), contentAlignment = Alignment.Center) {
                                    Text(line.message, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                                }
                                return@itemsIndexed
                            }
                            val older = reversed.getOrNull(index + 1)
                            val newGroup = older == null || older.activity || older.name != line.name || older.mine != line.mine
                            Row(Modifier.fillMaxWidth().padding(top = if (newGroup) 5.dp else 0.dp), horizontalArrangement = if (line.mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
                                if (!line.mine) {
                                    if (newGroup) Box(Modifier.size(26.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                        Text(line.name.take(1).uppercase(), color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelMedium)
                                    } else Spacer(Modifier.size(26.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Column(horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start) {
                                    if (newGroup) Text(if (line.mine) "You" else line.name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                                    Surface(shape = RoundedCornerShape(14.dp), color = if (line.mine) colors.primaryContainer else colors.surfaceVariant, contentColor = if (line.mine) colors.onPrimaryContainer else colors.onSurfaceVariant) {
                                        Text(line.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 250.dp).padding(horizontal = 11.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                    LaunchedEffect(room.chat.lastOrNull()?.id) {
                        if (room.chat.isNotEmpty() && (messages.firstVisibleItemIndex <= 1 || room.chat.last().mine)) messages.scrollToItem(0)
                    }
                    if (!compact) {
                        HorizontalDivider(color = colors.outlineVariant.copy(alpha = .45f))
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Floating comments", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                            Switch(checked = session.floatingComments, onCheckedChange = session::setFloatingComments)
                        }
                    }
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PartyMessageInput(draft, { draft = it }, onSend = send, modifier = Modifier.weight(1f))
                        FilledIconButton(onClick = send, enabled = ready && draft.isNotBlank(), modifier = Modifier.size(42.dp)) {
                            Icon(Icons.Default.Send, "Send message", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}
