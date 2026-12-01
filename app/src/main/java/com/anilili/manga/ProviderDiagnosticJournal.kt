package com.anilili.manga

import android.content.Context
import android.os.Build
import android.widget.Toast
import com.anilili.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

/** Bounded, local, opt-in-to-share diagnostics. No titles, full URLs, account data or raw messages. */
internal object ProviderDiagnosticJournal {
    private const val LIMIT = 240
    private const val PREFS = "manga_provider_diagnostic_journal_v1"
    private fun token(value: String, max: Int = 128) = value.take(max).replace(Regex("[^A-Za-z0-9_:/.-]"), "_")
    private fun host(value: String?) = value?.takeIf { it.length <= 253 && it.matches(Regex("[a-z0-9.-]+")) }.orEmpty()
    private fun read(context: Context): JSONArray = runCatching {
        JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("events", "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    @Synchronized
    fun record(context: Context, id: String, revision: String, stage: String, outcome: String,
               diagnostic: ProviderDiagnostic? = null, error: Exception? = null,
               width: Int? = null, height: Int? = null, elapsedMs: Long? = null) {
        if (!id.startsWith("engine:") || !id.matches(Regex("engine:[A-Za-z0-9_:-]{1,100}"))) return
        val event = JSONObject().apply {
            put("provider", token(id))
            put("revision", token(revision))
            put("build", token(BuildConfig.GIT_SHA))
            put("time", System.currentTimeMillis())
            put("operation", token(stage, 60))
            put("outcome", token(outcome, 60))
            put("reason", token(diagnostic?.reason.orEmpty(), 60))
            put("failureStage", token(diagnostic?.stage.orEmpty(), 60))
            put("host", host(diagnostic?.host))
            diagnostic?.status?.takeIf { it in 100..599 }?.let { put("http", it) }
            diagnostic?.imageFormat?.takeIf { it in setOf("jpeg", "png", "webp", "gif", "avif", "unknown", "non_image") }?.let { put("imageFormat", it) }
            diagnostic?.imageBytes?.takeIf { it >= 0 }?.let { put("imageBytes", it) }
            diagnostic?.sourceWidth?.takeIf { it in 1..65536 }?.let { put("sourceWidth", it) }
            diagnostic?.sourceHeight?.takeIf { it in 1..65536 }?.let { put("sourceHeight", it) }
            diagnostic?.transform?.takeIf { it in setOf("FAILED", "UNSUPPORTED", "LIMIT") }?.let { put("transform", it) }
            width?.takeIf { it in 1..65536 }?.let { put("width", it) }
            height?.takeIf { it in 1..65536 }?.let { put("height", it) }
            elapsedMs?.coerceIn(0, 300000)?.let { put("elapsedMs", it) }
            // Only code locations in our own app/engine; never exception text or URLs.
            if (error != null) {
                put("exception", token(error.javaClass.simpleName, 80))
                val frames = error.stackTrace.filter {
                    it.className.startsWith("com.anilili.manga.") || it.className.startsWith("com.anilumos.manga.engine.")
                }.take(5).joinToString(";") { token(it.className, 160) + "." + token(it.methodName, 80) + ":" + it.lineNumber }
                put("frames", frames)
            }
        }
        val prior = read(context)
        val next = JSONArray()
        // Reserve half the history for failures, so scrolling successful pages doesn't erase them.
        val all = (0 until prior.length()).mapNotNull { prior.optJSONObject(it) } + event
        // Coalesce identical failures instead of letting one broken CDN evict every other provider.
        val failures = all.filter { it.optString("outcome") == "FAIL" }
            .groupBy { item -> listOf("provider", "revision", "build", "operation", "reason", "failureStage", "host", "http", "imageFormat", "transform").map { item.optString(it) } }
            .values.map { group ->
                val latest = group.last()
                latest.put("occurrences", group.sumOf { it.optLong("occurrences", 1L).coerceIn(1L, 1000000L) }.coerceAtMost(1000000L))
                latest.put("firstSeen", group.minOf { it.optLong("firstSeen", it.optLong("time")) })
                latest
            }.sortedBy { it.optLong("time") }.takeLast(LIMIT / 2)
        val others = all.filter { it.optString("outcome") != "FAIL" }.takeLast(LIMIT / 2)
        (failures + others).sortedBy { it.optLong("time") }.forEach { next.put(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("events", next.toString()).apply()
    }

    @Synchronized
    fun report(context: Context, state: MangaProviderState, provider: String? = null): String = buildString {
        appendLine("AniLumos manga provider diagnostic report v2")
        appendLine("App: " + token(BuildConfig.VERSION_NAME) + " (" + BuildConfig.VERSION_CODE + ")")
        appendLine("Build: " + token(BuildConfig.GIT_SHA))
        appendLine("Android API: " + Build.VERSION.SDK_INT)
        appendLine("Device: " + token(Build.MANUFACTURER) + " " + token(Build.MODEL))
        appendLine("Report UTC epoch ms: " + System.currentTimeMillis())
        appendLine("Registered providers: " + state.sources.size)
        val ids = state.sources.keys.filter { provider == null || it == provider }.sorted()
        appendLine("Report scope: " + (provider?.let { token(it) } ?: "All providers"))
        appendLine("Providers in report: " + ids.size)
        val events = read(context)
        val scopedEvents = (0 until events.length()).mapNotNull { events.optJSONObject(it) }
            .filter { it.optString("provider") in ids || (provider != null && it.optString("provider") == provider) }
        val current = scopedEvents.filter { it.optString("build") == token(BuildConfig.GIT_SHA) }
        appendLine("Providers with recorded operations on this build: " + current.map { it.optString("provider") }.distinct().size)
        appendLine("Providers without recorded operations on this build: " + ids.count { id -> current.none { it.optString("provider") == id } })
        appendLine("Current build failures: " + current.count { it.optString("outcome") == "FAIL" })
        appendLine("Provider status and parser revision:")
        ids.forEach { id -> appendLine(listOf(token(id), token(state.status[id] ?: "NOT_TESTED"), token(state.revisions[id].orEmpty())).joinToString("\t")) }
        appendLine(providerCompatibilityReport(state.diagnostics.filterKeys { provider == null || it == provider }))
        appendLine("Recent local operations (JSON lines; no content URLs or reading history):")
        scopedEvents.forEach { appendLine(it.toString()) }
        appendLine("Not tested means no recorded attempt; report generation makes no network requests.")
    }

    fun copy(context: Context, state: MangaProviderState, provider: String? = null) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Manga provider diagnostics", report(context, state, provider)))
        Toast.makeText(context, "Diagnostics copied", Toast.LENGTH_SHORT).show()
    }
}
