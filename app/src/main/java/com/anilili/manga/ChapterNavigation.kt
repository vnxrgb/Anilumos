package com.anilili.manga

/** Reader direction is a property of chapter numbering, not the provider's response order. */
internal fun chapterNeighbors(current: MangaChapter, catalog: List<MangaChapter>): Pair<MangaChapter?, MangaChapter?> {
    val sameEdition = catalog.filter {
        it.sourceId == current.sourceId && it.mangaId == current.mangaId && it.language == current.language
    }.distinctBy { it.id }
    val number = current.chapterNumber?.toBigDecimalOrNull()
    if (number == null) {
        // Keep navigation for unnumbered specials in the provider's sequence.
        // Infer its direction from numbered entries when possible; legacy lists are descending.
        val known = sameEdition.mapNotNull { it.chapterNumber?.toBigDecimalOrNull() }
        val ordered = if (known.size > 1 && known.first() < known.last()) sameEdition else sameEdition.reversed()
        val index = ordered.indexOfFirst { it.id == current.id }
        return if (index < 0) null to null else ordered.getOrNull(index - 1) to ordered.getOrNull(index + 1)
    }
    val numbered = sameEdition.mapNotNull { chapter ->
        chapter.chapterNumber?.toBigDecimalOrNull()?.let { it to chapter }
    }
    fun neighbor(forward: Boolean): MangaChapter? {
        val candidates = numbered.filter { (n, _) -> if (forward) n > number else n < number }
        val target = (if (forward) candidates.minOfOrNull { it.first } else candidates.maxOfOrNull { it.first }) ?: return null
        val choices = candidates.filter { it.first.compareTo(target) == 0 }.map { it.second }
        return choices.firstOrNull { it.scanlationGroups.toSet() == current.scanlationGroups.toSet() }
            ?: choices.firstOrNull()
    }
    return neighbor(false) to neighbor(true)
}
