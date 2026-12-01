package com.anilumos.manga.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.parsers.model.ContentRating
import org.koitharu.kotatsu.parsers.model.SortOrder

/** One-shot audit of the user's 33 pinned providers. No candidate CDN requests or scope changes.
 * Results are observations of public safe-rated metadata, not proof of image decoding or licensing. */
@RunWith(AndroidJUnit4::class)
class PinnedProviderAuditDeviceTest {
    private val labels = listOf(
        "Arenascans",
        "AthreaScans",
        "Atsu",
        "Chikari",
        "Cứu Truyện",
        "DeathTollScans",
        "DynastyScans",
        "FlameComics",
        "HizoManga",
        "Manga Ball (English)",
        "Manga Ball (German)",
        "Mangadotnet",
        "MangaKatana",
        "TeamXNovel",
        "ThunderScans",
        "WaManga",
        "Komiic",
        "Manga Ball (Chinese)",
        "Manga Ball (Hindi)",
        "Manga Ball (Russian)",
        "MangaDex",
        "MangaZin",
        "Project Suki",
        "RocksManga",
        "ThaiManga",
        "XComic",
        "Manga Ball (Japanese)",
        "AinzScans",
        "LamiManga",
        "Manga Ball (Vietnamese)",
        "Truyện Tranh Đam Mỹ",
        "Voratoon",
        "Манга-тян"
    )

    @Test fun auditPinnedProviders() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val remaining = args.getString("remainingAudit") == "true"
        assumeTrue("Pinned audit not requested", remaining || args.getString("pinnedAudit") == "true")
        val registry = ParserRegistry()
        val profiles = LiveProviderProfiles.all
        check(labels.size == 33 && labels.distinct().size == 33)
        val selected = if (remaining) labels.filter { it in setOf("Manga Ball (Chinese)", "Mangadotnet", "MangaZin", "Манга-тян", "Тruyện Tranh Đam Mỹ", "Truyện Tranh Đam Mỹ") } else labels
        for (label in selected) {
            val profile = profiles.singleOrNull { it.label.equals(label, ignoreCase = true) }
            if (profile == null) {
                report(label, "UNRESOLVED_LABEL")
                continue
            }
            val provider = profile.scope.sourceName
            var catalogue = "NOT_CHECKED"
            var details = "NOT_CHECKED"
            var chapters = "NOT_CHECKED"
            var pages = "NOT_CHECKED"
            val covers = sortedSetOf<String>()
            val images = sortedSetOf<String>()
            fun observe(value: String?, hosts: MutableSet<String>) {
                val url = value?.toHttpUrlOrNull() ?: return
                if (!url.isHttps || url.port != 443 || url.username.isNotEmpty() || url.password.isNotEmpty()) return
                val host = LiveProviderProfiles.domain(url.host) ?: return
                if (hosts.size < 12) hosts.add(host + if (profile.scope.permitsImage(url)) ":SCOPED" else ":CANDIDATE")
            }
            var stage = ProbeStage.SELECT_TITLE
            val completed = try {
                withTimeoutOrNull(45_000L) {
                    SourceSession(profile.scope).use { session ->
                        val repository = ParserRepository(registry, profile.scope, session)
                        val result = repository.browse("", 0, SortOrder.POPULARITY)
                        catalogue = if (result.titles.isEmpty()) "EMPTY" else "OK"
                        val sample = result.titles.firstOrNull { it.contentRating == ContentRating.SAFE }
                        if (sample == null) {
                            details = "NO_EXPLICIT_SAFE_SAMPLE"
                        } else {
                            observe(sample.coverUrl, covers)
                            observe(sample.largeCoverUrl, covers)
                            stage = ProbeStage.DETAILS
                            val detailed = repository.details(sample)
                            if (detailed.contentRating == ContentRating.SAFE) {
                                details = "OK"
                                observe(detailed.coverUrl, covers)
                                observe(detailed.largeCoverUrl, covers)
                                val chapter = detailed.chapters.orEmpty().firstOrNull()
                                chapters = if (chapter == null) "EMPTY" else "OK"
                                if (chapter != null) {
                                    stage = ProbeStage.PAGE_LIST
                                    val list = repository.pages(detailed, chapter)
                                    pages = if (list.isEmpty()) "EMPTY" else "OK"
                                    list.take(20).forEach { observe(it.url, images) }
                                }
                            } else details = "NOT_SAFE"
                        }
                    }
                    true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val reason = compatibilityFailure(stage, e)
                report(provider, "ERROR stage=${reason.stage} reason=${reason.reason} host=${reason.candidateHost.orEmpty()} http=${reason.status ?: ""}")
                false
            }
            report(provider, "catalogue=$catalogue details=$details chapters=$chapters pages=$pages coverHosts=${covers.joinToString(",")} pageHosts=${images.joinToString(",")} result=${if (completed == null) "TIMEOUT" else if (completed) "OBSERVED" else "ERROR"}")
        }
        report("TOTAL", "${selected.size} requested; observations only")
    }

    @Test fun auditRocksMangaPageParser() = runBlocking {
        assumeTrue("RocksManga audit not requested",
            InstrumentationRegistry.getArguments().getString("rocksAudit") == "true")
        val registry = ParserRegistry()
        val profile = LiveProviderProfiles.all.single { it.scope.sourceName == "ROCKSMANGA" }
        val completed = withTimeoutOrNull(90_000L) {
            var samples = 0
            SourceSession(profile.scope).use { session ->
                val repository = ParserRepository(registry, profile.scope, session)
                val catalogue = repository.browse("", 0, SortOrder.POPULARITY)
                for (title in catalogue.titles.filter { it.contentRating == ContentRating.SAFE }.take(3)) {
                    val detailed = repository.details(title)
                    if (detailed.contentRating != ContentRating.SAFE) continue
                    for (chapter in detailed.chapters.orEmpty().take(2)) {
                        samples++
                        try {
                            val pages = repository.pages(detailed, chapter)
                            report("ROCKSMANGA", "sample=$samples pageList=${if (pages.isEmpty()) "EMPTY" else "OK"} count=${pages.size}")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ProviderAccessException) {
                            report("ROCKSMANGA", "sample=$samples ACCESS_RESTRICTED status=${e.status}")
                            return@withTimeoutOrNull true
                        } catch (e: org.koitharu.kotatsu.parsers.exception.ParseException) {
                            val message = e.shortMessage.orEmpty()
                            val reason = when {
                                message.startsWith("Page container 'div#ch-images' not found") -> "EXPECTED_CONTAINER_MISSING"
                                message.startsWith("No images found with selector 'img.preload-image'") -> "EXPECTED_IMAGE_SELECTOR_EMPTY"
                                else -> "OTHER_PARSE_FAILURE"
                            }
                            report("ROCKSMANGA", "sample=$samples pageList=$reason")
                        } catch (e: Exception) {
                            report("ROCKSMANGA", "sample=$samples pageList=${compatibilityFailure(ProbeStage.PAGE_LIST, e).reason}")
                        }
                    }
                }
            }
            report("ROCKSMANGA", "samples=$samples; metadata only")
            true
        }
        if (completed == null) report("ROCKSMANGA", "AUDIT_TIMEOUT")
    }

    private fun report(provider: String, message: String) {
        android.util.Log.i("MangaPinnedAudit", "$provider | $message")
    }
}
