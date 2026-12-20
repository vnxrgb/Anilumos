package com.anilili.ui.watch.together

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.anilili.data.profiles.ProfileAvatars

@Composable
internal fun PartyAvatar(name: String, avatar: String?, size: Dp, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val url = partyAvatarUrl(avatar)
    val initial: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize().background(colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(name.trim().firstOrNull()?.uppercase() ?: "?", fontWeight = FontWeight.SemiBold,
                color = partyReadableForeground(colors.onSecondaryContainer, colors.secondaryContainer),
                style = MaterialTheme.typography.labelMedium)
        }
    }
    Box(modifier.size(size).clip(CircleShape)) {
        if (url == null) initial()
        else SubcomposeAsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { initial() }, error = { initial() },
        )
    }
}

@Composable
internal fun PartyProfileRow(session: WatchPartySession, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceVariant,
        contentColor = colors.onSurfaceVariant,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PartyAvatar(session.preferredName.ifBlank { "Guest" }, session.preferredAvatar, 42.dp)
            Column(Modifier.weight(1f)) {
                Text(session.preferredName.ifBlank { "Display name" }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
                Text("Edit name and avatar", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, "Edit room profile", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun PartyProfileEditor(session: WatchPartySession, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val choices by ProfileAvatars.choices.collectAsState()
    val avatars = remember(choices) {
        choices.mapNotNull { choice -> partyAvatarReference(choice.url).takeIf(String::isNotEmpty)?.let { it to choice.name } }
            .distinctBy { it.first }
    }
    var name by rememberSaveable { mutableStateOf(session.preferredName) }
    var chosen by rememberSaveable { mutableStateOf(session.preferredAvatar) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        loading = true
        try { ProfileAvatars.load(context) } finally { loading = false }
    }
    val compact = LocalConfiguration.current.screenHeightDp < 500
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Room profile") },
        shape = RoundedCornerShape(26.dp),
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurface,
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PartyAvatar(name.ifBlank { "Guest" }, chosen, 44.dp)
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(24) }, label = { Text("Display name") },
                        singleLine = true, shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f),
                    )
                }
                if (loading && avatars.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(64.dp),
                    modifier = Modifier.fillMaxWidth().height(if (compact) 108.dp else 240.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    item(key = "initial") {
                        PartyAvatarTile(name.ifBlank { "Guest" }, "", "Initial", chosen.isEmpty()) { chosen = "" }
                    }
                    items(avatars, key = { it.first }) { (reference, label) ->
                        PartyAvatarTile(label, reference, label, chosen == reference) { chosen = reference }
                    }
                }
                if (!loading && avatars.isEmpty()) {
                    Text("Avatars unavailable. You can still use your initial.", color = partyReadableForeground(colors.onSurfaceVariant, colors.surface), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { attempt++ }) { Text("Retry") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { session.updateProfile(name, chosen); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun PartyAvatarTile(name: String, avatar: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            PartyAvatar(name, avatar, 46.dp,
                Modifier.then(if (selected) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier))
            if (selected) Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                Icon(Icons.Default.Check, "Selected", modifier = Modifier.padding(2.dp).size(12.dp))
            }
        }
        Text(label, color = if (selected) colors.onPrimaryContainer else partyReadableForeground(colors.onSurfaceVariant, colors.surface),
            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
