package com.anilili.universal

import com.anilili.data.cache.AppCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Internet Archive's documented public search/metadata APIs; no scraper, account, or API key.
 * Only explicit public-domain or permissive CC BY records in selected archival collections.
 * Archive rights statements are supplied by depositors; they are not a legal guarantee.
 */
class ArchiveMediaSource(private val cache: AppCache) : UniversalSource {
    override val id = "internet-archive"
    override val reviewedHosts = setOf("*.archive.org")
    private val root = "https://archive.org/".toHttpUrl()
    private val client = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        .callTimeout(20, TimeUnit.SECONDS).build()

    override fun supports(request: UniversalRequest): Boolean = request.title.archiveIdentifier != null

    suspend fun browse(kind: UniversalKind, query: String, page: Int): List<ArchiveEntry> {
        require(page in 1..100)
        val collection = collection(kind)
        val licenses = allowedLicenses.joinToString(" OR ") { "\"$it\"" }
        // Strip query syntax; the viewer is searching titles, not supplying a Solr expression.
        val words = query.take(120).replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim()
        val titleFilter = if (words.isBlank()) "" else " AND title:\"$words\""
        val url = root.newBuilder().addPathSegment("advancedsearch.php")
            .addQueryParameter("q", "collection:$collection AND mediatype:movies AND licenseurl:($licenses)$titleFilter")
            .addQueryParameter("fl[]", "identifier").addQueryParameter("fl[]", "title")
            .addQueryParameter("fl[]", "year").addQueryParameter("fl[]", "licenseurl")
            .addQueryParameter("fl[]", "creator")
            .addQueryParameter("rows", "24").addQueryParameter("page", page.toString())
            .addQueryParameter("sort[]", "downloads desc").addQueryParameter("output", "json").build()
        val result = cache.getOrFetch("universal:archive:search:$url", JsonObject.serializer(), 30 * 60 * 1000L) { fetch(url) }
        return result.obj("response")?.arr("docs").orEmpty().mapNotNull { node ->
            val item = node as? JsonObject ?: return@mapNotNull null
            val identifier = item.str("identifier")?.takeIf { validIdentifier(it) } ?: return@mapNotNull null
            val name = item.str("title")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val license = item.values("licenseurl").firstOrNull(::allowedLicense) ?: return@mapNotNull null
            ArchiveEntry(UniversalTitle(0, kind, name, item.str("year")?.toIntOrNull(), identifier), license,
                item.values("creator").joinToString(", "))
        }.distinctBy { it.title.archiveIdentifier }
    }

    override fun streams(request: UniversalRequest): Flow<UniversalStream> = flow {
        val identifier = request.title.archiveIdentifier ?: return@flow
        if (!validIdentifier(identifier)) return@flow
        val url = root.newBuilder().addPathSegment("metadata").addPathSegment(identifier).build()
        val result = fetch(url)
        val metadata = result.obj("metadata") ?: return@flow
        if (metadata.str("identifier") != identifier || metadata.str("mediatype") != "movies" ||
            collection(request.title.kind) !in metadata.values("collection") ||
            metadata.str("access-restricted-item")?.equals("true", true) == true ||
            result.str("is_dark")?.equals("true", true) == true
        ) return@flow
        val license = metadata.values("licenseurl").firstOrNull(::allowedLicense) ?: return@flow
        val dir = result.str("dir") ?: return@flow
        val parts = dir.trim('/').split('/')
        if (parts.size != 3 || parts[1] != "items" || parts[2] != identifier ||
            !parts[0].matches(Regex("[0-9]+"))) return@flow
        val servers = listOfNotNull(result.str("d1"), result.str("d2"))
            .filter { it.matches(Regex("ia[0-9]+(?:\\.us)?\\.archive\\.org")) }.distinct()
        val credit = listOf(metadata.str("title") ?: request.title.title,
            metadata.values("creator").joinToString(", "), license, "https://archive.org/details/$identifier")
            .filter { it.isNotBlank() }.joinToString(" · ")
        val candidates = result.arr("files").orEmpty().mapNotNull { it as? JsonObject }
            .filter { f ->
                val name = f.str("name").orEmpty()
                name.endsWith(".mp4", ignoreCase = true) && !name.contains('/') && !name.contains('\\') &&
                    f.str("private")?.equals("true", true) != true &&
                    (f.str("format")?.contains("MPEG4", true) == true || f.str("format")?.contains("h.264", true) == true)
            }.sortedBy { if (it.str("format") == "h.264") 0 else 1 }.take(3)
        for (file in candidates) {
            val name = file.str("name") ?: continue
            for (server in servers) {
                val media = "https://$server/".toHttpUrl().newBuilder()
                parts.forEach { media.addPathSegment(it) }
                media.addPathSegment(name)
                emit(UniversalStream(URI(media.build().toString()), UniversalFormat.MP4,
                    height = file.str("height")?.toIntOrNull()?.takeIf { it > 0 },
                    attribution = credit, downloadsAllowed = false))
            }
        }
    }

    private suspend fun fetch(url: HttpUrl): JsonObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "AniLumos/UniversalMediaPreview").build()
        client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Archive request failed: HTTP ${response.code}" }
            Json.parseToJsonElement(checkNotNull(response.body).string()).jsonObject
        }
    }
    companion object {
        internal fun collection(kind: UniversalKind) = if (kind == UniversalKind.MOVIE) "feature_films" else "classic_tv"
        internal fun validIdentifier(id: String) = id.matches(Regex("[A-Za-z0-9_.-]{1,100}")) && id != "." && id != ".."
        private val licensePaths = listOf("publicdomain/mark/1.0/", "publicdomain/zero/1.0/", "licenses/publicdomain/",
            "licenses/by/2.0/", "licenses/by/2.5/", "licenses/by/3.0/", "licenses/by/4.0/",
            "licenses/by-sa/3.0/", "licenses/by-sa/4.0/")
        internal val allowedLicenses = licensePaths.flatMap { path ->
            listOf("http://creativecommons.org/$path", "https://creativecommons.org/$path")
        }.toSet()
        internal fun allowedLicense(value: String) = value.trim().let {
            (if (it.endsWith('/')) it else "$it/") in allowedLicenses
        }
    }
}

data class ArchiveEntry(val title: UniversalTitle, val license: String, val creator: String)
private fun JsonObject.obj(key: String) = get(key) as? JsonObject
private fun JsonObject.arr(key: String) = get(key) as? JsonArray
private fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull
private fun JsonObject.values(key: String): List<String> = when (val value = get(key)) {
    is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    is JsonPrimitive -> listOfNotNull(value.contentOrNull)
    else -> emptyList()
}
