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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal fun mangaOfflineSupported(): Boolean = true
private fun workName(key: String, number: Int) = "manga-offline-" + key + "-" + number
internal fun scheduleMangaOffline(context: Context, store: MangaOfflineStore, chapter: MangaChapter, wifi: Boolean) {
    val prior = store.read(chapter.id.toInt())
    val entry = store.queue(chapter, wifi)
    if (entry.state !in setOf(OfflineState.QUEUED, OfflineState.DOWNLOADING)) return
    val request = OneTimeWorkRequestBuilder<MangaOfflineWorker>()
        .setInputData(workDataOf("profile" to store.profileKey, "number" to entry.number, "token" to entry.token))
        .setConstraints(Constraints.Builder().setRequiredNetworkType(if (entry.wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
        .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(workName(store.profileKey, entry.number), if (prior?.token == entry.token) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE, request)
}
internal fun pauseMangaOffline(context: Context, store: MangaOfflineStore, number: Int) {
    store.pause(number)
    WorkManager.getInstance(context).cancelUniqueWork(workName(store.profileKey, number))
}
internal fun deleteMangaOffline(context: Context, store: MangaOfflineStore, number: Int) {
    store.delete(number)
    WorkManager.getInstance(context).cancelUniqueWork(workName(store.profileKey, number))
}
internal suspend fun openMangaOfflineOnline(): MangaSource = openOpenComicSource()

class MangaOfflineWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private fun notification(number: Int, done: Int, total: Int): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "manga_offline_downloads"
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(channel, "Manga downloads", NotificationManager.IMPORTANCE_LOW))
        val notification = NotificationCompat.Builder(applicationContext, channel)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Pepper & Carrot · Chapter " + number)
            .setContentText(if (total > 0) "$done / $total pages" else "Preparing chapter")
            .setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(total, done, total <= 0)
            .build()
        val id = 0x41000000 or (this.id.hashCode() and 0x00ffffff)
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else ForegroundInfo(id, notification)
    }
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val key = inputData.getString("profile") ?: return@withContext Result.failure()
        val number = inputData.getInt("number", -1)
        val token = inputData.getString("token") ?: return@withContext Result.failure()
        if (number !in 1..250 || !key.matches(Regex("[a-f0-9]{64}"))) return@withContext Result.failure()
        val store = MangaOfflineStore(applicationContext, key)
        serial.withLock {
            if (!store.active(number, token)) return@withLock Result.success()
            try {
                store.update(number, token) { it.copy(state = OfflineState.DOWNLOADING, error = "") }
                setForeground(notification(number, 0, 0))
                OpenComicReader.open(probe = false).use { reader ->
                    val episode = reader.episodes.singleOrNull { it.number == number } ?: error("Chapter is no longer listed by the publisher")
                    require(episode.pageCount in 1..101)
                    var bytes = 0L
                    for (index in 0 until episode.pageCount) {
                        coroutineContext.ensureActive()
                        if (!store.active(number, token)) return@withLock Result.success()
                        var length = store.existing(number, token, index)
                        if (length == 0L) {
                            check(DownloadStorage.freeBytes(applicationContext) > DownloadStorage.HEADROOM_BYTES + MangaOfflineStore.MAX_PAGE) { "Not enough free storage" }
                            val data = reader.offlinePage(number, index)
                            length = data.size.toLong()
                            require(bytes + length <= MangaOfflineStore.MAX_CHAPTER) { "Chapter exceeds storage limit" }
                            coroutineContext.ensureActive()
                            if (!store.putPage(number, token, index, data)) return@withLock Result.success()
                        }
                        bytes += length
                        require(bytes <= MangaOfflineStore.MAX_CHAPTER) { "Chapter exceeds storage limit" }
                        if (!store.update(number, token) { it.copy(done = index + 1, total = episode.pageCount, bytes = bytes) }) return@withLock Result.success()
                        setForeground(notification(number, index + 1, episode.pageCount))
                        kotlinx.coroutines.delay(250)
                    }
                    store.update(number, token) { it.copy(state = OfflineState.COMPLETE, done = episode.pageCount, total = episode.pageCount, bytes = bytes) }
                }
                Result.success()
            } catch (e: CancellationException) {
                // WorkManager resumes interrupted work; explicit pause changes the token first.
                store.update(number, token) { it.copy(state = OfflineState.QUEUED) }
                throw e
            } catch (e: Exception) {
                store.update(number, token) { it.copy(state = OfflineState.FAILED,
                    error = if (DownloadStorage.freeBytes(applicationContext) <= DownloadStorage.HEADROOM_BYTES + MangaOfflineStore.MAX_PAGE) "Not enough free storage" else "Download interrupted. Retry when connected.") }
                Result.failure()
            }
        }
    }
    companion object { private val serial = Mutex() }
}
