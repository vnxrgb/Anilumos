package com.anilumos.manga.engine

/** Explicit CDN declarations from parser source or targeted device diagnostics; do not trust arbitrary
 * hosts supplied by page JSON, redirects or DNS responses. */
internal object ProviderCdnRegistry {
    // Exact hosts observed in public parser metadata and passing DNS/TLS checks.
    // No new domain suffixes, parser cookies, or redirects to unobserved hosts.
    private val xcomicImageHosts = setOf(
        "i00.img00.org",
        "i00.img01.org",
        "i01.img02.org",
        "i02.img01.org",
        "i02.img02.org",
        "i03.img01.org",
        "i04.img00.org",
        "i04.img01.org",
        "i08.img00.org",
        "i08.img01.org",
        "i08.img02.org",
        "i09.img02.org"
    )
    fun scope(id: String, declared: Set<String>): SourceScope = when {
        // Device report for build 6527af638348: exact image host observed by each provider.
        // Runtime HTTPS, public DNS, certificate checks and image validation still apply.
        id == "VORATOON" -> SourceScope(id, declared, imageDomainHosts = declared,
            exactImageHosts = setOf("cvr.voratoon.id"), imageRedirectHosts = setOf("cvr.voratoon.id"))
        id == "LAMIMANGA" -> SourceScope(id, declared, imageDomainHosts = declared,
            exactImageHosts = setOf("bbb.webtoon168.com"), imageRedirectHosts = setOf("bbb.webtoon168.com"))
        id == "THAIMANGA" -> SourceScope(id, declared, imageDomainHosts = declared,
            exactImageHosts = setOf("img.thaimanga.net"), imageRedirectHosts = setOf("img.thaimanga.net"))
        id == "XCOMIC" -> SourceScope(id, declared, imageDomainHosts = declared,
            exactImageHosts = xcomicImageHosts)
        id == "AINZSCANS" -> SourceScope(id, declared, imageDomainHosts = declared,
            exactImageHosts = setOf("adminv2.ainzscans01.com"))
        id.startsWith("MANGABALL_") -> SourceScope(id, declared + "bulbasaur.poke-black-and-white.net",
            setOf("poke-black-and-white.net"), setOf("bulbasaur.poke-black-and-white.net"), imageDomainHosts = declared)
        // Exact candidate observed in a Chikari PAGE_DOWNLOAD report. Preview validation required.
        id == "CHIKARI" -> SourceScope(id, declared + "cdn.irakich.st",
            imageRedirectHosts = setOf("cdn.irakich.st"), imageDomainHosts = declared)
        else -> SourceScope(id, declared, imageDomainHosts = declared)
    }
}
