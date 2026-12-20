package com.anilili.manga

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anilili.data.auth.AccountService
import com.anilili.ui.dialogs.MidnightChoiceRow
import com.anilili.ui.dialogs.MidnightDialogHost
import com.anilili.ui.dialogs.MidnightInlineNotice
import com.anilili.ui.dialogs.MidnightSectionLabel
import com.anilili.ui.profile.AccountAvatar

@Composable
internal fun MangaLibraryAccountSheet(
    service: AccountService,
    connectedAccounts: List<AccountService>,
    list: MangaAccountList?,
    loading: Boolean,
    failed: Boolean,
    onPrimary: (AccountService) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    MidnightDialogHost(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccountAvatar(list?.identity?.avatar, Modifier.size(58.dp), shape = CircleShape)
            Column(Modifier.weight(1f)) {
                Text(list?.identity?.name ?: service.label, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${service.label} · Manga library", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onRefresh, enabled = !loading) { Icon(Icons.Default.Refresh, "Refresh library") }
            IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close account") }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 12.dp))
        if (failed) MidnightInlineNotice("Couldn't load the account list. Refresh to retry.")
        list?.let { data ->
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MangaLibraryStat("${data.entries.size}", "Titles")
                MangaLibraryStat("${data.entries.count { it.status == "CURRENT" || it.status == "REPEATING" }}", "Reading")
                MangaLibraryStat("${data.entries.count { it.status == "COMPLETED" }}", "Completed")
            }
            if (data.unmatched > 0) MidnightInlineNotice("${data.unmatched} MAL titles have no exact AniList catalogue match.")
        }
        Spacer(Modifier.height(18.dp))
        MidnightSectionLabel("Primary library")
        AccountService.entries.forEach { option ->
            val linked = option in connectedAccounts
            MidnightChoiceRow(
                title = option.label,
                subtitle = when {
                    option == service -> "Primary library · syncing"
                    linked -> "Connected · syncing"
                    else -> "Not connected · connect in Settings"
                },
                selected = option == service,
                enabled = linked,
                onSelect = { if (linked && option != service) onPrimary(option) },
                claimInitialFocus = false,
            )
        }
        MidnightInlineNotice("This preference applies to anime and manga. Reading progress and supported list edits still sync to both connected accounts.")
        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Close") }
    }
}

@Composable
private fun MangaLibraryStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
