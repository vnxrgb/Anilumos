package com.anilumos.manga.engine

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.parsers.model.ContentRating
import org.koitharu.kotatsu.parsers.model.SortOrder

/** Opt-in metadata-only check. Never downloads candidate CDN images or changes production scope. */
@RunWith(AndroidJUnit4::class)
class CdnAssociationDeviceTest {
    @Test fun lamiMangaAssociation() = runBlocking {
        verify("LAMIMANGA", setOf("ccc.webtoon168.com", "server1.webtoon168.com"))
    }
    @Test fun xComicAssociation() = runBlocking {
        verify("XCOMIC", setOf("i09.img02.org"))
    }
    @Test fun voratoonAssociation() = runBlocking {
        verify("VORATOON", setOf("cdn.voratoon.com"))
    }

    private suspend fun verify(provider: String, expected: Set<String>) {
        assumeTrue("No one-shot CDN metadata check requested",
            InstrumentationRegistry.getArguments().getString("cdnAssociation") == "true")
        val registry = ParserRegistry()
        val profile = LiveProviderProfiles.all.singleOrNull { it.scope.sourceName == provider }
            ?: error("Provider profile missing: $provider")
        val observed = mutableSetOf<String>()
        fun observe(value: String?) {
            val url = value?.toHttpUrlOrNull() ?: return
            if (url.isHttps && url.port == 443 && url.username.isEmpty() &&
                url.password.isEmpty() && url.host in expected) observed.add(url.host)
        }
        SourceSession(profile.scope).use { session ->
            val repository = ParserRepository(registry, profile.scope, session)
            val catalog = try {
                repository.browse("", 0, SortOrder.POPULARITY)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw compatibilityFailure(ProbeStage.SELECT_TITLE, e)
            }
            // Bounded public metadata checks; no image body retrieval and no credential reuse.
            val titles = catalog.titles.filter { it.contentRating == ContentRating.SAFE }.take(3)
            for (title in titles) {
                observe(title.coverUrl)
                observe(title.largeCoverUrl)
                if (observed.containsAll(expected)) break
                try {
                    val detailed = repository.details(title)
                    if (detailed.contentRating != ContentRating.SAFE) continue
                    observe(detailed.coverUrl)
                    observe(detailed.largeCoverUrl)
                    val chapter = detailed.chapters.orEmpty().firstOrNull() ?: continue
                    repository.pages(detailed, chapter).forEach { page -> observe(page.url) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ProviderAccessException) {
                    throw compatibilityFailure(ProbeStage.DETAILS, e)
                } catch (e: Exception) {
                    val diagnostic = compatibilityFailure(ProbeStage.DETAILS, e)
                    android.util.Log.i("MangaCdnAssociation", "$provider: ${diagnostic.reason}")
                }
                if (observed.containsAll(expected)) break
            }
        }
        android.util.Log.i("MangaCdnAssociation", "$provider observed=${observed.sorted()} missing=${(expected - observed).sorted()}")
        assertTrue("$provider observed=${observed.sorted()} missing=${(expected - observed).sorted()}; no image downloaded",
            observed.containsAll(expected))
    }
}
