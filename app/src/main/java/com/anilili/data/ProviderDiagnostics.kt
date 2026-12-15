package com.anilili.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ProviderStage { CATALOGUE, SOURCE, PLAYBACK }

data class ProviderDiagnosticRow(
    val catalogue: String? = null,
    val source: String? = null,
    val playback: String? = null,
)

data class ProviderDiagnosticSnapshot(
    val anilistId: Int? = null,
    val rows: Map<String, ProviderDiagnosticRow> = emptyMap(),
)

/** Passive, process-local evidence for the last opened title. No network calls or URLs stored. */
object ProviderDiagnostics {
    private val _state = MutableStateFlow(ProviderDiagnosticSnapshot())
    val state = _state.asStateFlow()

    fun report(snapshot: ProviderDiagnosticSnapshot = state.value): String = buildString {
        appendLine("AniLumos provider compatibility report")
        appendLine("AniList: " + (snapshot.anilistId ?: "not observed"))
        appendLine("Latest observations only; source resolution does not certify playback.")
        appendLine("Provider | Catalogue | Source | Playback")
        snapshot.rows.toSortedMap().forEach { (name, row) ->
            appendLine(listOf(name, row.catalogue, row.source, row.playback).joinToString(" | ") { it ?: "Not observed" })
        }
    }

    @Synchronized
    fun begin(id: Int) {
        if (_state.value.anilistId != id) _state.value = ProviderDiagnosticSnapshot(id)
    }

    @Synchronized
    fun record(id: Int, provider: String, stage: ProviderStage, detail: String) {
        val current = _state.value
        if (current.anilistId != id || provider.isBlank()) return
        if (provider !in current.rows && current.rows.size >= 100) return
        val previous = current.rows[provider] ?: ProviderDiagnosticRow()
        val row = when (stage) {
            ProviderStage.CATALOGUE -> previous.copy(catalogue = detail)
            ProviderStage.SOURCE -> previous.copy(source = detail)
            ProviderStage.PLAYBACK -> previous.copy(playback = detail)
        }
        _state.value = current.copy(rows = current.rows + (provider to row))
    }
}

internal fun providerDiagnosticFailure(e: Exception): String {
    // Never expose exception messages, URLs, credentials or challenge data in this panel.
    val status = Regex("(?i)(?:HTTP|status)\\s*(?:code\\s*)?([45]\\d\\d)")
        .find(e.message.orEmpty())?.groupValues?.getOrNull(1)
    return when {
        status != null -> "HTTP $status"
        e is java.net.SocketTimeoutException -> "Timed out"
        e is java.net.UnknownHostException -> "DNS failure"
        else -> "Request or parsing failed"
    }
}
