package com.anilili.universal

import java.net.URI
import kotlinx.serialization.Serializable

/** Separate from AniList IDs; TMDB IDs are scoped by type. */
@Serializable
enum class UniversalKind { MOVIE, SERIES }

@Serializable
data class UniversalTitle(
    val tmdbId: Int,
    val kind: UniversalKind,
    val title: String,
    val year: Int? = null,
    /** Archive items have independent IDs; never match them against TMDB. */
    val archiveIdentifier: String? = null,
    val imdbId: String? = null,
) {
    init {
        require(title.isNotBlank())
        require(when {
            archiveIdentifier != null -> tmdbId == 0 && imdbId == null && archiveIdentifier.matches(Regex("[A-Za-z0-9_.-]{1,100}"))
            imdbId != null -> tmdbId == 0 && imdbId.matches(Regex("tt[0-9]{5,12}"))
            else -> tmdbId > 0
        })
    }
}

@Serializable
data class UniversalRequest(
    val title: UniversalTitle,
    val season: Int? = null,
    val episode: Int? = null,
) {
    init {
        if (title.archiveIdentifier != null) {
            require(season == null && episode == null) // Archive television items are individual broadcasts.
        } else when (title.kind) {
            UniversalKind.MOVIE -> require(season == null && episode == null)
            UniversalKind.SERIES -> require(season != null && season >= 0 && episode != null && episode > 0)
        }
    }
}

enum class UniversalFormat { MP4, HLS, DASH, EMBED }

data class UniversalSubtitle(
    val uri: URI,
    val language: String,
    val mimeType: String,
)

data class UniversalStream(
    val uri: URI,
    val format: UniversalFormat,
    val height: Int? = null,
    val audioLanguage: String? = null,
    val subtitles: List<UniversalSubtitle> = emptyList(),
    val attribution: String,
    val downloadsAllowed: Boolean = false,
) {
    init {
        require(height == null || height > 0)
        require(attribution.isNotBlank())
    }
}

internal fun URI.isReviewedHttps(hosts: Set<String>): Boolean =
    scheme.equals("https", ignoreCase = true) &&
        userInfo == null && fragment == null &&
        (port == -1 || port == 443) &&
        host?.lowercase(java.util.Locale.ROOT)?.let { name ->
            name in hosts || hosts.any { pattern ->
                pattern.startsWith("*.") && name.endsWith(pattern.drop(1)) && name.length > pattern.length - 1
            }
        } == true
