package com.anilili.ui.watch.together

// The TV profile picker already fetches and caches AniList's character catalogue.
// Share a short, canonical image reference, never an arbitrary remote URL or a photo.
private const val AVATAR_CDN = "https://s4.anilist.co/file/anilistcdn/character/"
internal const val MAX_PARTY_AVATAR_REFERENCE = 144
private val avatarReferencePattern = Regex("(large|medium)/[A-Za-z0-9_-]{1,120}\\.(jpg|jpeg|png|webp)")

internal fun validPartyAvatarReference(reference: String?): String =
    reference?.takeIf { it.length <= MAX_PARTY_AVATAR_REFERENCE && avatarReferencePattern.matches(it) }.orEmpty()

internal fun partyAvatarReference(url: String): String =
    if (url.startsWith(AVATAR_CDN)) validPartyAvatarReference(url.removePrefix(AVATAR_CDN)) else ""

internal fun partyAvatarUrl(reference: String?): String? =
    validPartyAvatarReference(reference).takeIf(String::isNotEmpty)?.let { AVATAR_CDN + it }
