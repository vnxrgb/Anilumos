package com.anilili.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anilili.data.ProviderCatalog
import com.anilili.data.ProviderDiagnostics
import com.anilili.data.settings.SettingsStore
import com.anilili.ui.dialogs.MidnightHelper
import com.anilili.ui.dialogs.MidnightSectionLabel
import com.anilili.ui.dialogs.MidnightSettingRow

@Composable
internal fun ProviderDiagnosticsRow() {
    var open by remember { mutableStateOf(false) }
    val snapshot by ProviderDiagnostics.state.collectAsState()
    val disabled by SettingsStore.disabledProviders.collectAsState()
    val hideAdult by SettingsStore.hideAdultContent.collectAsState()
    val pinned by SettingsStore.diagnosticProvider.collectAsState()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    MidnightSettingRow(
        title = "Provider diagnostics",
        description = "Inspect the last opened title's catalogue, source and playback evidence",
        onClick = { open = true },
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Provider diagnostics") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 540.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MidnightHelper(snapshot.anilistId?.let { "AniList $it · current app session" }
                    ?: "Open an anime first, then return here.")
                MidnightHelper("Each stage shows its most recent observation, not a full playback certification. A resolved URL is not proof that video plays. Disabled servers are not tested.")
                MidnightHelper("Single-provider test: " + (pinned?.let(ProviderCatalog::label) ?: "Off") + ". Tap a provider to pin it; reopen the anime. Cooldowns and disabled servers are respected.")
                MidnightSettingRow(title = "Turn off single-provider test", enabled = pinned != null,
                    onClick = { SettingsStore.setDiagnosticProvider(null) })
                MidnightSettingRow(title = "Copy compatibility report", enabled = snapshot.rows.isNotEmpty(),
                    onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(ProviderDiagnostics.report(snapshot))) })
                ProviderCatalog.selectableProviders(hideAdult).forEach { provider ->
                    val row = snapshot.rows[provider]
                    MidnightSettingRow(title = ProviderCatalog.label(provider),
                        description = if (pinned == provider) "Pinned for testing" else "Tap to test only this provider",
                        enabled = provider !in disabled,
                        onClick = { SettingsStore.setDiagnosticProvider(if (pinned == provider) null else provider) })
                    if (provider in disabled) {
                        MidnightHelper("Disabled in settings")
                    } else {
                        MidnightHelper("Catalogue: " + (row?.catalogue ?: "Not observed"))
                        MidnightHelper("Source: " + (row?.source ?: "Not observed"))
                        MidnightHelper("Playback: " + (row?.playback ?: "Not observed"))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
    )
}
