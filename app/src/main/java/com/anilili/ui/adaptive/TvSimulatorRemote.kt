package com.anilili.ui.adaptive

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anilili.BuildConfig

/** Debug-only remote; sends Android key events through the current window rather than tapping targets. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun BoxScope.TvSimulatorRemote() {
    if (!BuildConfig.TV_PHONE_SIMULATOR || BuildConfig.FLAVOR != "tv") return
    val view = LocalView.current
    val inputMode = LocalInputModeManager.current
    var expanded by remember { mutableStateOf(true) }
    var left by remember { mutableStateOf(false) }
    fun send(code: Int) {
        inputMode.requestInputMode(InputMode.Keyboard)
        val time = SystemClock.uptimeMillis()
        view.rootView.dispatchKeyEvent(KeyEvent(time, time, KeyEvent.ACTION_DOWN, code, 0))
        view.rootView.dispatchKeyEvent(KeyEvent(time, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0))
    }
    Column(
        Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)
            .padding(12.dp)
            .background(Color(0xED181820), RoundedCornerShape(16.dp))
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RemoteKey(if (expanded) "Hide" else "Remote", "Toggle simulator remote") { expanded = !expanded }
            if (expanded) RemoteKey("Move", "Move remote to other side") { left = !left }
        }
        if (expanded) {
            RemoteKey("↑", "D-pad up") { send(KeyEvent.KEYCODE_DPAD_UP) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RemoteKey("←", "D-pad left") { send(KeyEvent.KEYCODE_DPAD_LEFT) }
                RemoteKey("OK", "D-pad center") { send(KeyEvent.KEYCODE_DPAD_CENTER) }
                RemoteKey("→", "D-pad right") { send(KeyEvent.KEYCODE_DPAD_RIGHT) }
            }
            RemoteKey("↓", "D-pad down") { send(KeyEvent.KEYCODE_DPAD_DOWN) }
            RemoteKey("Back", "Remote back") { send(KeyEvent.KEYCODE_BACK) }
        }
    }
}

@Composable
private fun RemoteKey(text: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 36.dp).widthIn(min = 42.dp)
            .background(Color(0xFF363645), RoundedCornerShape(9.dp))
            .focusProperties { canFocus = false }
            .semantics { contentDescription = label }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 14.sp)
    }
}
