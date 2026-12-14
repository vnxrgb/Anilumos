package com.anilili.universal

import java.net.URI

/** Separate from AniList IDs; TMDB IDs are scoped by type. */
enum class UniversalKind { MOVIE, SERIES }

data class UniversalTitle(
    val tmdbId: Int,
    val kind: UniversalKind,
    val title: String,
    val year: Int? = null,
) {
    init { require(tmdbId > 0 && title.isNotBlank()) }
}

data class UniversalRequest(
    val title: UniversalTitle,
    val season: Int? = null,
    val episode: Int? = null,
) {
    init {
        when (title.kind) {
            UniversalKind.MOVIE -> require(season == null && episode == null)
            UniversalKind.SERIES -> require(season != null && season >= 0 && episode != null && episode > 0)
        }
    }
}

enum class UniversalFormat { MP4, HLS, DASH }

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
        host?.lowercase(java.util.Locale.ROOT) in hosts
