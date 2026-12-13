package com.anilili.manga

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import com.anilili.data.profiles.Profiles

internal data class MangaSmartOptions(
    val enabled: Boolean = false, val count: Int = 1, val storageGb: Int = 2,
    val replaceRead: Boolean = false, val chargingOnly: Boolean = false,
    val followReleases: Boolean = false, val wifiOnly: Boolean = true,
) {
    val limitBytes: Long get() = storageGb.toLong() * 1024 * 1024 * 1024
}

internal object MangaSmartDownloads {
    @Volatile var openKey: String? = null

    fun waitingReason(context: Context, store: MangaOfflineStore): String? {
        val options = store.smartOptions()
        if (!options.enabled || offlineProfileKey(Profiles.activeId.value) != store.profileKey) return "Smart Downloads inactive"
        return runCatching {
            val network = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = network.getNetworkCapabilities(network.activeNetwork)
            if (caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) != true) return "Waiting for connection"
            if (options.wifiOnly && (network.isActiveNetworkMetered || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)))
                return "Waiting for Wi-Fi"
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (level < 0 || scale <= 0 || level * 100 / scale < 15) return "Waiting for battery"
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (options.chargingOnly && status != BatteryManager.BATTERY_STATUS_CHARGING &&
                status != BatteryManager.BATTERY_STATUS_FULL) return "Waiting for charging"
            null
        }.getOrElse { "Waiting for device conditions" }
    }

    // Preserve the exact provider, title and language. Decimal chapters are valid.
    // Never choose an arbitrary alternate scanlation when the numbering is ambiguous.
    fun upcoming(current: MangaChapter, catalog: List<MangaChapter>, count: Int): List<MangaChapter> {
        val number = current.chapterNumber?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return emptyList()
        if (catalog.none { it.id == current.id && it.sourceId == current.sourceId &&
                it.mangaId == current.mangaId && it.language == current.language }) return emptyList()
        val groups = catalog.filter { eligibleOfflineChapter(it) && it.sourceId == current.sourceId &&
            it.mangaId == current.mangaId && it.language == current.language }
            .mapNotNull { ch -> ch.chapterNumber?.toDoubleOrNull()?.takeIf { it.isFinite() && it > number }?.let { it to ch } }
            .groupBy({ it.first }, { it.second }).toSortedMap()
        val result = mutableListOf<MangaChapter>()
        for (entries in groups.values) {
            val distinct = entries.distinctBy { it.id }
            val choice = distinct.singleOrNull() ?: distinct.filter {
                it.scanlationGroups.toSet() == current.scanlationGroups.toSet()
            }.singleOrNull() ?: break
            result += choice
            if (result.size >= count.coerceIn(1, 5)) break
        }
        return result
    }
}
