package com.anilili.ui.watch.together

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.anilili.ui.adaptive.focusFill
import com.anilili.ui.adaptive.rememberFocusFill
import com.anilili.ui.components.opticalGlass
import com.anilili.ui.profiles.QrCodeImage

@Composable
private fun TvRoomButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, click: () -> Unit) {
    val focus = rememberFocusFill()
    Button(onClick = click, enabled = enabled, shape = CircleShape,
        colors = focus.buttonColors(ButtonDefaults.filledTonalButtonColors()),
        modifier = modifier.fillMaxWidth().focusFill(focus, CircleShape)) { Text(label) }
}

/** A remote can walk past a field without the IME taking over the D-pad. */
@Composable
private fun TvRoomField(label: String, value: String, limit: Int, change: (String) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    val button = remember { FocusRequester() }
    val field = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    if (!editing) {
        TvRoomButton(if (value.isBlank()) label else "$label · $value", Modifier.focusRequester(button)) {
            editing = true
        }
        LaunchedEffect(restore) {
            if (restore) { withFrameNanos { }; button.requestFocus(); restore = false }
        }
    } else {
        val keyboard = LocalSoftwareKeyboardController.current
        val done: () -> Unit = { keyboard?.hide(); editing = false; restore = true }
        androidx.activity.compose.BackHandler { done() }
        OutlinedTextField(value, { change(it.take(limit)) }, label = { Text(label) },
            singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(field)
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        (event.key == Key.DirectionDown || event.key == Key.DirectionUp || event.key == Key.Enter)) {
                        done()
                        true
                    } else false
                },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done() }))
        LaunchedEffect(Unit) { withFrameNanos { }; field.requestFocus(); keyboard?.show() }
    }
}

@Composable
internal fun TvWatchPartyPanel(session: WatchPartySession, initialInvite: String = "", onDismiss: () -> Unit) {
    val room = session.ui
    val server = session.companionServer
    var pairing by remember(room.code) { mutableStateOf(false) }
    var error by remember(room.code) { mutableStateOf("") }
    var code by remember(initialInvite) { mutableStateOf(RoomCode.parse(initialInvite)?.pretty.orEmpty()) }
    var name by remember { mutableStateOf(session.preferredName) }
    var draft by remember(room.code) { mutableStateOf("") }
    var page by remember(room.code) { mutableStateOf("room") }
    val first = remember { FocusRequester() }
    val close = {
        if (page == "pair" && server?.paired != true) session.stopCompanion()
        if (page != "room") page = "room" else onDismiss()
    }
    LaunchedEffect(page, room.code) {
        if (page == "pair" && session.companionServer == null) {
            error = ""
            pairing = true
            try {
                if (!session.startCompanion()) error = "Check your local network and try again."
            } finally { pairing = false }
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false,
        securePolicy = if (page == "pair") SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit)) {
        Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.CenterEnd) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Column(Modifier.widthIn(max = 370.dp).fillMaxHeight().opticalGlass(RoundedCornerShape(28.dp))
                    .padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Watch together", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                    TvRoomButton(if (page == "room") "Close" else "Back", Modifier.focusRequester(first)) { close() }
                    LaunchedEffect(page, room.code) { withFrameNanos { }; first.requestFocus() }
                    key(page, room.code) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!room.active) {
                                if (session.canHost) TvRoomButton("Create a room") { session.create(name) }
                                else Text("Play an episode to create a room.")
                                TvRoomField("Room code", code, 32) { code = it }
                                val invite = if (code == RoomCode.parse(initialInvite)?.pretty) initialInvite else code
                                TvRoomButton("Join room", enabled = RoomCode.parse(invite) != null) { session.join(invite, name) }
                                TvRoomField("Display name", name, 24) { name = it }
                                if (room.status.isNotBlank()) Text(room.status)
                            } else if (page == "pair") {
                                if (server == null) {
                                    Text(error.ifEmpty { if (pairing) "Preparing QR code…" else "Pairing expired." })
                                } else if (server.paired) {
                                    Text("Phone connected")
                                } else {
                                    Text("On your phone, open Watch together and select Scan TV QR code. Use the same local network.")
                                    QrCodeImage(server.invite.encode(), Modifier.align(Alignment.CenterHorizontally)
                                        .size(202.dp).background(Color.White).padding(18.dp))
                                    Text("Expires in 2 minutes. Keep this code private.")
                                }
                                TvRoomButton(if (server?.paired == true) "Disconnect phone" else "Cancel") {
                                    session.stopCompanion()
                                    page = "room"
                                }
                            } else if (page == "chat") {
                                TvRoomField("Message", draft, 500) { draft = it }
                                TvRoomButton("Send", enabled = draft.isNotBlank()) { if (session.chat(draft)) draft = "" }
                                room.chat.takeLast(20).asReversed().forEach { Text(if (it.activity) it.message else it.name + " · " + it.message) }
                            } else if (page == "controls") {
                                Text(session.controlLabel)
                                TvRoomButton("Host only") { session.setControlMode("host") }
                                TvRoomButton("Everyone") { session.setControlMode("everyone") }
                                session.controlMembers.forEach { (id, member) ->
                                    TvRoomButton("Allow " + member) { session.setControlMode("selected", id) }
                                }
                            } else if (page == "leave") {
                                TvRoomButton(if (room.hosting) "End room for everyone" else "Leave room") { session.leave(); onDismiss() }
                            } else {
                                Text("Room " + room.code, style = MaterialTheme.typography.titleLarge)
                                Text(room.status + " · " + session.controlLabel)
                                if (session.cutMismatch != null && session.sourceSearchExhausted) {
                                    Text("The episode lengths differ. Scenes may not line up.")
                                    TvRoomButton("Try matching again") { session.retryMatchingSources() }
                                    if (!session.watchDifferentCut) TvRoomButton("Watch anyway") { session.allowDifferentCut() }
                                }
                                room.requests.forEach { request ->
                                    Text(request.name + " wants to join")
                                    TvRoomButton("Approve") { session.approveJoin(request.id) }
                                    TvRoomButton("Decline") { session.denyJoin(request.id) }
                                }
                                if (room.hosting || room.hostReady) {
                                    TvRoomButton(if (server == null) "Pair phone" else "Phone companion", enabled = !pairing) {
                                        page = "pair"
                                    }
                                    TvRoomButton("Chat") { page = "chat" }
                                    TvRoomButton("Floating comments · " + if (session.floatingComments) "On" else "Off") {
                                        session.setFloatingComments(!session.floatingComments)
                                    }
                                    if (room.hosting) TvRoomButton("Playback permissions") { page = "controls" }
                                    else TvRoomButton("Resync playback") { session.resync() }
                                    Text("Watching · " + room.memberCount, style = MaterialTheme.typography.titleMedium)
                                    room.participants.forEach { Text(it) }
                                }
                                TvRoomButton(if (room.hosting) "End room" else "Leave room") { page = "leave" }
                            }
                        }
                    }
                }
            }
        }
    }
}
