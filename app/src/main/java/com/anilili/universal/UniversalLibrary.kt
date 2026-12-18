package com.anilili.universal

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer

@Serializable
internal data class UniversalProgress(
    val request: UniversalRequest,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
) {
    val resumable: Boolean get() = durationMs > 0 && positionMs in 1_000 until durationMs &&
        positionMs.toDouble() / durationMs < 0.95
}

internal fun UniversalTitle.libraryKey(): String =
    "${kind.name}:${archiveIdentifier?.let { "archive:$it" } ?: imdbId?.let { "imdb:$it" } ?: "tmdb:$tmdbId"}"

internal fun UniversalRequest.progressKey(): String = "${title.libraryKey()}:${season ?: "-"}:${episode ?: "-"}"

internal fun updateUniversalHistory(
    existing: List<UniversalProgress>,
    request: UniversalRequest,
    positionMs: Long,
    durationMs: Long,
    now: Long,
): List<UniversalProgress> {
    if (durationMs <= 0 || positionMs < 0) return existing
    val key = request.progressKey()
    val updated = UniversalProgress(request, positionMs.coerceAtMost(durationMs), durationMs, now)
    return (listOf(updated) + existing.filterNot { it.request.progressKey() == key }).take(100)
}

/** Separate from AniList/MAL history; never stores stream URLs or provider credentials. */
internal class UniversalLibrary(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("universal_library", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val historySerializer = ListSerializer(UniversalProgress.serializer())
    private val favoritesSerializer = ListSerializer(UniversalTitle.serializer())

    fun history(): List<UniversalProgress> = runCatching {
        json.decodeFromString(historySerializer, prefs.getString("history", "[]") ?: "[]")
    }.getOrDefault(emptyList())

    fun favorites(): List<UniversalTitle> = runCatching {
        json.decodeFromString(favoritesSerializer, prefs.getString("favorites", "[]") ?: "[]")
    }.getOrDefault(emptyList())

    fun toggle(title: UniversalTitle): List<UniversalTitle> {
        val saved = favorites()
        val key = title.libraryKey()
        val next = if (saved.any { it.libraryKey() == key }) saved.filterNot { it.libraryKey() == key }
            else (listOf(title) + saved).take(200)
        prefs.edit().putString("favorites", json.encodeToString(favoritesSerializer, next)).apply()
        return next
    }

    fun record(request: UniversalRequest, positionMs: Long, durationMs: Long): List<UniversalProgress> {
        val existing = history()
        val next = updateUniversalHistory(existing, request, positionMs, durationMs, System.currentTimeMillis())
        if (next != existing) prefs.edit().putString("history", json.encodeToString(historySerializer, next)).apply()
        return next
    }
}
