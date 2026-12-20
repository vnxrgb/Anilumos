package com.anilili.manga

internal data class MangaChapterUpdate(val status: String, val progress: Int)

/** Null status is a confirmed absent list entry, not a failed lookup. */
internal fun mangaChapterUpdate(
    status: String?,
    progress: Int,
    completed: Int,
    knownChapterCount: Int?,
    finishedSeries: Boolean,
): MangaChapterUpdate? {
    if (completed <= progress || completed <= 0) return null
    if (knownChapterCount != null && completed > knownChapterCount) return null
    if (status != null && status !in setOf("CURRENT", "PLANNING")) return null
    val nextStatus = if (finishedSeries && completed == knownChapterCount) "COMPLETED" else "CURRENT"
    return MangaChapterUpdate(nextStatus, completed)
}
