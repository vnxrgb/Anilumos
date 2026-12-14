package com.anilili.universal

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout

/**
 * Compiled-in adapter contract. No remote code, runtime plugins, or extension loading.
 * The app must independently review a source's permission and delivery domains before registration.
 */
interface UniversalSource {
    val id: String
    val reviewedHosts: Set<String>
    fun supports(request: UniversalRequest): Boolean
    fun streams(request: UniversalRequest): Flow<UniversalStream>
}

enum class SourceFailure { TIMEOUT, UNAVAILABLE }

sealed interface UniversalEvent {
    data class Found(val sourceId: String, val stream: UniversalStream) : UniversalEvent
    data class Failed(val sourceId: String, val reason: SourceFailure) : UniversalEvent
    data class Finished(val sourceId: String) : UniversalEvent
}

/** Request-scoped cancellation, bounded concurrency and independent source failure. */
class UniversalSourceEngine(
    sources: List<UniversalSource>,
    private val maxConcurrent: Int = 3,
    private val timeoutMs: Long = 12_000,
) {
    private val sources = sources.toList()
    init {
        require(maxConcurrent in 1..8 && timeoutMs > 0)
        require(this.sources.map { it.id }.distinct().size == this.sources.size)
        require(this.sources.all { it.id.isNotBlank() && it.reviewedHosts.isNotEmpty() })
    }

    fun resolve(request: UniversalRequest): Flow<UniversalEvent> = flow {
        val seen = mutableSetOf<String>()
        candidates(request).collect { event ->
            if (event !is UniversalEvent.Found || seen.add(
                    listOf(event.sourceId, event.stream.uri.toASCIIString(), event.stream.format.name,
                        event.stream.height?.toString().orEmpty(),
                        event.stream.audioLanguage.orEmpty()).joinToString("|")
                )
            ) emit(event)
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun candidates(request: UniversalRequest): Flow<UniversalEvent> = channelFlow {
        val slots = Semaphore(maxConcurrent)
        for (source in sources) {
            launch {
                slots.withPermit {
                    try {
                        if (source.supports(request)) {
                            val hosts = source.reviewedHosts.map { it.lowercase(java.util.Locale.ROOT) }.toSet()
                            withTimeout(timeoutMs) {
                                source.streams(request).collect { stream ->
                                    if (stream.uri.isReviewedHttps(hosts) &&
                                        stream.subtitles.all { it.uri.isReviewedHttps(hosts) }
                                    ) send(UniversalEvent.Found(source.id, stream))
                                }
                            }
                        }
                    } catch (_: TimeoutCancellationException) {
                        send(UniversalEvent.Failed(source.id, SourceFailure.TIMEOUT))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        send(UniversalEvent.Failed(source.id, SourceFailure.UNAVAILABLE))
                    }
                    send(UniversalEvent.Finished(source.id))
                }
            }
        }
    }
}
