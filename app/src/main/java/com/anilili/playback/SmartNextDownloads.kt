package com.anilili.playback

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Opt-in rolling offline library. Prefetch during playback; only finished episodes may be removed. */
object SmartNextDownloads {
    private const val PREFS = "anilumos_next_download"
    private const val ENABLED = "enabled"
    private const val REMOVE_WATCHED = "remove_watched"
    private const val TAG = "smart-next-episode"
    private const val PROTECTED = "protected_ids"
    private const val FINISHED = "finished_ids"
    private val completedIds = MutableStateFlow<Set<String>>(emptySet())
    internal fun wasFinished(id: String): Boolean = id in completedIds.value

    internal fun shouldPrefetch(positionMs: Long, durationMs: Long): Boolean =
        durationMs >= 60_000L && positionMs >= 0L && positionMs.toDouble() / durationMs >= 0.60

    internal fun upcomingNumbers(first: Double, count: Int): List<Double> =
        List(count.takeIf { it in listOf(1, 2, 3, 5) } ?: 1) { first + it }
    private val _enabled = MutableStateFlow(false)
    val enabled = _enabled.asStateFlow()
    private val _removeWatched = MutableStateFlow(false)
    val removeWatched = _removeWatched.asStateFlow()
    private val _protected = MutableStateFlow<Set<String>>(emptySet())
    val protected = _protected.asStateFlow()
    data class Options(
        val count: Int = 1,
        val storageGb: Int = 5,
        val requireSubtitles: Boolean = true,
        val chargingOnly: Boolean = false,
        val followReleases: Boolean = false,
        val wifiOnly: Boolean = true,
    )
    private val _options = MutableStateFlow(Options())
    val options = _options.asStateFlow()
    private val _status = MutableStateFlow<Map<String, String>>(emptyMap())
    val status = _status.asStateFlow()
    internal val workerLock = Mutex()
    @Synchronized internal fun report(id: String, message: String?) {
        _status.value = if (message == null) _status.value - id else _status.value + (id to message)
    }

    @Synchronized fun setOptions(context: Context, value: Options) {
        load(context)
        val safe = value.copy(count = value.count.takeIf { it in listOf(1, 2, 3, 5) } ?: 1,
            storageGb = value.storageGb.coerceIn(1, 20))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("count", safe.count).putInt("storage_gb", safe.storageGb)
            .putBoolean("require_subtitles", safe.requireSubtitles)
            .putBoolean("charging_only", safe.chargingOnly)
            .putBoolean("follow_releases", safe.followReleases)
            .putBoolean("wifi_only", safe.wifiOnly).apply()
        _options.value = safe
        EpisodeDownloads.scheduleAutomaticPolicy()
    }

    internal fun readyForReplacement(entry: EpisodeDownload, requireSubtitles: Boolean): Boolean =
        entry.isComplete && (!requireSubtitles || Category.from(entry.metadata.category) == Category.DUB ||
            entry.metadata.hardSubsOnly || entry.metadata.variant == SourceVariant.HARD_SUB.route ||
            (!entry.subtitlesPending && entry.subtitleDownloaded > 0))

    // A conservative admission estimate, including partially downloaded and reserved episodes.
    internal fun hasBudget(entries: List<EpisodeDownload>, estimate: Long, storageGb: Int): Boolean {
        val used = entries.filter { it.metadata.automaticNext }.sumOf {
            if (it.isComplete) it.bytesDownloaded.coerceAtLeast(0)
            else maxOf(it.bytesDownloaded, it.contentLength ?: estimate)
        }
        return used <= storageGb.toLong() * 1024 * 1024 * 1024 - estimate
    }

    @Volatile private var loaded = false
    @Volatile internal var openOfflineId: String? = null

    @Synchronized fun load(context: Context) {
        if (loaded) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(ENABLED, false)
        _removeWatched.value = prefs.getBoolean(REMOVE_WATCHED, false)
        _protected.value = prefs.getStringSet(PROTECTED, emptySet()).orEmpty().toSet()
        completedIds.value = prefs.getStringSet(FINISHED, emptySet()).orEmpty().toSet()
        _options.value = Options(
            count = prefs.getInt("count", 1).takeIf { it in listOf(1, 2, 3, 5) } ?: 1,
            storageGb = prefs.getInt("storage_gb", 5).coerceIn(1, 20),
            requireSubtitles = prefs.getBoolean("require_subtitles", true),
            chargingOnly = prefs.getBoolean("charging_only", false),
            followReleases = prefs.getBoolean("follow_releases", false),
            wifiOnly = prefs.getBoolean("wifi_only", true),
        )
        loaded = true
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        load(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ENABLED, enabled).apply()
        _enabled.value = enabled
        EpisodeDownloads.scheduleAutomaticPolicy()
        if (!enabled) {
            _status.value = emptyMap()
            WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(TAG)
        }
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

    /** A non-null reason pauses automatic work; manual downloads are unaffected. */
    fun waitingReason(context: Context): String? {
        load(context)
        if (!_enabled.value || AppGraph.isTv) return "Smart Downloads off"
        return runCatching {
            val network = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val capabilities = network.getNetworkCapabilities(network.activeNetwork)
            if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true)
                return "Waiting for connection"
            if (_options.value.wifiOnly && (network.isActiveNetworkMetered ||
                    !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)))
                return "Waiting for Wi-Fi"
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level < 0 || scale <= 0 || level * 100 / scale < 15) return "Waiting for battery"
            val charging = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (_options.value.chargingOnly && charging != BatteryManager.BATTERY_STATUS_CHARGING &&
                charging != BatteryManager.BATTERY_STATUS_FULL) return "Waiting for charging"
            null
        }.getOrElse { "Waiting for device conditions" }
    }
    fun allowed(context: Context): Boolean = waitingReason(context) == null

    /** Only consecutive whole episodes; do not invent a number or jump across a missing episode. */
    internal fun nextNumber(watched: String): Double? {
        val n = watched.toDoubleOrNull() ?: return null
        return (n + 1).takeIf { n.isFinite() && n >= 1 && n < Int.MAX_VALUE && n % 1.0 == 0.0 }
    }

    private fun workName(id: String, prefetch: Boolean) = if (prefetch) "$TAG:$id:prefetch" else "$TAG:$id"

    internal fun followRelease(context: Context, id: String, startedAt: Long, prefetch: Boolean) {
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            workName(id, prefetch), ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<SmartNextDownloadWorker>()
                .addTag(TAG)
                .setInputData(workDataOf("watched_id" to id, "started_at" to startedAt, "prefetch" to prefetch))
                .setInitialDelay(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                .build(),
        )
    }

    fun prefetch(context: Context, id: String): Boolean = schedule(context, id, prefetch = true)

    @Synchronized internal fun recordFinished(context: Context, id: String) {
        if (wasFinished(id)) return
        val next = completedIds.value + id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(FINISHED, next).apply()
        completedIds.value = next
    }

    fun finished(context: Context, id: String) {
        load(context)
        if (!_enabled.value || AppGraph.isTv) return
        if (EpisodeDownloads.downloads(context).value.none { it.id == id && it.isComplete }) return
        recordFinished(context, id)
        schedule(context, id, prefetch = false)
    }

    private fun schedule(context: Context, id: String, prefetch: Boolean): Boolean {
        load(context)
        if (!_enabled.value || AppGraph.isTv) return false
        // Only in-app copies seed this feature. Exported MP4s remain user-owned.
        if (EpisodeDownloads.downloads(context).value.none { it.id == id && it.isComplete }) return false
        report(id, "Queued for Smart Downloads")
        return runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                workName(id, prefetch), ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<SmartNextDownloadWorker>()
                    .addTag(TAG)
                    .setInputData(workDataOf("watched_id" to id, "started_at" to System.currentTimeMillis(), "prefetch" to prefetch))
                    .setConstraints(Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .setRequiresStorageNotLow(true)
                        .build())
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                    .build(),
            )
            true
        }.onFailure { DiagnosticsLog.throwable("Could not schedule next offline episode", it) }.getOrDefault(false)
    }
}

class SmartNextDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = SmartNextDownloads.workerLock.withLock { process() }

    private suspend fun process(): Result {
        val context = applicationContext
        val oldId = inputData.getString("watched_id") ?: return Result.failure()
        // Old preview work was scheduled only at episode end; retain its cleanup semantics.
        val prefetch = inputData.getBoolean("prefetch", false)
        SmartNextDownloads.load(context)
        fun finish(): Result {
            SmartNextDownloads.report(oldId, null)
            return Result.success()
        }
        fun defer(reason: String): Result {
            SmartNextDownloads.report(oldId, reason)
            return Result.retry()
        }
        if (!SmartNextDownloads.enabled.value || AppGraph.isTv) return finish()
        SmartNextDownloads.waitingReason(context)?.let { return defer(it) }
        return try {
            val downloads = withContext(Dispatchers.Main) { EpisodeDownloads.downloads(context) }
            val old = withTimeoutOrNull(8_000) {
                downloads.first { entries -> entries.any { it.id == oldId } }.first { it.id == oldId }
            } ?: return if (runAttemptCount < 3) defer("Loading offline library") else finish()
            if (!old.isComplete) return finish()
            // The episode-end worker takes over a prefetch once playback has completed.
            if (prefetch && SmartNextDownloads.wasFinished(oldId)) return finish()
            val meta = old.metadata
            // Migrate outstanding episode-end jobs from the previous preview. A newer completed
            // episode advances older workers too, so they never recreate consumed downloads.
            if (!prefetch) SmartNextDownloads.recordFinished(context, oldId)
            var first = SmartNextDownloads.nextNumber(meta.episodeNumber) ?: return finish()
            while (first < Int.MAX_VALUE && SmartNextDownloads.wasFinished(
                    EpisodeDownloads.idFor(meta.anilistId, meta.category, first.toLong().toString()))) {
                first += 1.0
            }
            val opts = SmartNextDownloads.options.value
            val category = Category.from(meta.category)
            val variant = meta.variant?.let(SourceVariant::fromRoute) ?: SourceVariant.defaultFor(category)
            val quality = SettingsStore.downloadQuality.value
            val estimate = DownloadStorage.estimatedEpisodeBytes(quality.maxHeight)
            val startedAt = inputData.getLong("started_at", System.currentTimeMillis())
            var immediateReady = false
            var waiting: String? = null
            var missingReplacementSubtitles = false
            var catalog: com.anilili.data.model.EpisodesResult? = null
            suspend fun removeWatchedIfSafe(): Boolean {
                if (prefetch || !immediateReady || !SmartNextDownloads.removeWatched.value ||
                    oldId in SmartNextDownloads.protected.value) return true
                if (SmartNextDownloads.openOfflineId == oldId ||
                    (SmartNextDownloads.openOfflineId == null && PlaybackStatus.isPlaying.value)) return false
                val nextId = EpisodeDownloads.idFor(meta.anilistId, meta.category, first.toLong().toString())
                return withContext(Dispatchers.Main) {
                    val replacement = downloads.value.firstOrNull { it.id == nextId }
                    val exportState = EpisodeExport.statuses(context).value[oldId]?.state
                    if (replacement == null || !SmartNextDownloads.readyForReplacement(
                            replacement, SmartNextDownloads.options.value.requireSubtitles) ||
                        exportState == EpisodeExportState.PENDING || exportState == EpisodeExportState.RUNNING)
                        false
                    else {
                        if (SmartNextDownloads.enabled.value && SmartNextDownloads.removeWatched.value &&
                            oldId !in SmartNextDownloads.protected.value &&
                            SmartNextDownloads.openOfflineId != oldId &&
                            (SmartNextDownloads.openOfflineId != null || !PlaybackStatus.isPlaying.value)) {
                            EpisodeDownloads.remove(context, oldId)
                            true
                        } else !SmartNextDownloads.enabled.value || !SmartNextDownloads.removeWatched.value ||
                            oldId in SmartNextDownloads.protected.value
                    }
                }
            }
            for ((offset, number) in SmartNextDownloads.upcomingNumbers(first, opts.count).withIndex()) {
                val nextId = EpisodeDownloads.idFor(meta.anilistId, meta.category, number.toLong().toString())
                // A newer completed episode owns its own rolling window. Never re-download it.
                if (SmartNextDownloads.wasFinished(nextId)) continue
                val next = downloads.value.firstOrNull { it.id == nextId }
                if (next != null) {
                    if (SmartNextDownloads.readyForReplacement(next, opts.requireSubtitles)) {
                        if (offset == 0) immediateReady = true
                        continue
                    }
                    if (next.isComplete) {
                        if (next.subtitlesPending) waiting = "Saving subtitles"
                        else if (offset == 0) missingReplacementSubtitles = true
                        continue
                    }
                    if (next.metadata.automaticNext && next.canRetry && runAttemptCount < 5) {
                        withContext(Dispatchers.Main) { EpisodeDownloads.retry(context, nextId) }
                        waiting = "Retrying Smart Download"
                        continue
                    }
                    if ((next.isActive && next.state != EpisodeDownloadState.STOPPED) ||
                        next.stopReason == EpisodeDownloads.AUTOMATIC_POLICY_STOP_REASON) {
                        waiting = "Downloading upcoming episodes"
                        continue
                    }
                    // Never resume a user pause or retry a manual download automatically.
                    continue
                }
                // An exported file is never deleted or automatically replaced. Do not duplicate it.
                if (withContext(Dispatchers.Main) { EpisodeExport.exported(context).value.any { it.downloadId == nextId } }) {
                    continue
                }
                if (nextId in BulkEpisodeDownloads.pendingIds.value || nextId in EpisodeDownloads.preparingIds.value) {
                    waiting = "Preparing upcoming episodes"
                    continue
                }
                // Prefetch while the current offline episode is still playing.
                SmartNextDownloads.waitingReason(context)?.let { return defer(it) }
                if (!DownloadStorage.hasRoomFor(context, quality.maxHeight) ||
                    !SmartNextDownloads.hasBudget(downloads.value, estimate, opts.storageGb)) {
                    // If the first replacement is ready, release only the watched cache to free space.
                    if (!prefetch && immediateReady && removeWatchedIfSafe()) return finish()
                    return defer("Waiting for storage allowance")
                }
                // Wait for earlier reservations to reach the Media3 index before admitting more bytes.
                if (BulkEpisodeDownloads.pendingIds.value.any { pending -> downloads.value.none { it.id == pending } } ||
                    EpisodeDownloads.preparingIds.value.any { pending -> downloads.value.none { it.id == pending } })
                    return defer("Waiting for download queue")
                val currentCatalog = catalog ?: AppGraph.repository.episodes(meta.anilistId).also { catalog = it }
                val candidate = currentCatalog.providers.asSequence()
                    .flatMap { provider -> provider.episodes(ProviderCatalog.dubCapableCategory(provider.name, category)).asSequence() }
                    .firstOrNull { it.number == number }
                if (candidate == null) {
                    if (opts.followReleases && System.currentTimeMillis() - startedAt < TimeUnit.DAYS.toMillis(14)) {
                        val info = AppGraph.repository.animeInfo(meta.anilistId)
                        val total = info?.episodes
                        if ((total == null && info?.status != "FINISHED" && info?.status != "CANCELLED") ||
                            (total != null && number <= total)) {
                            SmartNextDownloads.report(oldId, "Waiting for episode ${number.toLong()} release")
                            SmartNextDownloads.followRelease(context, oldId, startedAt, prefetch)
                            return Result.success()
                        }
                    }
                    break
                }
                val outcome = CompletableDeferred<EpisodeQueueOutcome>()
                withContext(Dispatchers.Main) {
                    if (downloads.value.any { it.id == nextId } || nextId in BulkEpisodeDownloads.pendingIds.value) {
                        outcome.complete(EpisodeQueueOutcome.QUEUED)
                    } else {
                        BulkEpisodeDownloads.enqueueEpisode(
                            context = context, anilistId = meta.anilistId, seriesTitle = meta.seriesTitle,
                            artworkUrl = meta.artworkUrl, category = category, preferredProvider = meta.provider,
                            variant = variant, episode = candidate, catalog = currentCatalog, quality = quality,
                            hardSubsOnly = meta.hardSubsOnly, automaticNext = true,
                            onOutcome = { outcome.complete(it) },
                        )
                    }
                }
                when (withTimeoutOrNull(180_000) { outcome.await() }) {
                    EpisodeQueueOutcome.QUEUED -> {
                        // Media3 transfers remain serial; queue the rest without waiting for each file.
                        if (withTimeoutOrNull(10_000) { downloads.first { entries -> entries.any { it.id == nextId } } } == null)
                            return defer("Preparing upcoming episodes")
                        waiting = "Downloading upcoming episodes"
                    }
                    null -> return defer("Preparing upcoming episodes")
                    EpisodeQueueOutcome.OUT_OF_SPACE -> return defer("Waiting for storage")
                    else -> if (runAttemptCount < 5) waiting = "Retrying episode resolution"
                }
            }
            // Keep the seed until the requested window has been admitted and transferred.
            waiting?.let { return defer(it) }
            if (!removeWatchedIfSafe()) return defer("Waiting to replace watched episode")
            if (!prefetch && missingReplacementSubtitles && SmartNextDownloads.removeWatched.value) {
                SmartNextDownloads.report(oldId, "Offline subtitles missing; watched episode kept")
                Result.success()
            } else finish()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            DiagnosticsLog.throwable("Automatic next episode deferred", e)
            if (runAttemptCount < 5) defer("Retrying Smart Downloads") else finish()
        }
    }
}
