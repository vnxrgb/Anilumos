package com.anilili.manga

import android.content.Context
import org.json.JSONObject
import org.json.JSONArray

data class MangaSaved(val title: MangaTitle, val bookmarked: Boolean, val chapterId: String?, val page: Int, val updated: Long, val chapterNumber: String? = null, val pageCount: Int = 0)

/** Local reading library scoped to the active profile. IDs are namespaced by provider. */
class MangaReadingStore(context: Context, profileId: String?) {
    private val prefs = context.getSharedPreferences("manga_reading_" + (profileId ?: "default"), Context.MODE_PRIVATE)
    private fun key(title: MangaTitle) = "${title.sourceId}:${title.id}"

    fun all(): List<MangaSaved> = prefs.all.values.mapNotNull { value ->
        runCatching {
            val j = JSONObject(value as String)
            MangaSaved(
                MangaTitle(if (j.getString("source") == "kotatsu:mangadex") "mangadex" else j.getString("source"), if (j.getString("source") == "kotatsu:mangadex") j.getString("id").substringAfter('|') else j.getString("id"), j.getString("title"), j.optString("description"), j.optString("cover").takeIf { it.isNotBlank() },
                    runCatching { MangaKind.valueOf(j.optString("kind")) }.getOrDefault(MangaKind.OTHER),
                    j.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(), j.optString("status"), j.optInt("year").takeIf { it > 0 },
                    j.optJSONArray("authors")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
                    j.optJSONArray("alternativeTitles")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(), j.optString("largeCover").takeIf { it.isNotBlank() }, j.optBoolean("unrated", false), knownChapterCount = j.optInt("knownChapterCount").takeIf { it > 0 }, averageScore = j.optInt("averageScore").takeIf { it in 1..100 }, popularity = j.optInt("popularity").takeIf { it > 0 }, bannerUrl = j.optString("bannerUrl").takeIf { it.isNotBlank() }, malId = j.optInt("malId").takeIf { it > 0 }),
                j.optBoolean("bookmarked"), j.optString("chapter").takeIf { it.isNotBlank() },
                j.optInt("page").coerceAtLeast(0), j.optLong("updated"), j.optString("chapterNumber").takeIf { it.isNotBlank() }, j.optInt("pageCount")
            )
        }.getOrNull()
    }.filter { it.title.sourceId == MangaDiscoverySource.ID || it.title.sourceId == LocalMangaSource.ID || it.title.sourceId.startsWith("engine:") || it.title.sourceId == OPEN_COMIC_SOURCE_ID }.map { if (it.title.sourceId == MangaDiscoverySource.ID) it.copy(title = it.title.copy(coverUrl = catalogueImage(it.title.coverUrl), largeCoverUrl = catalogueImage(it.title.largeCoverUrl), bannerUrl = catalogueImage(it.title.bannerUrl))) else it.copy(title = it.title.copy(coverUrl = null, largeCoverUrl = null, bannerUrl = null)) }.sortedByDescending { it.updated }.distinctBy { key(it.title) }

    // Store only the exact catalogue identity explicitly selected before entering a provider.
    fun linkCatalogue(provider: MangaTitle, catalogue: MangaTitle) {
        if (catalogue.sourceId != MangaDiscoverySource.ID || provider.sourceId == catalogue.sourceId) return
        val id = catalogue.id.toIntOrNull()?.takeIf { it > 0 } ?: return
        prefs.edit().putString("catalogue_link:" + key(provider), "$id:" + (catalogue.malId ?: 0))
            .putString("catalogue_cover:" + key(provider), catalogueImage(catalogue.largeCoverUrl ?: catalogue.coverUrl).orEmpty()).apply()
    }
    fun linkedCover(provider: MangaTitle): String? = catalogueImage(prefs.getString("catalogue_cover:" + key(provider), null))
    fun linkedCatalogue(provider: MangaTitle): MangaTitle? {
        if (provider.sourceId == MangaDiscoverySource.ID) return provider
        val raw = prefs.getString("catalogue_link:" + key(provider), null) ?: return null
        val id = raw.substringBefore(':').toIntOrNull()?.takeIf { it > 0 } ?: return null
        val malId = raw.substringAfter(':', "").toIntOrNull()?.takeIf { it > 0 }
        return all().firstOrNull { it.title.sourceId == MangaDiscoverySource.ID && it.title.id == id.toString() }?.title
            ?: MangaTitle(MangaDiscoverySource.ID, id.toString(), provider.title, "", linkedCover(provider), malId = malId)
    }

    fun saved(title: MangaTitle): MangaSaved? = all().firstOrNull { it.title.sourceId == title.sourceId && it.title.id == title.id }

    fun hiddenFromList(title: MangaTitle): Boolean = prefs.getBoolean("hidden_list:" + key(title), false)
    fun removeFromList(title: MangaTitle) {
        prefs.edit().putBoolean("hidden_list:" + key(title), true).apply()
        bookmark(title, false)
    }

    fun bookmark(title: MangaTitle, value: Boolean) {
        if (value) prefs.edit().remove("hidden_list:" + key(title)).apply()
        val old = saved(title)
        write(title, value, old?.chapterId, old?.page ?: 0, old?.chapterNumber, old?.pageCount ?: 0)
    }

    fun hiddenFromContinue(title: MangaTitle): Boolean = prefs.getBoolean("hidden_continue:" + key(title), false)
    fun hideFromContinue(title: MangaTitle) {
        prefs.edit().putBoolean("hidden_continue:" + key(title), true).apply()
    }

    fun progress(title: MangaTitle, chapterId: String, page: Int, chapterNumber: String? = null, pageCount: Int = 0) {
        prefs.edit().remove("hidden_continue:" + key(title)).apply()
        write(title, saved(title)?.bookmarked ?: false, chapterId, page.coerceAtLeast(0), chapterNumber, pageCount)
    }

    private fun chapterBookmarkKey(title: MangaTitle, chapterId: String) = "chapter_bookmark:" + key(title) + ":" + chapterId
    fun isChapterBookmarked(title: MangaTitle, chapterId: String): Boolean = prefs.getBoolean(chapterBookmarkKey(title, chapterId), false)
    fun bookmarkChapter(title: MangaTitle, chapterId: String, value: Boolean) {
        prefs.edit().putBoolean(chapterBookmarkKey(title, chapterId), value).apply()
    }

    private fun pageBookmarkKey(title: MangaTitle, chapterId: String) = "page_bookmarks:" + key(title) + ":" + chapterId
    fun pageBookmarks(title: MangaTitle, chapterId: String): Set<Int> =
        prefs.getStringSet(pageBookmarkKey(title, chapterId), emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.filter { it >= 0 }.toSet()
    fun bookmarkPage(title: MangaTitle, chapterId: String, page: Int, value: Boolean) {
        val old = pageBookmarks(title, chapterId)
        val next = if (value) old + page else old - page
        prefs.edit().putStringSet(pageBookmarkKey(title, chapterId), next.map { it.toString() }.toSet()).apply()
    }
    private fun categoryKey(title: MangaTitle) = "category:" + key(title)
    fun category(title: MangaTitle): String? = prefs.getString(categoryKey(title), null)
    fun categories(): List<String> = prefs.all.filterKeys { it.startsWith("category:") }.values.filterIsInstance<String>().filter { it.isNotBlank() }.distinct().sorted()
    fun setCategory(title: MangaTitle, value: String?) {
        val clean = value?.trim()?.take(60).orEmpty()
        if (clean.isEmpty()) prefs.edit().remove(categoryKey(title)).apply()
        else prefs.edit().putString(categoryKey(title), clean).apply()
    }

    private fun write(title: MangaTitle, bookmarked: Boolean, chapterId: String?, page: Int, chapterNumber: String?, pageCount: Int) {
        val j = JSONObject().put("source", title.sourceId).put("id", title.id)
            .put("title", title.title).put("description", title.description).put("cover", title.coverUrl.orEmpty())
            .put("bookmarked", bookmarked).put("chapter", chapterId.orEmpty()).put("page", page)
            .put("updated", System.currentTimeMillis()).put("chapterNumber", chapterNumber.orEmpty()).put("pageCount", pageCount)
            .put("kind", title.kind.name).put("genres", JSONArray(title.genres)).put("status", title.status).put("year", title.year ?: 0)
            .put("authors", JSONArray(title.authors)).put("alternativeTitles", JSONArray(title.alternativeTitles)).put("largeCover", title.largeCoverUrl.orEmpty()).put("unrated", title.unrated).put("knownChapterCount", title.knownChapterCount ?: 0).put("averageScore", title.averageScore ?: 0).put("popularity", title.popularity ?: 0).put("bannerUrl", title.bannerUrl.orEmpty()).put("malId", title.malId ?: 0)
        prefs.edit().putString(key(title), j.toString()).apply()
    }
}
