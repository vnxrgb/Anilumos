package com.anilili.data

/**
 * Bounded in-session ranking evidence; success means reported playback progress,
 * not just a source URL. No probing, persisted history or extra network calls.
 */
internal class PlaybackHealthRanking(private val nowMs: () -> Long = System::currentTimeMillis) {
    private data class Observation(val played: Boolean, val at: Long)
    private val observations = linkedMapOf<String, Observation>()

    @Synchronized
    fun observe(provider: String, played: Boolean) {
        observations[provider.lowercase()] = Observation(played, nowMs())
        if (observations.size > 100) observations.remove(observations.keys.first())
    }

    @Synchronized
    fun rank(names: List<String>): List<String> {
        val now = nowMs()
        observations.entries.removeAll { now - it.value.at !in 0..15 * 60_000L }
        // Preserve speed ranking and catalogue priority inside each health group.
        return names.sortedBy { name ->
            when (observations[name.lowercase()]?.played) {
                true -> 0
                null -> 1
                false -> 2
            }
        }
    }
}

object ProviderPlaybackHealth {
    private val ranking = PlaybackHealthRanking()
    fun observe(provider: String, played: Boolean) = ranking.observe(provider, played)
    fun rank(names: List<String>): List<String> = ranking.rank(names)
}
