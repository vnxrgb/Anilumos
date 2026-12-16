package com.anilili.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.anilili.R
import com.anilili.data.translation.translationLanguageName

@Composable
internal fun TranslationAttribution(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.google_translate_attribution), "Powered by Google Translate",
        modifier.background(Color.White).padding(4.dp).height(22.dp).width(240.dp),
        contentScale = androidx.compose.ui.layout.ContentScale.Fit)
}

@Composable
internal fun TranslationLanguageChoice(label: String, selected: String, languages: List<String>,
    enabled: Boolean, onChange: (String) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        languages.forEach { language ->
            FilterChip(selected = selected == language, onClick = { onChange(language) },
                enabled = enabled, label = { Text(translationLanguageName(language), color = if (selected == language) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface) })
        }
    }
}

@Composable
internal fun TranslationDialog(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit,
    confirm: @Composable () -> Unit, dismiss: (@Composable () -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(onDismissRequest = onDismiss,
        modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(.94f),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        containerColor = colors.surface, titleContentColor = colors.onSurface, textContentColor = colors.onSurface,
        title = { Text(title, color = colors.onSurface) }, text = content,
        confirmButton = confirm, dismissButton = dismiss)
}

@Composable
internal fun TranslationMobileData(allowed: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(checked = allowed, onCheckedChange = onChange, enabled = enabled)
        Text("Allow language model downloads over mobile data", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}
