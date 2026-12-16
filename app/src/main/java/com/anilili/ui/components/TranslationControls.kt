package com.anilili.ui.components

import androidx.compose.foundation.Image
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
internal fun TranslationAttribution(modifier: Modifier = Modifier) {
    // The supplied official graphic has white lettering on transparent pixels.
    // Use a compact dark backing, never the white rectangle that hid the wordmark.
    Box(modifier.background(Color.Black.copy(alpha = .72f), RoundedCornerShape(6.dp))
        .padding(horizontal = 6.dp, vertical = 4.dp)) {
        Image(painterResource(R.drawable.google_translate_attribution), "Powered by Google Translate",
            Modifier.width(144.dp).aspectRatio(11f), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
    }
}

@Composable
internal fun TranslationLanguageChoice(label: String, selected: String, languages: List<String>,
    enabled: Boolean, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium)
                Text(translationLanguageName(selected), style = MaterialTheme.typography.bodyLarge)
            }
            Text("▾")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.heightIn(max = 300.dp)) {
            languages.forEach { language ->
                DropdownMenuItem(text = { Text(translationLanguageName(language)) }, onClick = { expanded = false; onChange(language) })
            }
        }
    }
}

@Composable
internal fun TranslationDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit,
    confirm: @Composable () -> Unit, dismiss: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth(.94f).fillMaxHeight(.96f), contentAlignment = Alignment.Center) {
            Surface(Modifier.widthIn(max = 620.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(24.dp), color = colors.surface, contentColor = colors.onSurface) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
                    HorizontalDivider()
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { content() }
                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        dismiss?.invoke()
                        confirm()
                    }
                }
            }
        }
    }
}

@Composable
internal fun TranslationMobileData(allowed: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(checked = allowed, onCheckedChange = onChange, enabled = enabled, colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.onSurface, checkmarkColor = MaterialTheme.colorScheme.surface, uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant))
        Text("Allow language model downloads over mobile data", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}
