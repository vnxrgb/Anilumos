package com.anilili.ui.watch.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Pause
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anilili.data.settings.SettingsStore
import com.anilili.data.settings.ThemeBackground
import com.anilili.ui.watch.VideoAmbientPalette
import com.anilili.ui.dialogs.MidnightChoiceRow
import com.anilili.ui.dialogs.MidnightConfirmDialog
import com.anilili.ui.dialogs.MidnightPrimaryButton
import com.anilili.ui.dialogs.MidnightQuietAction
import com.anilili.ui.dialogs.MidnightSectionLabel
import com.anilili.ui.dialogs.MidnightSheet
import com.anilili.ui.theme.Midnight

@Composable
internal fun WatchPartyLobbyAction(
    tint: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val open = LocalOpenWatchPartyLobby.current ?: return
    IconButton(onClick = open, modifier = modifier) {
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
    var editingProfile by rememberSaveable { mutableStateOf(false) }
    val initialCode = remember(initialInvite) { RoomCode.parse(initialInvite)?.pretty ?: initialInvite }
    // Do not place a link's bearer key in a saved-state bundle or display it in the text field
    // for an invitation opened by Android. Preserve the original only while its code is unedited.
    var invite by remember(initialInvite) { mutableStateOf(initialCode) }
    val joinValue = if (initialInvite.isNotEmpty() && invite == initialCode) initialInvite else invite
    val colors = MaterialTheme.colorScheme
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PartyProfileRow(session) { editingProfile = true }
        if (allowHost) {
            MidnightPrimaryButton(text = "Create a room", enabled = session.canHost, onClick = { session.create(session.preferredName) })
            PartyRule()
        }
        OutlinedTextField(
            value = invite, onValueChange = { invite = it.take(160) },
            placeholder = { Text("Room code or invite link") },
            singleLine = true, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth(),
        )
        MidnightPrimaryButton(text = "Join room", onClick = { session.join(joinValue, session.preferredName) }, enabled = RoomCode.parse(joinValue) != null)
        ScanTvPartyCode()
        if (!allowHost) Text("Enter a friend's room code, or open their invite link.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (session.ui.status.isNotBlank()) Text(session.ui.status, color = colors.error, style = MaterialTheme.typography.bodySmall)
    }
    if (editingProfile) PartyProfileEditor(session) { editingProfile = false }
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
    val hint = if (overVideo) Color.White.copy(alpha = .65f) else partyReadableForeground(scheme.onSurfaceVariant, scheme.surface)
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
internal fun WatchPartyPanel(
    session: WatchPartySession,
    modifier: Modifier = Modifier,
    ambientPalette: VideoAmbientPalette = VideoAmbientPalette.Empty,
    ambientEnabled: Boolean = false,
    ambientIntensity: Float = 0f,
    landscape: Boolean = false,
) {
    val base = MaterialTheme.colorScheme
    val theme by SettingsStore.themeBackground.collectAsState()
    val sampled = if (landscape) ambientPalette.right else
        ambientPalette.bottomEdge.getOrNull(1)?.takeIf { it.alpha > 0f } ?: ambientPalette.center
    val animatedScene by animateColorAsState(
        targetValue = if (ambientEnabled) sampled else Color.Transparent,
        animationSpec = tween(durationMillis = 500),
        label = "watchPartyAmbient",
    )
    // One opaque theme surface, a lightweight tint from the existing sampler,
    // and a subtle glow in the margin. No extra video reads or blurred text.
    val scene = if (ambientEnabled) animatedScene else Color.Transparent
    val panel = partyPanelBackground(base.surface, scene, ambientIntensity, theme)
    val raised = lerp(panel, base.surfaceVariant.copy(alpha = 1f), .75f).copy(alpha = 1f)
    val scheme = base.copy(
        surface = panel, onSurface = partyReadableForeground(base.onSurface, panel),
        surfaceVariant = raised, onSurfaceVariant = partyReadableForeground(base.onSurfaceVariant, raised),
        primary = partyReadableForeground(base.primary, panel),
        onPrimary = partyReadableForeground(base.onPrimary, partyReadableForeground(base.primary, panel)),
        onPrimaryContainer = partyReadableForeground(base.onPrimaryContainer, base.primaryContainer),
    )
    val edge = scene.copy(alpha = scene.alpha * ambientIntensity.coerceIn(0f, 1f) * .28f)
    Box(modifier.fillMaxSize().background(Brush.linearGradient(listOf(edge, Color.Transparent))).padding(6.dp)) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(24.dp), color = panel,
                contentColor = scheme.onSurface,
                border = if (edge.alpha > .01f) BorderStroke(.75.dp, edge) else null,
            ) {
                WatchPartyPanelContent(session)
            }
        }
    }
}

@Composable
private fun WatchPartyPanelContent(session: WatchPartySession) {
    val room = session.ui
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val messages = rememberLazyListState()
    var draft by rememberSaveable(room.code) { mutableStateOf("") }
    var page by remember(room.code) { mutableStateOf(RoomPage.CHAT) }
    var confirmEnd by remember(room.code) { mutableStateOf(false) }
    var editingProfile by remember(room.code) { mutableStateOf(false) }
    val goBack: () -> Unit = { page = if (page == RoomPage.CONTROLS) RoomPage.OPTIONS else RoomPage.CHAT }
    BackHandler(enabled = room.active && page != RoomPage.CHAT, onBack = goBack)
    var copied by remember(room.code) { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(1800); copied = false } }
    val ready = room.active && room.relays > 0 && (room.hosting || room.hostReady)
    val send: () -> Unit = { if (ready && draft.isNotBlank() && session.chat(draft)) draft = "" }
    BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 260.dp
            val showCodeLabel = maxWidth >= 290.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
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
                    PartyRule()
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
                                PartyRule()
                                MidnightSectionLabel("Give control to")
                                RoomOptionGroup {
                                    session.controlMembers.forEachIndexed { index, (id, name) ->
                                        if (index > 0) PartyRule()
                                        val selected = room.controlMode == "selected" && room.controllerId == id
                                        Row(
                                            Modifier.fillMaxWidth().clickable { session.setControlMode("selected", id); page = RoomPage.CHAT }
                                                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            PartyAvatar(name, session.avatarForMember(id), 32.dp)
                                            Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            RadioButton(selected = selected, onClick = null)
                                        }
                                    }
                                }
                            }
                        } else {
                            PartyProfileRow(session) { editingProfile = true }
                            Spacer(Modifier.height(8.dp))
                            if (room.hosting || ready) RoomOptionGroup {
                                if (room.hosting) {
                                    RoomOptionRow(Icons.Default.PlayArrow, "Playback controls", value = when (room.controlMode) {
                                        "everyone" -> "Everyone"
                                        "selected" -> "Selected member"
                                        else -> "Host only"
                                    }, navigates = true, onClick = { page = RoomPage.CONTROLS })
                                    if (ready) PartyRule()
                                }
                                if (ready) RoomOptionRow(Icons.Default.Refresh, "Resync playback", onClick = { session.resync(); page = RoomPage.CHAT })
                            }
                            Spacer(Modifier.height(8.dp))
                            RoomOptionGroup {
                                RoomOptionRow(Icons.Default.ContentCopy, "Copy room code", value = room.code,
                                    onClick = { copyInvite(context, room.code); copied = true; page = RoomPage.CHAT })
                                PartyRule()
                                RoomOptionRow(Icons.Default.Link, "Copy invite link", onClick = {
                                    copyInvite(context, session.invitationUrl() ?: "${PartyInvitation.WEB_ADDRESS}#${room.code}", link = true)
                                    android.widget.Toast.makeText(context, "Invite link copied", android.widget.Toast.LENGTH_SHORT).show()
                                    page = RoomPage.CHAT
                                })
                                PartyRule()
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
                        if (!compact) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
                                room.participants.take(3).forEachIndexed { index, name ->
                                    PartyAvatar(name, room.memberAvatars.getOrNull(index), 25.dp,
                                        Modifier.border(1.dp, colors.surface, CircleShape))
                                }
                            }
                        }
                        Text("${room.memberCount} watching", style = MaterialTheme.typography.labelSmall, color = colors.onSurface, maxLines = 1)
                        Box(Modifier.size(6.dp).background(if (room.synced || room.hosting && room.relays > 0) Midnight.Green else colors.onSurfaceVariant, CircleShape))
                        Text(room.status.ifBlank { "Connecting…" }, style = MaterialTheme.typography.labelSmall,
                            color = partyReadableForeground(colors.onSurfaceVariant, colors.surface), maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (room.hosting) Surface(shape = CircleShape, color = colors.primaryContainer, contentColor = colors.onPrimaryContainer) {
                            Text("Host", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }
                    if (!compact) {
                        Text(session.controlLabel, style = MaterialTheme.typography.labelSmall,
                            color = partyReadableForeground(colors.primary, colors.surface), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant, contentColor = colors.onSurfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (showCodeLabel) {
                                    Text("Room code", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(room.code, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                IconButton(onClick = { copyInvite(context, room.code); copied = true }, modifier = Modifier.size(40.dp)) {
                                    Icon(if (copied) Icons.Default.Check else Icons.Default.ContentCopy, if (copied) "Code copied" else "Copy room code", modifier = Modifier.size(17.dp))
                                }
                                IconButton(onClick = { shareInvite(context, room.code, session.invitationUrl()) }, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.Share, "Share invite", modifier = Modifier.size(19.dp)) }
                            }
                        }
                    }
                    val mismatch = session.cutMismatch
                    if (mismatch != null && session.sourceSearchExhausted) {
                        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant,
                            contentColor = colors.onSurfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                Text(if (session.watchDifferentCut) "Watching a different episode cut" else "No matching episode cut found",
                                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                Text("Host ${partyPlaybackTime(mismatch.hostDuration)} · You ${partyPlaybackTime(mismatch.localDuration)}",
                                    style = MaterialTheme.typography.labelSmall)
                                Text("Scenes may not line up.", style = MaterialTheme.typography.labelSmall)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = session::retryMatchingSources) { Text("Try again") }
                                    if (!session.watchDifferentCut) Button(onClick = session::allowDifferentCut) { Text("Watch anyway") }
                                }
                            }
                        }
                    }
                    room.requests.firstOrNull()?.let { request ->
                        Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant,
                            contentColor = colors.onSurfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PartyAvatar(request.name, request.avatar, 30.dp)
                                    Text("${request.name} wants to join" + if (room.requests.size > 1) " (+${room.requests.size - 1})" else "",
                                        style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (showCodeLabel) {
                                        TextButton(onClick = { session.denyJoin(request.id) }, contentPadding = PaddingValues(horizontal = 5.dp)) { Text("Decline", style = MaterialTheme.typography.labelSmall) }
                                        Button(onClick = { session.approveJoin(request.id) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Allow", style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                                if (!showCodeLabel) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { session.denyJoin(request.id) }) { Text("Decline") }
                                    Button(onClick = { session.approveJoin(request.id) }) { Text("Allow") }
                                }
                            }
                        }
                    }
                    val reversed = remember(room.chat) { groupPartyChat(room.chat).asReversed() }
                    LazyColumn(
                        state = messages, reverseLayout = true,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        if (room.chat.isEmpty()) item {
                            Text(if (ready) "Say hi to your friends." else "Waiting to connect…", color = partyReadableForeground(colors.onSurfaceVariant, colors.surface), style = MaterialTheme.typography.bodySmall)
                        }
                        itemsIndexed(reversed, key = { _, group -> group.last().id }) { index, group ->
                            val line = group.last()
                            if (line.activity) {
                                PartyActivityRow(group)
                                return@itemsIndexed
                            }
                            val older = reversed.getOrNull(index + 1)?.lastOrNull()
                            val newGroup = older == null || older.activity || older.name != line.name ||
                                older.senderId != line.senderId || older.mine != line.mine
                            Row(Modifier.fillMaxWidth().padding(top = if (newGroup) 5.dp else 0.dp), horizontalArrangement = if (line.mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top) {
                                if (!line.mine) {
                                    if (newGroup) PartyAvatar(line.name, line.avatar, 26.dp)
                                    else Spacer(Modifier.size(26.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Column(horizontalAlignment = if (line.mine) Alignment.End else Alignment.Start) {
                                    if (newGroup) Text(if (line.mine) "You" else line.name, style = MaterialTheme.typography.labelSmall, color = partyReadableForeground(colors.onSurfaceVariant, colors.surface), modifier = Modifier.padding(horizontal = 4.dp))
                                    val bubble = if (line.mine) colors.primaryContainer else colors.surfaceVariant
                                    val bubbleText = partyReadableForeground(if (line.mine) colors.onPrimaryContainer else colors.onSurfaceVariant, bubble)
                                    Surface(shape = RoundedCornerShape(18.dp), color = bubble, contentColor = bubbleText) {
                                        Text(line.message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 250.dp).padding(horizontal = 11.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                    LaunchedEffect(room.chat.lastOrNull()?.id) {
                        if (room.chat.isNotEmpty() && (messages.firstVisibleItemIndex <= 1 || room.chat.last().mine)) messages.scrollToItem(0)
                    }
                    Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        val floating = session.floatingComments
                        IconToggleButton(checked = floating, onCheckedChange = session::setFloatingComments,
                            modifier = Modifier.size(42.dp).background(if (floating) colors.primaryContainer else colors.surfaceVariant, CircleShape)) {
                            Icon(Icons.Default.ChatBubbleOutline, if (floating) "Disable floating comments" else "Enable floating comments",
                                tint = if (floating) colors.onPrimaryContainer else colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                        PartyMessageInput(draft, { draft = it }, onSend = send, modifier = Modifier.weight(1f))
                        FilledIconButton(onClick = send, enabled = ready && draft.isNotBlank(), modifier = Modifier.size(42.dp)) {
                            Icon(Icons.Default.Send, "Send message", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    if (editingProfile) PartyProfileEditor(session) { editingProfile = false }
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
    val colors = MaterialTheme.colorScheme
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        color = colors.surfaceVariant, contentColor = colors.onSurfaceVariant) {
        Column(content = content)
    }
}

@Composable
private fun RoomOptionRow(icon: ImageVector, title: String, value: String? = null,
    destructive: Boolean = false, navigates: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = partyReadableForeground(if (destructive) colors.error else colors.onSurfaceVariant, colors.surfaceVariant)
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = partyReadableForeground(if (destructive) colors.error else colors.primary, colors.surfaceVariant), modifier = Modifier.size(19.dp))
        Text(title, color = tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (value != null) Text(value, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        if (navigates) Icon(Icons.Default.ChevronRight, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun PartyRule() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
}

@Composable
private fun PartyActivityRow(lines: List<PartyChat>) {
    val colors = MaterialTheme.colorScheme
    val muted = partyReadableForeground(colors.onSurfaceVariant, colors.surface)
    var expanded by remember(lines.last().id) { mutableStateOf(false) }
    val visible = if (expanded) lines else listOf(lines.last())
    Column(Modifier.fillMaxWidth().then(if (lines.size > 1) Modifier.clickable { expanded = !expanded } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally) {
        visible.forEach { line ->
            val icon = when {
                line.message.endsWith("paused playback") -> Icons.Default.Pause
                line.message.endsWith("resumed playback") -> Icons.Default.PlayArrow
                line.message.endsWith("left the room") || line.message.endsWith("disconnected") -> Icons.Default.ExitToApp
                else -> Icons.Default.Group
            }
            Row(Modifier.padding(horizontal = 4.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, null, tint = muted, modifier = Modifier.size(12.dp))
                Text(line.message + if (!expanded && lines.size > 1) " · ${lines.size} actions" else "",
                    style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
    }
}
