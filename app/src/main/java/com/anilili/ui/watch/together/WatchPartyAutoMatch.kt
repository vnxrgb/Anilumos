package com.anilili.ui.watch.together

import androidx.compose.runtime.*
import com.anilili.data.ProviderCatalog
import com.anilili.data.settings.SettingsStore
import com.anilili.ui.watch.WatchData
import kotlinx.coroutines.delay

private class SourceAttempts {
    val attempted = mutableSetOf<PartySourceKey>()
    var preferredChecked = false
    var switches = 0
    var sweepRequested = false
}

/** Only the authenticated host's episode is followed. All streams are resolved locally using
 * the enabled catalogue; no playback URL or credentials travel through the room. */
@Composable
internal fun WatchPartyAutoMatch(
    session: WatchPartySession,
    data: WatchData,
    onChangeSource: (String, String) -> Unit,
    onRequestAllSources: () -> Unit,
) {
    val room = session.ui
    val hint = session.remoteSourceHint
    val episode = canonicalPartyEpisode(data.current.number.toString())
    val remoteEpisode = session.remoteEpisode
    val current = PartySourceKey(data.provider, data.sourceVariant.route)
    val mismatch = session.cutMismatch
    val exhausted = session.sourceSearchExhausted
    val overrideCut = session.watchDifferentCut
    val attempts = remember(room.code, remoteEpisode, hint?.key, session.sourceRetry) { SourceAttempts() }
    var tick by remember(attempts) { mutableIntStateOf(0) }
    val disabled by SettingsStore.disabledProviders.collectAsState()
    val hideAdult by SettingsStore.hideAdultContent.collectAsState()

    LaunchedEffect(room.code, room.hostReady, room.hosting, episode, remoteEpisode, current, hint,
        data.isResolving, data.chosenStream?.url, data.sourceOptions, data.capabilities,
        data.isLoadingMoreSources, mismatch, exhausted, overrideCut, attempts, tick, disabled, hideAdult) {
        if (!session.isGuest || !room.hostReady || !session.matchesAnime(data.anilistId) ||
            episode != remoteEpisode || data.isResolving || data.chosenStream == null || overrideCut || exhausted) return@LaunchedEffect

        val candidates = data.sourceOptions.filter {
            it.hasCurrentEpisode && it.provider !in disabled && (!hideAdult || !ProviderCatalog.isAdultOnly(it.provider))
        }.map { option ->
            PartySourceCandidate(
                PartySourceKey(option.provider, option.variant.route),
                data.capabilitiesOf(option).audioLanguages + listOfNotNull(ProviderCatalog.declaredLanguage(option.provider)),
                option.recentlyFailed,
            )
        }
        attempts.attempted += current

        // If the host's exact server is already available, prefer it even when runtimes happen
        // to match. Do not lock the guest to a preferred provider that is disabled or unavailable.
        if (!attempts.preferredChecked) {
            val preferred = hint?.key
            if (preferred == null || preferred == current) {
                attempts.preferredChecked = true
            } else if (candidates.any { it.key == preferred && !it.recentlyFailed } && preferred !in attempts.attempted) {
                attempts.preferredChecked = true
                attempts.attempted += preferred
                attempts.switches++
                onChangeSource(preferred.provider, preferred.variant)
                delay(1500)
                tick++
                return@LaunchedEffect
            } else if (!data.isLoadingMoreSources) {
                attempts.preferredChecked = true
            }
        }

        // A new binding must report its actual runtime before trying the next option.
        if (mismatch == null || mismatch.source != current) return@LaunchedEffect
        if (attempts.switches >= MAX_PARTY_SOURCE_SWITCHES) {
            session.finishSourceSearch()
            return@LaunchedEffect
        }
        val next = nextPartySource(candidates, attempts.attempted, hint, current)
        if (next != null) {
            attempts.attempted += next
            attempts.switches++
            onChangeSource(next.provider, next.variant)
            delay(1500)
            tick++
        } else if (!attempts.sweepRequested && !data.isLoadingMoreSources) {
            attempts.sweepRequested = true
            onRequestAllSources()
            delay(1500)
            tick++
        } else if (data.isLoadingMoreSources) {
            // Source validation can stall on a network timeout. Never trap the viewer indefinitely.
            delay(12000)
            session.finishSourceSearch()
        } else {
            session.finishSourceSearch()
        }
    }
}
