package com.anilili.ui.watch.together

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.anilili.data.settings.ThemeBackground

/** The video contributes colour, never transparency behind a text line. */
internal fun partyPanelBackground(base: Color, scene: Color, strength: Float, theme: ThemeBackground): Color {
    if (theme == ThemeBackground.AMOLED) return Color.Black
    val opaqueBase = base.copy(alpha = 1f)
    if (scene.alpha <= 0f || strength <= 0f) return opaqueBase
    val amount = strength.coerceIn(0f, 1f) * scene.alpha * (if (theme == ThemeBackground.LIGHT) .14f else .20f)
    return lerp(opaqueBase, scene.copy(alpha = 1f), amount).copy(alpha = 1f)
}

internal fun partyContrast(foreground: Color, background: Color): Float {
    val first = foreground.compositeOver(background).luminance()
    val second = background.luminance()
    return (maxOf(first, second) + .05f) / (minOf(first, second) + .05f)
}

internal fun partyReadableForeground(preferred: Color, background: Color): Color {
    if (partyContrast(preferred, background) >= 4.5f) return preferred
    return if (partyContrast(Color.White, background) >= partyContrast(Color.Black, background)) Color.White else Color.Black
}

/** Keep all actual events, but group rapid pause/resume actions by the same actor in the UI. */
internal fun groupPartyChat(lines: List<PartyChat>): List<List<PartyChat>> {
    val result = mutableListOf<List<PartyChat>>()
    val playback = Regex("^(.+) (paused playback|resumed playback)$")
    fun actor(line: PartyChat): String? = if (line.activity) playback.matchEntire(line.message)?.groupValues?.get(1) else null
    for (line in lines) {
        val previous = result.lastOrNull()
        val name = actor(line)
        if (previous != null && name != null && actor(previous.last()) == name) {
            result[result.lastIndex] = previous + line
        } else result.add(listOf(line))
    }
    return result
}
