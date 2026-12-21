package com.anilili.ui.watch.together

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
internal fun ScanTvPartyCode() {
    val context = LocalContext.current
    var invite by remember { mutableStateOf<TvCompanionInvite?>(null) }
    var error by remember { mutableStateOf("") }
    var scanning by remember { mutableStateOf(false) }
    OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !scanning, onClick = {
        scanning = true
        error = ""
        val unavailable = "Scanner unavailable. Check Google Play services and try again."
        runCatching {
            GmsBarcodeScanning.getClient(context, GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()).startScan()
                .addOnSuccessListener { result ->
                    invite = TvCompanionInvite.parse(result.rawValue.orEmpty())
                    if (invite == null) error = "Scan the code under Watch together → Pair phone on your TV."
                }
                .addOnFailureListener { error = unavailable }
                .addOnCompleteListener { scanning = false }
        }.onFailure { scanning = false; error = unavailable }
    }) { Text("Scan TV QR code") }
    if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error)
    invite?.let { PhonePartyRemote(it) { invite = null } }
}

@Composable
private fun PhonePartyRemote(invite: TvCompanionInvite, dismiss: () -> Unit) {
    val client = remember(invite) { TvCompanionClient(invite) }
    val lock = remember { Mutex() }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(TvCompanionState()) }
    var draft by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    suspend fun request(action: String, value: String = "") {
        lock.withLock {
            try {
                state = client.send(action, value)
                connected = state.active
                if (action != "status") {
                    problem = if (state.accepted) "" else "Command declined by TV."
                    if (action == "chat" && state.accepted && draft == value) draft = ""
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { connected = false }
        }
    }
    fun send(action: String, value: String = "") {
        if (busy || !connected) return
        busy = true
        scope.launch { try { request(action, value) } finally { busy = false } }
    }
    var attempted by remember { mutableStateOf(false) }
    LaunchedEffect(client) {
        while (true) {
            request("status")
            attempted = true
            delay(if (connected) 1500L else 3500L)
        }
    }
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!connected) dismiss()
        else if (!closing) {
            closing = true
            scope.launch {
                kotlinx.coroutines.withTimeoutOrNull(4000L) { request("disconnect") }
                dismiss()
            }
        }
    }
    Dialog(onDismissRequest = close) {
        Surface(shape = RoundedCornerShape(28.dp)) {
            Column(Modifier.fillMaxWidth().imePadding().padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("TV companion", style = MaterialTheme.typography.titleLarge)
                if (!connected) {
                    Text(when {
                        !attempted -> "Connecting…"
                        !state.active && state.status.isNotEmpty() -> state.status
                        else -> "TV unavailable. Check the local network or scan a new code."
                    })
                } else {
                    Text("Room " + state.code + " · " + state.status)
                    Text(state.control + " · " + partyPlaybackTime(state.position))
                    if (state.canControl) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton({ send("rewind") }, enabled = !busy) { Text("−10s") }
                        Button({ send(if (state.playing) "pause" else "play") }, enabled = !busy) {
                            Text(if (state.playing) "Pause" else "Play")
                        }
                        TextButton({ send("forward") }, enabled = !busy) { Text("+10s") }
                    }
                    if (problem.isNotBlank()) Text(problem, color = MaterialTheme.colorScheme.error)
                    PartyMessageInput(draft, { draft = it }, { send("chat", draft) })
                    Button({ send("chat", draft) }, enabled = !busy && draft.isNotBlank()) { Text("Send") }
                    state.chat.asReversed().forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    TextButton({ send("floating", (!state.floating).toString()) }, enabled = !busy) {
                        Text("Floating comments · " + if (state.floating) "On" else "Off")
                    }
                    Text(state.members.joinToString(" · "))
                    if (state.hosting) {
                        state.requests.forEach { person ->
                            Text(person.name + " wants to join")
                            Row {
                                TextButton({ send("approve", person.id) }, enabled = !busy) { Text("Approve") }
                                TextButton({ send("deny", person.id) }, enabled = !busy) { Text("Decline") }
                            }
                        }
                        Text("Playback permissions", style = MaterialTheme.typography.titleMedium)
                        Row {
                            TextButton({ send("host") }, enabled = !busy) { Text("Host only") }
                            TextButton({ send("everyone") }, enabled = !busy) { Text("Everyone") }
                        }
                        state.delegates.forEach { member ->
                            TextButton({ send("delegate", member.id) }, enabled = !busy) { Text("Allow " + member.name) }
                        }
                    } else TextButton({ send("resync") }, enabled = !busy) { Text("Resync playback") }
                }
                TextButton(close, enabled = !closing) { Text(if (closing) "Disconnecting…" else "Close remote") }
            }
        }
    }
}
