package com.anilili.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
                enabled = enabled, label = { Text(translationLanguageName(language)) })
        }
    }
}
