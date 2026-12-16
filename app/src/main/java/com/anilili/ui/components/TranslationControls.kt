package com.anilili.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import com.anilili.ui.theme.LocalAppColors
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.anilili.R
import com.anilili.data.translation.translationLanguageName

@Composable
internal fun TranslationAttribution(modifier: Modifier = Modifier, compact: Boolean = false) {
    // The supplied official graphic has white lettering on transparent pixels.
    // Use a compact dark backing, never the white rectangle that hid the wordmark.
    Box(modifier.background(Color.Black.copy(alpha = .72f), RoundedCornerShape(6.dp))
        .padding(horizontal = if (compact) 3.dp else 6.dp, vertical = if (compact) 1.dp else 4.dp)) {
        Image(painterResource(R.drawable.google_translate_attribution), "Powered by Google Translate",
            Modifier.width(if (compact) 72.dp else 144.dp).aspectRatio(11f), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}

@Composable
internal fun TranslationLanguageChoice(label: String, selected: String, languages: List<String>,
    enabled: Boolean, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        TranslationChoiceRow(label, translationLanguageName(selected), enabled) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            languages.forEach { language ->
                DropdownMenuItem(text = { Text(translationLanguageName(language)) }, onClick = { expanded = false; onChange(language) })
            }
        }
    }
}

@Composable
private fun TranslationChoiceRow(label: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), color = colors.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(.5.dp, colors.outlineVariant)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }
            Icon(Icons.Default.ArrowDropDown, "Choose $label", tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun <T> TranslationTrackChoice(label: String, selected: T?, choices: List<T>, name: (T) -> String, enabled: Boolean, onChange: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        TranslationChoiceRow(label, selected?.let(name) ?: "No supported subtitles", enabled && choices.isNotEmpty()) { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            choices.forEach { track -> DropdownMenuItem(text = { Text(name(track)) }, onClick = { expanded = false; onChange(track) },
                trailingIcon = { if (selected == track) Icon(Icons.Default.Check, "Selected") }) }
        }
    }
}

@Composable
internal fun TranslationDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit,
    confirm: @Composable () -> Unit, dismiss: (@Composable () -> Unit)? = null,
    maxDialogWidth: androidx.compose.ui.unit.Dp = 840.dp) {
    val colors = LocalAppColors.current.scheme
    MaterialTheme(colorScheme = colors) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth(.94f).fillMaxHeight(.96f), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = maxDialogWidth).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(24.dp), color = colors.surface, contentColor = colors.onSurface) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Close $title") }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { content() }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        dismiss?.invoke()
                        confirm()
                    }
                }
            }
        }
    }
    }
}

@Composable
internal fun TranslationMobileData(allowed: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(checked = allowed, onCheckedChange = onChange, enabled = enabled, colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary, checkmarkColor = MaterialTheme.colorScheme.onPrimary, uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant))
        Text("Download language models over mobile data", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
