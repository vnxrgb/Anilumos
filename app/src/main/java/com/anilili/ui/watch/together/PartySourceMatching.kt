package com.anilili.ui.watch.together

import com.anilili.ui.watch.normalizeLanguage
import kotlin.math.abs

internal data class PartySourceKey(val provider: String, val variant: String)
internal data class PartySourceHint(val key: PartySourceKey, val audioLanguage: String = "")
internal data class PartyCutMismatch(val source: PartySourceKey, val localDuration: Long, val hostDuration: Long)
internal data class PartySourceCandidate(val key: PartySourceKey, val audioLanguages: Set<String> = emptySet(), val recentlyFailed: Boolean = false)

internal const val MAX_PARTY_SOURCE_SWITCHES = 5
internal fun partyDurationsMismatch(local: Long, host: Long): Boolean =
    local > 0 && host > 0 && abs(local - host) > 20_000L

private val providerId = Regex("[A-Za-z0-9_-]{1,64}")
private val languageTag = Regex("[A-Za-z]{2,3}([-_][A-Za-z0-9]{2,8}){0,2}")
internal fun partySourceHint(provider: String, variant: String, audio: String): PartySourceHint? {
    if (!providerId.matches(provider) || variant !in setOf("sub", "hsub", "ssub", "dub")) return null
    val language = audio.takeIf { languageTag.matches(it) && !it.equals("und", true) }.orEmpty()
    return PartySourceHint(PartySourceKey(provider, variant), language)
}

internal fun nextPartySource(
    candidates: List<PartySourceCandidate>,
    attempted: Set<PartySourceKey>,
    hint: PartySourceHint?,
    current: PartySourceKey,
): PartySourceKey? {
    val preferred = hint?.key ?: current
    val language = normalizeLanguage(hint?.audioLanguage)
    return candidates.asSequence().filter { it.key !in attempted && !it.recentlyFailed }
        .sortedWith(compareByDescending<PartySourceCandidate> { it.key == preferred }
            .thenByDescending { language != null && it.audioLanguages.any { raw -> normalizeLanguage(raw) == language } }
            .thenByDescending { (it.key.variant == "dub") == (preferred.variant == "dub") }
            .thenByDescending { it.key.provider == preferred.provider }
            .thenByDescending { it.key.variant == preferred.variant })
        .firstOrNull()?.key
}
