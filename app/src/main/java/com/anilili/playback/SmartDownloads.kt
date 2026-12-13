package com.anilili.playback

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opt-in, local preferences for automatically queuing upcoming anime episodes. */
data class SmartDownloadOptions(
    val enabled: Boolean = false,
    val count: Int = 3,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val batteryNotLow: Boolean = true,
    val storageGb: Int = 5,
    val autoDeleteWatched: Boolean = false,
)

object SmartDownloads {
    private val _options = MutableStateFlow(SmartDownloadOptions())
    val options = _options.asStateFlow()
    private var loaded = false
    @Synchronized fun load(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences("anilumos_smart_downloads", Context.MODE_PRIVATE)
        _options.value = SmartDownloadOptions(p.getBoolean("enabled", false),
            p.getInt("count", 3).takeIf { it in listOf(1, 3, 5) } ?: 3,
            p.getBoolean("wifi", true), p.getBoolean("charging", false),
            p.getBoolean("battery", true), p.getInt("storage", 5).takeIf { it in listOf(2, 5, 10) } ?: 5,
            p.getBoolean("delete_watched", false))
        loaded = true
    }
    @Synchronized fun update(context: Context, next: SmartDownloadOptions) {
        load(context)
        _options.value = next
        context.getSharedPreferences("anilumos_smart_downloads", Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", next.enabled).putInt("count", next.count)
            .putBoolean("wifi", next.wifiOnly).putBoolean("charging", next.chargingOnly)
            .putBoolean("battery", next.batteryNotLow).putInt("storage", next.storageGb)
            .putBoolean("delete_watched", next.autoDeleteWatched).apply()
    }
    fun canQueue(context: Context, options: SmartDownloadOptions = this.options.value): Boolean {
        if (!options.enabled) return false
        val network = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = network.getNetworkCapabilities(network.activeNetwork) ?: return false
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return false
        if (options.wifiOnly && (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || network.isActiveNetworkMetered)) return false
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        if (options.chargingOnly && status !in listOf(BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL)) return false
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (options.batteryNotLow && (level < 0 || scale <= 0 || level * 100 / scale < 15)) return false
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return false
        return true
    }
    fun slots(options: SmartDownloadOptions, reservedBytes: Long, estimate: Long, freeBytes: Long): Int {
        if (estimate <= 0) return 0
        val budget = options.storageGb * 1024L * 1024 * 1024
        val available = minOf((budget - reservedBytes).coerceAtLeast(0),
            (freeBytes - DownloadStorage.HEADROOM_BYTES).coerceAtLeast(0))
        return (available / estimate).coerceIn(0, options.count.toLong()).toInt()
    }
}
