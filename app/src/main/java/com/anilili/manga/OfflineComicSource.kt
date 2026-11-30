package com.anilili.manga

import android.content.Context
import java.io.Closeable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Same title/chapter identities for local and online reading. No network access on an offline hit. */
internal class OfflineComicSource(private val store: MangaOfflineStore) : MangaSource, Closeable {
    override val id = OPEN_COMIC_SOURCE_ID
    override val displayName = "Pepper & Carrot"
    override val languageTag = "en"
    override val chapterLanguages = listOf("en")
    override val sourceCategory = "Open webcomic"
    private val mutex = Mutex()
    private var delegate: MangaSource? = null
    @Volatile private var closed = false
    private suspend fun online(): MangaSource = mutex.withLock {
        check(!closed)
        delegate ?: openMangaOfflineOnline().also { source ->
            if (closed) { (source as? Closeable)?.close(); error("Source closed") }
            delegate = source
        }
    }
    override suspend fun search(query: String, limit: Int) = listOf(openComicTitle).filter { it.title.contains(query, true) }.take(limit)
    override suspend fun chapters(mangaId: String, language: String): List<MangaChapter> {
        require(mangaId == openComicTitle.id)
        val local = store.all().filter { it.manga.sourceId == id && store.completedFiles(it.key).isNotEmpty() }.map { it.chapter() }
        return try { (online().chapters(mangaId, "en") + local).distinctBy { it.id }.sortedByDescending { it.id.toIntOrNull() ?: 0 } }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { if (local.isNotEmpty()) local else throw e }
    }
    override suspend fun pages(chapterId: String): List<MangaPage> {
        val number = chapterId.toIntOrNull()?.takeIf { it in 1..250 } ?: error("Invalid chapter")
        val local = store.pages(number.toString())
        return local.ifEmpty { online().pages(chapterId) }
    }
    override suspend fun artwork(mangaId: String): Any? {
        require(mangaId == openComicTitle.id)
        return store.all().filter { it.manga.sourceId == id }.firstNotNullOfOrNull { store.completedFiles(it.key).firstOrNull() }?.let { android.net.Uri.fromFile(it) }
    }
    override fun close() { closed = true; (delegate as? Closeable)?.close(); delegate = null }
}

/** Local-only adapter for the Downloads destination; independent of provider availability. */
internal class DownloadedMangaSource(private val title: MangaTitle, private val store: MangaOfflineStore) : MangaSource {
    override val id = title.sourceId
    override val displayName = id.substringAfter("engine:")
    private fun records() = store.all().filter { it.manga.sourceId == id && it.manga.id == title.id && it.state == OfflineState.COMPLETE }
    override suspend fun search(query: String, limit: Int): List<MangaTitle> = listOf(title).filter { it.title.contains(query, true) }.take(limit)
    override suspend fun chapters(mangaId: String, language: String): List<MangaChapter> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        require(mangaId == title.id)
        records().filter { store.completedFiles(it.key).isNotEmpty() }.map { it.chapter() }
    }
    override suspend fun pages(chapterId: String): List<MangaPage> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val row = records().singleOrNull { it.chapter().id == chapterId } ?: error("Chapter unavailable offline")
        store.pages(row.key).also { require(it.isNotEmpty()) { "Downloaded files missing" } }
    }
    override suspend fun artwork(mangaId: String): Any? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        require(mangaId == title.id)
        records().firstNotNullOfOrNull { store.completedFiles(it.key).firstOrNull() }?.let { android.net.Uri.fromFile(it) }
    }
}
