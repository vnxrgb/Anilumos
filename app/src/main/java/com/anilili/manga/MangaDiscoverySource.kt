package com.anilili.manga

import com.anilili.data.AppGraph
import kotlinx.serialization.json.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Discovery data from the app's existing AniList client. External publisher links are not
 * in-app reader adapters and never pass through the parser engine. No persistent catalogue cache. */
internal class MangaDiscoverySource : MangaSource {
    companion object {
        const val ID = "catalog:anilist"
        val GENRES = listOf("Action", "Adventure", "Comedy", "Drama", "Fantasy", "Horror", "Mystery",
            "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller")
    }
    override val id = ID
    override val displayName = "AniList catalogue"
    override val metadataOnly = true
    override val chapterLanguages = emptyList<String>()
    override suspend fun search(query: String, limit: Int): List<MangaTitle> =
        catalogPage(query, MangaKind.ALL, MangaOrder.POPULAR, null, 0, limit.coerceIn(1, 30)).items
    override suspend fun catalogPage(query: String, kind: MangaKind, order: MangaOrder, genre: String?, offset: Int, limit: Int): MangaCatalogPage {
        require(limit in 1..30 && offset >= 0 && offset % limit == 0)
        val country = when (kind) { MangaKind.MANGA -> "JP"; MangaKind.MANHWA -> "KR"; MangaKind.MANHUA -> "CN"; else -> null }
        val page = offset / limit + 1
        val response = AppGraph.aniList.mangaDiscovery(query.trim().take(200), country, genre, order == MangaOrder.RECENT, page, limit)
        val decoded = decodeDiscoveryPage(response, offset, limit)
        return decoded.copy(items = decoded.items.map(::rememberDetails))
    }

    // Bounded, transient cache of full responses, shared by home and details within this screen.
    private val detailCache = LinkedHashMap<String, Pair<Long, MangaTitle>>(96, .75f, true)

    private fun rememberDetails(title: MangaTitle): MangaTitle {
        val complete = title.copy(catalogueDetailsLoaded = true)
        synchronized(detailCache) {
            detailCache[complete.id] = android.os.SystemClock.elapsedRealtime() to complete
            while (detailCache.size > 96) detailCache.remove(detailCache.keys.first())
        }
        return complete
    }

    suspend fun titleById(id: Int): MangaTitle? =
        decodeDiscoveryPage(AppGraph.aniList.mangaSavedUpdates(listOf(id)), 0, 30).items
            .firstOrNull { it.id == id.toString() }?.let(::rememberDetails)

    suspend fun completeDetails(title: MangaTitle): MangaTitle =
        resolveCatalogueDetails(title) { id ->
            val cached = synchronized(detailCache) {
                detailCache[id.toString()]?.takeIf {
                    android.os.SystemClock.elapsedRealtime() - it.first < 5 * 60_000L
                }?.second
            }
            cached ?: titleById(id)
        }
    suspend fun relatedTitles(mangaId: String): List<MangaTitle> {
        val id = mangaId.toIntOrNull()?.takeIf { it > 0 } ?: return emptyList()
        return decodeDiscoveryPage(AppGraph.aniList.mangaRelations(id), 0, 30).items.filter { it.id != mangaId }
    }
    suspend fun recommendedTitles(mangaId: String): List<MangaTitle> {
        val id = mangaId.toIntOrNull()?.takeIf { it > 0 } ?: return emptyList()
        return decodeDiscoveryPage(AppGraph.aniList.mangaRecommendations(id), 0, 24).items.filter { it.id != mangaId }
    }
    override suspend fun chapters(mangaId: String, language: String): List<MangaChapter> = emptyList()
    override suspend fun pages(chapterId: String): List<MangaPage> = throw UnsupportedOperationException("Catalogue only")
}

/** A saved provider link is not a full catalogue title. Resolve only the explicitly linked ID. */
internal suspend fun resolveCatalogueDetails(
    title: MangaTitle, load: suspend (Int) -> MangaTitle?,
): MangaTitle {
    if (title.sourceId != MangaDiscoverySource.ID || title.catalogueDetailsLoaded) return title
    val id = title.id.toIntOrNull()?.takeIf { it > 0 } ?: error("Invalid catalogue title ID")
    val resolved = load(id) ?: error("Catalogue details unavailable")
    check(resolved.sourceId == MangaDiscoverySource.ID && resolved.id == title.id) { "Catalogue title mismatch" }
    return resolved.copy(catalogueDetailsLoaded = true)
}

private fun JsonObject.string(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject
private fun JsonObject.array(key: String): List<JsonElement> = (get(key) as? JsonArray).orEmpty()

internal fun catalogueImage(value: String?): String? {
    val url = value?.toHttpUrlOrNull() ?: return null
    return url.toString().takeIf { url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
        url.host in setOf("s4.anilist.co", "s3.anilist.co", "s.anilist.co") }
}

internal fun officialCatalogueLink(value: String?, label: String): MangaOfficialLink? {
    val url = value?.toHttpUrlOrNull() ?: return null
    if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return null
    val allowed = setOf("anilist.co", "mangaplus.shueisha.co.jp", "www.viz.com", "viz.com", "www.webtoons.com",
        "webtoons.com", "tapas.io", "www.tappytoon.com", "tappytoon.com", "global.manga-up.com",
        "kmanga.kodansha.com", "www.lezhinus.com", "lezhinus.com", "www.azuki.co", "azuki.co")
    return if (url.host in allowed) MangaOfficialLink(label.take(60), url.toString()) else null
}

internal fun decodeDiscoveryPage(page: JsonObject, offset: Int, size: Int): MangaCatalogPage {
    val entries = page.array("media").mapNotNull { raw ->
        val item = raw as? JsonObject ?: return@mapNotNull null
        if ((item["isAdult"] as? JsonPrimitive)?.booleanOrNull != false) return@mapNotNull null
        val id = item.string("id")?.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
        val names = item.obj("title") ?: return@mapNotNull null
        val name = listOf("userPreferred", "english", "romaji", "native").firstNotNullOfOrNull { names.string(it)?.takeIf(String::isNotBlank) } ?: return@mapNotNull null
        val cover = item.obj("coverImage")
        val links = item.array("externalLinks").mapNotNull { link ->
            val obj = link as? JsonObject ?: return@mapNotNull null
            if (obj.string("type") != "STREAMING") return@mapNotNull null
            officialCatalogueLink(obj.string("url"), obj.string("site") ?: "Official publisher")
        }.distinctBy { it.url }.take(8)
        MangaTitle(MangaDiscoverySource.ID, id.toString(), name, cleanMangaDescription(item.string("description").orEmpty()),
            catalogueImage(cover?.string("large")), kind = MangaKind.fromLanguage(when(item.string("countryOfOrigin")) { "JP" -> "ja"; "KR" -> "ko"; "CN" -> "zh"; else -> "" }),
            genres = item.array("genres").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.distinct(),
            status = item.string("status").orEmpty(), year = item.obj("startDate")?.string("year")?.toIntOrNull(),
            alternativeTitles = listOfNotNull(names.string("english"), names.string("romaji"), names.string("native")).filter { it != name }.distinct(),
            largeCoverUrl = catalogueImage(cover?.string("extraLarge")) ?: catalogueImage(cover?.string("large")),
            bannerUrl = catalogueImage(item.string("bannerImage")),
            officialLinks = links + listOfNotNull(officialCatalogueLink(item.string("siteUrl"), "AniList title page")),
            knownChapterCount = item.string("chapters")?.toIntOrNull()?.takeIf { it > 0 },
            averageScore = item.string("averageScore")?.toIntOrNull()?.takeIf { it in 1..100 },
            popularity = item.string("popularity")?.toIntOrNull()?.takeIf { it > 0 },
            malId = item.string("idMal")?.toIntOrNull()?.takeIf { it > 0 },
            publicationDate = item.obj("startDate")?.let { date ->
                val y = date.string("year")?.toIntOrNull()
                val m = date.string("month")?.toIntOrNull()
                val d = date.string("day")?.toIntOrNull()
                if (y != null && m != null && d != null) runCatching { java.time.LocalDate.of(y, m, d).toString() }.getOrNull() else null
            })
    }.distinctBy { it.id }
    val next = (page.obj("pageInfo")?.get("hasNextPage") as? JsonPrimitive)?.booleanOrNull == true
    return MangaCatalogPage(entries, if (next && offset / size < 499) offset + size else null)
}

internal fun cleanMangaDescription(value: String): String =
    value.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
        .replace(Regex("__([^_]+)__"), "$1")
        .replace(Regex("(?<!\\n)\\s+(?=\\d{1,3}\\.\\s)"), "\n")
        .trim()

/** Portrait artwork is a better fit on phones; landscape banners avoid stretching a portrait
 * across a tablet. Keep alternatives distinct and validate each URL before loading. */
internal fun MangaTitle.catalogueArtworkCandidates(hero: Boolean, portrait: Boolean): List<String> {
    val urls = if (hero && !portrait) listOf(bannerUrl, largeCoverUrl, coverUrl)
        else listOf(largeCoverUrl, coverUrl, bannerUrl)
    return urls.mapNotNull(::catalogueImage).distinct()
}
