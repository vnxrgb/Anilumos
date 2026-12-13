package com.anilili.playback

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.anilili.data.AppGraph
import com.anilili.data.ProviderCatalog
import com.anilili.data.model.Category
import com.anilili.data.model.SourceVariant
import com.anilili.data.settings.SettingsStore
import com.anilili.diagnostics.DiagnosticsLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Opt-in rolling offline library. Only a completed offline episode may seed a replacement. */
object SmartNextDownloads {
    private const val PREFS = "anilumos_next_download"
    private const val ENABLED = "enabled"
    private const val REMOVE_WATCHED = "remove_watched"
    private const val TAG = "smart-next-episode"
    private const val PROTECTED = "protected_ids"
    private val _enabled = MutableStateFlow(false)
    val enabled = _enabled.asStateFlow()
    private val _removeWatched = MutableStateFlow(false)
    val removeWatched = _removeWatched.asStateFlow()
    private val _protected = MutableStateFlow<Set<String>>(emptySet())
    val protected = _protected.asStateFlow()
    @Volatile private var loaded = false
    @Volatile internal var openOfflineId: String? = null

    @Synchronized fun load(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(ENABLED, false)
        _removeWatched.value = prefs.getBoolean(REMOVE_WATCHED, false)
        _protected.value = prefs.getStringSet(PROTECTED, emptySet()).orEmpty().toSet()
        loaded = true
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        load(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
        _enabled.value = enabled
        EpisodeDownloads.scheduleAutomaticPolicy()
        if (!enabled) WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(TAG)
    }

    fun setRemoveWatched(context: Context, enabled: Boolean) {
        load(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(REMOVE_WATCHED, enabled).apply()
        _removeWatched.value = enabled
    }

    @Synchronized fun setProtected(context: Context, id: String, keep: Boolean) {
        load(context)
        val next = if (keep) _protected.value + id else _protected.value - id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(PROTECTED, next).apply()
        _protected.value = next
    }

    /** Network and battery constraints apply to automatic requests, never to manual downloads. */
    fun allowed(context: Context): Boolean {
        load(context)
        if (!_enabled.value || AppGraph.isTv) return false
        return runCatching {
            val network = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (network.isActiveNetworkMetered) return false
            val wifi = if (Build.VERSION.SDK_INT >= 23) {
                network.getNetworkCapabilities(network.activeNetwork)?.let {
                    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                        it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                } == true
            } else {
                @Suppress("DEPRECATION")
                network.activeNetworkInfo?.let { it.isConnected && it.type == ConnectivityManager.TYPE_WIFI } == true
            }
            if (!wifi) return false
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            level >= 0 && scale > 0 && level * 100 / scale >= 15
        }.getOrDefault(false)
    }

    /** Only consecutive whole episodes; do not invent a number or jump across a missing episode. */
    internal fun nextNumber(watched: String): Double? {
        val n = watched.toDoubleOrNull() ?: return null
        return (n + 1).takeIf { n.isFinite() && n >= 1 && n < Int.MAX_VALUE && n % 1.0 == 0.0 }
    }

    fun finished(context: Context, id: String) {
        load(context)
        if (!_enabled.value || AppGraph.isTv) return
        // Only in-app copies can seed this feature. Exported MP4s remain user-owned.
        if (EpisodeDownloads.downloads(context).value.none { it.id == id && it.isComplete }) return
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "$TAG:$id", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<SmartNextDownloadWorker>()
                    .addTag(TAG)
                    .setInputData(workDataOf("watched_id" to id))
                    .setConstraints(Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build())
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }.onFailure { DiagnosticsLog.throwable("Could not schedule next offline episode", it) }
    }
}

class SmartNextDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val oldId = inputData.getString("watched_id") ?: return Result.failure()
        SmartNextDownloads.load(context)
        if (!SmartNextDownloads.enabled.value || AppGraph.isTv) return Result.success()
        if (!SmartNextDownloads.allowed(context)) return Result.retry()
        return try {
            val downloads = withContext(Dispatchers.Main) { EpisodeDownloads.downloads(context) }
            // The asynchronous download index may not have been loaded after a process restart.
            val old = withTimeoutOrNull(8_000) {
                downloads.first { entries -> entries.any { it.id == oldId } }.first { it.id == oldId }
            } ?: return if (runAttemptCount < 3) Result.retry() else Result.success()
            if (!old.isComplete) return Result.success()
            val meta = old.metadata
            val number = SmartNextDownloads.nextNumber(meta.episodeNumber) ?: return Result.success()
            val nextId = EpisodeDownloads.idFor(meta.anilistId, meta.category, number.toLong().toString())
            val next = downloads.value.firstOrNull { it.id == nextId }
            val exported = withContext(Dispatchers.Main) { EpisodeExport.exported(context).value }
            if (next?.isComplete == true || exported.any { it.downloadId == nextId }) {
                // No file is deleted until a replacement really exists, the old episode is no
                // longer open, and the viewer has separately opted into deletion.
                if (SmartNextDownloads.removeWatched.value && oldId !in SmartNextDownloads.protected.value) {
                    if (SmartNextDownloads.openOfflineId == oldId || PlaybackStatus.isPlaying.value) return Result.retry()
                    val exportState = withContext(Dispatchers.Main) { EpisodeExport.statuses(context).value[oldId]?.state }
                    if (exportState == EpisodeExportState.PENDING || exportState == EpisodeExportState.RUNNING) return Result.retry()
                    if (SmartNextDownloads.enabled.value && SmartNextDownloads.allowed(context)) {
                        // Remove only the app's offline cache; never delete an exported device file.
                        withContext(Dispatchers.Main) {
                            if (SmartNextDownloads.openOfflineId != oldId &&
                                SmartNextDownloads.removeWatched.value &&
                                SmartNextDownloads.enabled.value && oldId !in SmartNextDownloads.protected.value &&
                                EpisodeExport.statuses(context).value[oldId]?.state !in setOf(EpisodeExportState.PENDING, EpisodeExportState.RUNNING))
                                EpisodeDownloads.remove(context, oldId)
                        }
                    }
                }
                return Result.success()
            }
            if (next != null) {
                // Do not override manual pauses, restart failed downloads, or delete the watched
                // copy when the next episode could not be fetched.
                return if ((next.isActive && next.state != EpisodeDownloadState.STOPPED) || next.stopReason == EpisodeDownloads.AUTOMATIC_POLICY_STOP_REASON)
                    Result.retry() else Result.success()
            }
            if (nextId in BulkEpisodeDownloads.pendingIds.value || nextId in EpisodeDownloads.preparingIds.value)
                return Result.retry()
            if (PlaybackStatus.isPlaying.value) return Result.retry()
            val quality = SettingsStore.downloadQuality.value
            if (!DownloadStorage.hasRoomFor(context, quality.maxHeight)) return Result.retry()
            val category = Category.from(meta.category)
            val variant = meta.variant?.let(SourceVariant::fromRoute) ?: SourceVariant.defaultFor(category)
            val catalog = AppGraph.repository.episodes(meta.anilistId)
            val candidate = catalog.providers.asSequence()
                .flatMap { provider -> provider.episodes(ProviderCatalog.dubCapableCategory(provider.name, category)).asSequence() }
                .firstOrNull { it.number == number }
                ?: return Result.success() // finale or not released; keep the watched copy.
            if (!SmartNextDownloads.allowed(context)) return Result.retry()
            val outcome = CompletableDeferred<EpisodeQueueOutcome>()
            withContext(Dispatchers.Main) {
                if (downloads.value.any { it.id == nextId } || nextId in BulkEpisodeDownloads.pendingIds.value) {
                    outcome.complete(EpisodeQueueOutcome.QUEUED)
                } else {
                    BulkEpisodeDownloads.enqueueEpisode(
                        context = context, anilistId = meta.anilistId, seriesTitle = meta.seriesTitle,
                        artworkUrl = meta.artworkUrl, category = category, preferredProvider = meta.provider,
                        variant = variant, episode = candidate, catalog = catalog, quality = quality,
                        hardSubsOnly = meta.hardSubsOnly, automaticNext = true,
                        onOutcome = { outcome.complete(it) },
                    )
                }
            }
            when (withTimeoutOrNull(180_000) { outcome.await() }) {
                EpisodeQueueOutcome.QUEUED, null, EpisodeQueueOutcome.OUT_OF_SPACE -> Result.retry()
                else -> if (!SmartNextDownloads.allowed(context)) Result.retry() else Result.success()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            DiagnosticsLog.throwable("Automatic next episode deferred", e)
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        }
    }
}
