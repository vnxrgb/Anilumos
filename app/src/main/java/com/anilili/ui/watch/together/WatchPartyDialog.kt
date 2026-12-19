package com.anilili.ui.watch.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.delay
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
import com.anilili.ui.dialogs.MidnightChoiceRow
import com.anilili.ui.dialogs.MidnightFilledAction
import com.anilili.ui.dialogs.MidnightConfirmDialog
import com.anilili.ui.dialogs.MidnightPrimaryButton
import com.anilili.ui.dialogs.MidnightQuietAction
import com.anilili.ui.dialogs.MidnightRule
import com.anilili.ui.dialogs.MidnightSectionLabel
import com.anilili.ui.dialogs.MidnightSettingRow
import com.anilili.ui.dialogs.MidnightSettingSwitchRow
import com.anilili.ui.dialogs.MidnightSheet
import com.anilili.ui.theme.Midnight

@Composable
internal fun WatchPartyLobbyAction(tint: Color = MaterialTheme.colorScheme.onSurface) {
    val open = LocalOpenWatchPartyLobby.current ?: return
    IconButton(onClick = open) {
        Icon(Icons.Default.Group, contentDescription = "Watch together", tint = tint)
    }
}

private fun copyInvite(context: Context, value: String, link: Boolean = false) {
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
        ?.setPrimaryClip(ClipData.newPlainText(if (link) "Watch together invite" else "Watch together room code", value))
}

private fun shareInvite(context: Context, code: String, url: String?) {
    val link = url ?: "${PartyInvitation.WEB_ADDRESS}#$code"
    val invite = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "Join my AniLumos watch party!\n\n$link\n\nRoom code: $code\nOpen Watch together in AniLumos and enter the code if the link does not open.")
    }
    context.startActivity(Intent.createChooser(invite, "Invite friends"))
}

@Composable
internal fun WatchPartyLobbySheet(session: WatchPartySession, initialInvite: String, onDismiss: () -> Unit) {
    MidnightSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Watch together", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close") }
            }
            val incomingCode = remember(initialInvite) { RoomCode.parse(initialInvite)?.pretty }
            if (session.ui.active && incomingCode != null && incomingCode != session.ui.code) {
                Text("Join room $incomingCode?", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                Text(if (session.ui.hosting) "Joining will end your current room." else "Joining will leave your current room.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
                MidnightPrimaryButton(text = if (session.ui.hosting) "End room and join" else "Leave and join", enabled = true,
                    onClick = { session.join(initialInvite, session.preferredName) })
                MidnightQuietAction(text = "Keep current room", onClick = onDismiss)
            } else if (session.ui.active) {
                Text(session.ui.status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 12.dp))
                if (!session.ui.hostReady) LinearProgressIndicator(Modifier.fillMaxWidth())
                MidnightQuietAction(text = if (session.ui.hosting) "End room" else if (session.ui.hostReady) "Leave room" else "Cancel", onClick = { session.leave() })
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
    var name by rememberSaveable { mutableStateOf(session.preferredName) }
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
            MidnightPrimaryButton(text = "Create a room", enabled = session.canHost, onClick = { session.create(name) })
        }
        OutlinedTextField(
            value = invite, onValueChange = { invite = it.take(160) },
            placeholder = { Text("Room code or invite link") },
            singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
        )
        MidnightPrimaryButton(text = "Join room", onClick = { session.join(joinValue, name) }, enabled = RoomCode.parse(joinValue) != null)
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

private enum class RoomPage { CHAT, OPTIONS, CONTROLS }

@Composable
internal fun WatchPartyPanel(session: WatchPartySession, modifier: Modifier = Modifier) {
    val room = session.ui
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val messages = rememberLazyListState()
    var draft by rememberSaveable(room.code) { mutableStateOf("") }
    var page by remember(room.code) { mutableStateOf(RoomPage.CHAT) }
    var confirmEnd by remember(room.code) { mutableStateOf(false) }
    val goBack: () -> Unit = { page = if (page == RoomPage.CONTROLS) RoomPage.OPTIONS else RoomPage.CHAT }
    BackHandler(enabled = room.active && page != RoomPage.CHAT, onBack = goBack)
    var copied by remember(room.code) { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1800); copied = false } }
    val ready = room.active && room.relays > 0 && (room.hosting || room.hostReady)
    val send: () -> Unit = { if (ready && draft.isNotBlank() && session.chat(draft)) draft = "" }
    Surface(modifier.fillMaxSize(), color = Midnight.Bg2, contentColor = Midnight.Text) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 260.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (page == RoomPage.CHAT) {
                        Icon(Icons.Default.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(7.dp))
                    } else {
                        IconButton(onClick = goBack, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                        }
                    }
                    Text(
                        when (page) {
                            RoomPage.CHAT -> "Watch together"
                            RoomPage.OPTIONS -> "Room options"
                            RoomPage.CONTROLS -> "Playback controls"
                        },
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (room.active && page == RoomPage.CHAT) {
                        IconButton(onClick = { page = RoomPage.OPTIONS }, modifier = Modifier.size(38.dp)) {
                            Icon(Icons.Default.MoreVert, "Room options")
                        }
                    }
                    IconButton(onClick = session::closePanel, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Close, "Close chat panel") }
                }
                if (!room.active) {
                    WatchPartyEntry(session, allowHost = true, modifier = Modifier.weight(1f).fillMaxWidth())
                } else if (page != RoomPage.CHAT) {
                    MidnightRule()
                    val optionsScroll = remember(page) { androidx.compose.foundation.ScrollState(0) }
                    Column(
                        Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().verticalScroll(optionsScroll).padding(vertical = 6.dp),
                    ) {
                        if (page == RoomPage.CONTROLS && room.hosting) {
                            MidnightSectionLabel("Who can control playback?")
                            MidnightChoiceRow(
                                title = if (room.controlMode == "host") "Host only" else "Host only · Reclaim controls",
                                selected = room.controlMode == "host",
                                onSelect = { session.setControlMode("host"); page = RoomPage.CHAT },
                                claimInitialFocus = false,
                            )
                            MidnightChoiceRow(
                                title = "Everyone",
                                selected = room.controlMode == "everyone",
                                onSelect = { session.setControlMode("everyone"); page = RoomPage.CHAT },
                                claimInitialFocus = false,
                            )
                            if (session.controlMembers.isNotEmpty()) {
                                MidnightRule()
                                MidnightSectionLabel("Give control to")
                                session.controlMembers.forEach { (id, name) ->
                                    MidnightChoiceRow(
                                        title = name,
                                        selected = room.controlMode == "selected" && room.controllerId == id,
                                        onSelect = { session.setControlMode("selected", id); page = RoomPage.CHAT },
                                        claimInitialFocus = false,
                                    )
                                }
                            }
                        } else {
                            if (room.hosting || ready) RoomOptionGroup {
                                if (room.hosting) {
                                    RoomOptionRow(Icons.Default.PlayArrow, "Playback controls", value = when (room.controlMode) {
                                        "everyone" -> "Everyone"
                                        "selected" -> "Selected member"
                                        else -> "Host only"
                                    }, onClick = { page = RoomPage.CONTROLS })
                                    if (ready) MidnightRule()
                                }
                                if (ready) RoomOptionRow(Icons.Default.Refresh, "Resync playback", onClick = { session.resync(); page = RoomPage.CHAT })
                            }
                            Spacer(Modifier.height(8.dp))
                            RoomOptionGroup {
                                RoomOptionRow(Icons.Default.ContentCopy, "Copy room code", value = room.code,
                                    onClick = { copyInvite(context, room.code); copied = true; page = RoomPage.CHAT })
                                MidnightRule()
                                RoomOptionRow(Icons.Default.Link, "Copy invite link", onClick = {
                                    copyInvite(context, session.invitationUrl() ?: "${PartyInvitation.WEB_ADDRESS}#${room.code}", link = true)
                                    android.widget.Toast.makeText(context, "Invite link copied", android.widget.Toast.LENGTH_SHORT).show()
                                    page = RoomPage.CHAT
                                })
                                MidnightRule()
                                RoomOptionRow(Icons.Default.Share, "Share invite", onClick = { shareInvite(context, room.code, session.invitationUrl()); page = RoomPage.CHAT })
                            }
                            Spacer(Modifier.height(8.dp))
                            RoomOptionGroup {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.ChatBubbleOutline, null, tint = colors.primary, modifier = Modifier.size(19.dp))
                                    Text("Floating comments", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                    Switch(checked = session.floatingComments, onCheckedChange = session::setFloatingComments)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            RoomOptionGroup {
                                RoomOptionRow(Icons.Default.ExitToApp,
                                    if (room.hosting) "End room" else if (room.hostReady) "Leave room" else "Cancel joining",
                                    destructive = true, onClick = {
                                        if (room.hosting) confirmEnd = true else { session.leave(); session.closePanel() }
                                    })
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(7.dp).background(if (room.synced || room.hosting && room.relays > 0) Midnight.Green else colors.onSurfaceVariant, CircleShape))
                        Text("${room.status} · ${room.memberCount} watching", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (room.hosting) Text("Host", style = MaterialTheme.typography.labelSmall, color = colors.primary)
                    }
                    if (!compact) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            room.participants.take(4).forEach { name ->
                                Box(Modifier.size(23.dp).background(colors.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                                    Text(name.take(1).uppercase(), color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(session.controlLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = .45f), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(start = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(room.code, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { copyInvite(context, room.code); copied = true }, modifier = Modifier.size(40.dp)) {
                                    Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, if (copied) "Code copied" else "Copy room code", tint = if (copied) Midnight.Green else colors.onSurface, modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { shareInvite(context, room.code, session.invitationUrl()) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Share, "Share invite", modifier = Modifier.size(19.dp)) }
                            }
                        }
                    }
                    room.requests.firstOrNull()?.let { request ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Midnight.Panel2,
                            contentColor = Midnight.Text,
                            border = BorderStroke(0.75.dp, Midnight.Line2),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Icon(Icons.Default.Group, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                                    Text("${request.name} wants to join" + if (room.requests.size > 1) " (+${room.requests.size - 1})" else "",
                                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                                    MidnightQuietAction(text = "Decline", onClick = { session.denyJoin(request.id) })
                                    MidnightFilledAction(text = "Allow", onClick = { session.approveJoin(request.id) })
                                }
                            }
                        }
                    }
                    MidnightRule()
                    val reversed = room.chat.asReversed()
                    LazyColumn(
                        state = messages, reverseLayout = true,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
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
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                            Surface(
                                onClick = { session.setFloatingComments(!session.floatingComments) },
                                shape = CircleShape,
                                color = if (session.floatingComments) colors.secondaryContainer else colors.surfaceVariant.copy(alpha = .55f),
                                contentColor = if (session.floatingComments) colors.onSecondaryContainer else colors.onSurfaceVariant,
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ChatBubbleOutline, null, modifier = Modifier.size(14.dp))
                                    Text(if (session.floatingComments) "Floating on" else "Floating off", style = MaterialTheme.typography.labelSmall)
                                }
                            }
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
    if (confirmEnd && room.hosting && room.active) MidnightConfirmDialog(
        kicker = "Watch together",
        title = "End this room?",
        body = "Everyone will leave the watch party.",
        confirmText = "End room",
        onConfirm = { confirmEnd = false; session.leave(); session.closePanel() },
        onDismiss = { confirmEnd = false },
    )
}

@Composable
private fun RoomOptionGroup(content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = Midnight.Panel2, contentColor = Midnight.Text, border = BorderStroke(.75.dp, Midnight.Line2)) {
        Column(content = content)
    }
}

@Composable
private fun RoomOptionRow(icon: ImageVector, title: String, value: String? = null,
    destructive: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (destructive) colors.error else colors.onSurface
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = if (destructive) colors.error else colors.primary, modifier = Modifier.size(19.dp))
        Text(title, color = tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        if (!destructive) Icon(Icons.Default.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}
