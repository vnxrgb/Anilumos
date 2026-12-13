package com.anilili.manga

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.anilumos.manga.engine.OpenComicReader
import com.anilili.playback.DownloadStorage
import java.util.concurrent.TimeUnit
import java.io.ByteArrayOutputStream
import java.io.Closeable
import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun mangaOfflineSupported(): Boolean = true
private fun workName(profile: String, key: String) = "manga-offline-" + profile + "-" + key
internal fun scheduleMangaOffline(context: Context, store: MangaOfflineStore, manga: MangaTitle, chapter: MangaChapter, wifi: Boolean, automatic: Boolean = false) {
    require(eligibleOfflineChapter(chapter))
    val prior = store.read(chapter)
    val entry = store.queue(manga, chapter, wifi, automatic)
    if (entry.state !in setOf(OfflineState.QUEUED, OfflineState.DOWNLOADING)) return
    val request = OneTimeWorkRequestBuilder<MangaOfflineWorker>()
        .setInputData(workDataOf("profile" to store.profileKey, "key" to entry.key, "token" to entry.token))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(if (entry.wifi && !entry.automatic) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresBatteryNotLow(entry.automatic).setRequiresStorageNotLow(entry.automatic).build())
        .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(workName(store.profileKey, entry.key), if (prior?.token == entry.token) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE, request)
}
internal fun pauseMangaOffline(context: Context, store: MangaOfflineStore, key: String) {
    store.pause(key)
    WorkManager.getInstance(context).cancelUniqueWork(workName(store.profileKey, key))
}
internal fun deleteMangaOffline(context: Context, store: MangaOfflineStore, key: String) {
    store.delete(key)
    WorkManager.getInstance(context).cancelUniqueWork(workName(store.profileKey, key))
}
internal suspend fun openMangaOfflineOnline(): MangaSource = openOpenComicSource()

/** Reuse the installed adapter's ordinary reading path. Access restrictions, scoped hosts,
 * cooldowns and image decoding limits are unchanged. Never fetch arbitrary URLs. */
private suspend fun withOfflinePages(context: Context, row: OfflineChapter, block: suspend (Int, suspend (Int) -> ByteArray) -> Unit) {
    val chapter = row.chapter()
    if (chapter.sourceId == OPEN_COMIC_SOURCE_ID) {
        OpenComicReader.open(probe = false).use { reader ->
            val episode = reader.episodes.singleOrNull { it.number.toString() == chapter.id } ?: error("Chapter unavailable")
            block(episode.pageCount) { index -> reader.offlinePage(episode.number, index) }
        }
        return
    }
    val descriptor = reviewedReaderProviders(context).singleOrNull { it.id == chapter.sourceId } ?: error("Provider unavailable")
    val source = descriptor.create { _, _ -> }
    try {
        val title = source.prepareTitle(row.manga)
        require(title.sourceId == chapter.sourceId && title.id == chapter.mangaId) { "Title changed" }
        val verified = source.chapters(title.id, chapter.language).singleOrNull { it.id == chapter.id && it.mangaId == chapter.mangaId && it.language == chapter.language }
            ?: error("Chapter unavailable")
        val pages = source.pages(verified.id)
        require(pages.map { it.index } == pages.indices.toList()) { "Page sequence changed" }
        block(pages.size) { index ->
            val decode = pages[index].decode ?: error("Provider does not offer readable page data")
            // Keep the same bounded high-quality image path used by the online reader.
            val bitmap = decode(3072, 8192)
            try {
                val out = ByteArrayOutputStream()
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "Page encoding failed" }
                require(out.size().toLong() <= MangaOfflineStore.MAX_PAGE)
                out.toByteArray()
            } finally { bitmap.recycle() }
        }
    } finally { (source as? Closeable)?.close() }
}

class MangaOfflineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private fun notification(row: OfflineChapter, done: Int, total: Int): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "manga_offline_downloads"
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channel, "Manga downloads", NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(row.manga.title + " · Chapter " + row.number)
            .setContentText(if (total > 0) "$done / $total pages" else "Preparing chapter")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(total, done, total <= 0)
            .build()
        val id = 0x41000000 or (this.id.hashCode() and 0x00ffffff)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else ForegroundInfo(id, notification)
    }
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val profile = inputData.getString("profile") ?: return@withContext Result.failure()
        val key = inputData.getString("key") ?: inputData.getInt("number", -1).toString()
        val token = inputData.getString("token") ?: return@withContext Result.failure()
        if (!validOfflineKey(key) || !profile.matches(Regex("[a-f0-9]{64}"))) return@withContext Result.failure()
        val store = MangaOfflineStore(applicationContext, profile)
        serial.withLock {
            if (!store.active(key, token)) return@withLock Result.success()
            val row = store.read(key) ?: return@withLock Result.failure()
            try {
                if (row.automatic) MangaSmartDownloads.waitingReason(applicationContext, store)?.let { reason ->
                    store.update(key, token) { it.copy(state = OfflineState.QUEUED, error = reason) }
                    return@withLock Result.retry()
                }
                store.update(key, token) { it.copy(state = OfflineState.DOWNLOADING, error = "") }
                setForeground(notification(row, 0, 0))
                withOfflinePages(applicationContext, row) { count, load ->
                    require(count in 1..MangaOfflineStore.MAX_PAGES)
                    if (row.total > 0 && row.total != count) check(store.resetPartial(key, token))
                    var bytes = 0L
                    for (index in 0 until count) {
                        coroutineContext.ensureActive()
                        if (!store.active(key, token)) throw CancellationException("Download stopped")
                        if (row.automatic) MangaSmartDownloads.waitingReason(applicationContext, store)?.let { reason ->
                            throw MangaSmartDeferred(reason)
                        }
                        var length = store.existing(key, token, index)
                        if (length == 0L) {
                            check(DownloadStorage.freeBytes(applicationContext) > DownloadStorage.HEADROOM_BYTES + MangaOfflineStore.MAX_PAGE) { "Not enough free storage" }
                            val data = load(index)
                            length = data.size.toLong()
                            if (row.automatic && store.automaticBytes() + length > store.smartOptions().limitBytes)
                                throw MangaSmartDeferred("Waiting for manga storage allowance")
                            require(bytes + length <= MangaOfflineStore.MAX_CHAPTER) { "Chapter exceeds storage limit" }
                            coroutineContext.ensureActive()
                            if (!store.putPage(key, token, index, data)) throw CancellationException("Download stopped")
                        }
                        bytes += length
                        require(bytes <= MangaOfflineStore.MAX_CHAPTER) { "Chapter exceeds storage limit" }
                        if (!store.update(key, token) { it.copy(done = index + 1, total = count, bytes = bytes) }) throw CancellationException("Download stopped")
                        setForeground(notification(row, index + 1, count))
                        kotlinx.coroutines.delay(350)
                    }
                    store.update(key, token) { it.copy(state = OfflineState.COMPLETE, done = count, total = count, bytes = bytes) }
                }
                Result.success()
            } catch (e: MangaSmartDeferred) {
                store.update(key, token) { it.copy(state = OfflineState.QUEUED, error = e.message.orEmpty()) }
                Result.retry()
            } catch (e: CancellationException) {
                // WorkManager resumes interrupted work; explicit pause changes the token first.
                store.update(key, token) { it.copy(state = OfflineState.QUEUED) }
                throw e
            } catch (e: Exception) {
                if (row.automatic && runAttemptCount < 3) {
                    store.update(key, token) { it.copy(state = OfflineState.QUEUED, error = "Retrying chapter download") }
                    return@withLock Result.retry()
                }
                store.update(key, token) { it.copy(state = OfflineState.FAILED,
                    error = if (DownloadStorage.freeBytes(applicationContext) <= DownloadStorage.HEADROOM_BYTES + MangaOfflineStore.MAX_PAGE) "Not enough free storage" else "Download interrupted. Retry when connected.") }
                Result.failure()
            }
        }
    }
    companion object { private val serial = Mutex() }
}

private class MangaSmartDeferred(message: String) : Exception(message)
