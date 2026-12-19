package com.anilili.ui.watch.together

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
internal fun WatchPartyDialog(session: WatchPartySession, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val room = session.ui
    var name by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    val messages = rememberLazyListState()
    val readyToSend = room.relays > 0 && (room.hosting || room.hostReady)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Watch together") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!room.active) {
                    Text("Each device plays its own stream; only playback commands and chat go through free public relays.")
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(24) },
                        label = { Text("Display name (optional)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = { session.create(name) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Create private room")
                    }
                    OutlinedTextField(
                        value = invite, onValueChange = { invite = it.take(64) },
                        label = { Text("Invitation code") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { session.join(invite, name) },
                        enabled = RoomCode.parse(invite) != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Join room") }
                    if (room.status.isNotBlank()) Text(room.status, color = MaterialTheme.colorScheme.error)
                    Text("Preview · up to 8 people per room. Only share your code with friends.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        if (room.hosting) "You're the host" else "Following the host",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(room.status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(room.code, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                ?.setPrimaryClip(ClipData.newPlainText("Watch together invite", room.code))
                        }) { Text("Copy code") }
                        TextButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Open the same anime in AniLumos, then Watch together → Join room: " + room.code)
                            }
                            context.startActivity(Intent.createChooser(share, "Invite friends"))
                        }) { Text("Share") }
                    }
                    Text(room.memberCount.toString() + " in room · " + room.relays + " relays connected", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = session::resync, enabled = readyToSend) { Text("Resync now") }
                    Text("Chat", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(
                        state = messages,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp, max = 150.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (room.chat.isEmpty()) item { Text("No messages yet.", style = MaterialTheme.typography.bodySmall) }
                        items(room.chat, key = { it.id }) { line ->
                            Column {
                                Text(if (line.mine) "You" else line.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(line.message, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    LaunchedEffect(room.chat.lastOrNull()?.id) {
                        if (room.chat.isNotEmpty()) messages.scrollToItem(room.chat.lastIndex)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = draft, onValueChange = { draft = it.take(500) },
                            label = { Text("Message") }, maxLines = 2,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            enabled = draft.isNotBlank() && readyToSend,
                            onClick = { session.chat(draft); draft = "" },
                        ) { Text("Send") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        dismissButton = if (room.active) {
            { TextButton(onClick = { session.leave(); onDismiss() }) { Text(if (room.hosting) "End room" else "Leave room") } }
        } else null,
    )
}
