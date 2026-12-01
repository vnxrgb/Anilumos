package com.anilili.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.anilili.ui.dialogs.popupGlass
import com.anilili.ui.dialogs.rememberPopupBackdrop

@Composable
internal fun MangaGlassDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val backdrop = rememberPopupBackdrop()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(28.dp)
    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            val bodyLimit = (maxHeight * .65f).coerceAtMost(480.dp)
            Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(shape).popupGlass(backdrop)
                .background(colors.surface.copy(alpha = if (backdrop == null) 1f else .86f))
                .border(1.dp, colors.onSurface.copy(alpha = .18f), shape).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge) { title() }
                    Box(Modifier.heightIn(max = bodyLimit)) { text() }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        dismissButton?.invoke()
                        confirmButton()
                    }
                }
            }
        }
    }
}
