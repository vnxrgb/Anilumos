package com.anilili.manga

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import android.content.SharedPreferences

internal val openComicTitle = MangaTitle(OPEN_COMIC_SOURCE_ID, "pepper-carrot", "Pepper & Carrot",
    "David Revoy and contributors · CC BY 4.0 · https://www.peppercarrot.com", null,
    authors = listOf("David Revoy and contributors"), genres = listOf("Fantasy", "Adventure"))

internal enum class OfflineState { QUEUED, DOWNLOADING, PAUSED, FAILED, COMPLETE }
internal data class OfflineChapter(val manga: MangaTitle, val chapterData: MangaChapter, val token: String,
    val state: OfflineState, val done: Int = 0, val total: Int = 0, val bytes: Long = 0, val wifi: Boolean = true,
    val error: String = "", val automatic: Boolean = false) {
    val key: String get() = offlineChapterKey(chapterData)
    val title: String get() = chapterData.title
    val number: String get() = chapterData.chapterNumber ?: chapterData.title.ifBlank { "Special" }
    fun chapter() = chapterData
}
private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
internal fun offlineProfileKey(profile: String?): String = hash(profile ?: "default")
internal fun offlineChapterKey(chapter: MangaChapter): String =
    if (chapter.sourceId == OPEN_COMIC_SOURCE_ID && chapter.mangaId == openComicTitle.id && chapter.id.toIntOrNull()?.let { it in 1..250 && it.toString() == chapter.id } == true)
        chapter.id // preserve existing openly licensed downloads
    else hash(listOf(chapter.sourceId, chapter.mangaId, chapter.id, chapter.language).joinToString("") { it.length.toString() + ":" + it })
internal fun validOfflineKey(key: String): Boolean = key.matches(Regex("[a-f0-9]{64}")) ||
    key.toIntOrNull()?.let { it in 1..250 && it.toString() == key } == true
internal fun eligibleOfflineSource(id: String): Boolean = id == OPEN_COMIC_SOURCE_ID || id.startsWith("engine:")
internal fun eligibleOfflineChapter(chapter: MangaChapter): Boolean =
    if (chapter.sourceId == OPEN_COMIC_SOURCE_ID) chapter.mangaId == openComicTitle.id && chapter.language == "en" &&
        chapter.id.toIntOrNull()?.let { it in 1..250 && it.toString() == chapter.id } == true
    else eligibleOfflineSource(chapter.sourceId) && chapter.id.length in 1..2048 && chapter.mangaId.length in 1..2048 &&
        chapter.language.length in 1..32

/** Per-profile storage; only known built-in adapters are opened by the worker. Never persist image URLs or credentials. */
internal class MangaOfflineStore(context: Context, val profileKey: String) {
    private val app = context.applicationContext
    init { require(profileKey.matches(Regex("[a-f0-9]{64}"))) }
    private val prefs = app.getSharedPreferences("manga_offline_" + profileKey, Context.MODE_PRIVATE)
    private val root = File(app.noBackupFilesDir, "manga_offline/" + profileKey)
    private fun dir(key: String): File { require(validOfflineKey(key)); return File(root, key) }
    private fun page(key: String, index: Int): File {
        require(index in 0 until MAX_PAGES)
        return File(dir(key), "page-" + index.toString().padStart(if (key.length == 64) 4 else 3, '0') + if (key.length == 64) ".png" else ".jpg")
    }
    fun wifiOnly(): Boolean = prefs.getBoolean("wifi_only", true)
    fun setWifiOnly(value: Boolean) { prefs.edit().putBoolean("wifi_only", value).apply() }
    fun smartOptions() = MangaSmartOptions(
        enabled = autoNext(), count = prefs.getInt("smart_count", 1).takeIf { it in listOf(1, 2, 3, 5) } ?: 1,
        storageGb = prefs.getInt("smart_storage", 2).coerceIn(1, 20),
        replaceRead = prefs.getBoolean("smart_replace", false),
        chargingOnly = prefs.getBoolean("smart_charging", false),
        followReleases = prefs.getBoolean("smart_releases", false),
        wifiOnly = wifiOnly(),
    )
    fun setSmartOptions(value: MangaSmartOptions) {
        prefs.edit().putBoolean("auto_next", value.enabled)
            .putInt("smart_count", value.count.takeIf { it in listOf(1, 2, 3, 5) } ?: 1)
            .putInt("smart_storage", value.storageGb.coerceIn(1, 20))
            .putBoolean("smart_replace", value.replaceRead)
            .putBoolean("smart_charging", value.chargingOnly)
            .putBoolean("smart_releases", value.followReleases)
            .putBoolean("wifi_only", value.wifiOnly).apply()
    }
    fun observeSmartOptions() = callbackFlow<MangaSmartOptions> {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == "auto_next" || key == "wifi_only" || key?.startsWith("smart_") == true) trySend(smartOptions())
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(smartOptions())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun smartStatus(key: String): String? = prefs.getString("smart_status:$key", null)
    fun setSmartStatus(key: String, message: String?) { prefs.edit().putString("smart_status:$key", message).apply() }
    fun protected(key: String): Boolean = key in prefs.getStringSet("smart_protected", emptySet()).orEmpty()
    fun setProtected(key: String, keep: Boolean) = synchronized(lock) {
        val old = prefs.getStringSet("smart_protected", emptySet()).orEmpty().toSet()
        prefs.edit().putStringSet("smart_protected", if (keep) old + key else old - key).apply()
    }
    fun manuallyRemoved(key: String): Boolean = synchronized(lock) {
        require(validOfflineKey(key))
        prefs.getBoolean("smart_removed:$key", false)
    }

    // The check and insertion share the same lock as deletion, so an in-flight
    // Smart Downloads worker cannot recreate a row after the user removes it.
    fun queueUnlessRemoved(manga: MangaTitle, chapter: MangaChapter, wifi: Boolean, automatic: Boolean): OfflineChapter? =
        synchronized(lock) {
            if (automatic && manuallyRemoved(offlineChapterKey(chapter))) null
            else queue(manga, chapter, wifi, automatic)
        }

    fun automaticBytes(): Long = all().filter { it.automatic }.sumOf { it.bytes.coerceAtLeast(0) }
    fun autoNext(): Boolean = prefs.getBoolean("auto_next", false)
    fun setAutoNext(value: Boolean) { prefs.edit().putBoolean("auto_next", value).apply() }
    fun read(key: String): OfflineChapter? = synchronized(lock) {
        require(validOfflineKey(key))
        runCatching {
            val j = JSONObject(prefs.getString(key, null) ?: return@synchronized null)
            val manga = if (j.has("source")) MangaTitle(j.getString("source"), j.getString("mangaId"), j.getString("mangaTitle"), "", null,
                kind = runCatching { MangaKind.valueOf(j.optString("kind")) }.getOrDefault(MangaKind.OTHER)) else openComicTitle
            val chapter = if (j.has("chapterId")) MangaChapter(manga.sourceId, j.getString("chapterId"), manga.id,
                j.optString("title"), j.optString("number").takeIf { it.isNotBlank() }, j.optString("language", "und"),
                j.optJSONArray("groups")?.let { arr -> (0 until arr.length()).map { arr.getString(it) } }.orEmpty(),
                j.optString("previous").takeIf { it.isNotBlank() }) else MangaChapter(OPEN_COMIC_SOURCE_ID, key, manga.id,
                j.getString("title"), key, "en", listOf("David Revoy and contributors · CC BY 4.0"))
            require(eligibleOfflineChapter(chapter) && offlineChapterKey(chapter) == key)
            OfflineChapter(manga, chapter, j.getString("token"), OfflineState.valueOf(j.getString("state")),
                j.optInt("done"), j.optInt("total"), j.optLong("bytes"), j.optBoolean("wifi", true), j.optString("error"), j.optBoolean("automatic", false))
        }.getOrNull()
    }
    fun read(chapter: MangaChapter): OfflineChapter? = read(offlineChapterKey(chapter))
    fun all(): List<OfflineChapter> = synchronized(lock) { prefs.all.keys.filter(::validOfflineKey).mapNotNull(::read).sortedWith(compareBy({ it.manga.title }, { -(it.chapterData.chapterNumber?.toDoubleOrNull() ?: -1.0) })) }
    fun observe() = callbackFlow<List<OfflineChapter>> {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(all()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(all())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    private fun write(entry: OfflineChapter) {
        val ch = entry.chapter()
        val j = JSONObject().put("source", entry.manga.sourceId).put("mangaId", entry.manga.id).put("mangaTitle", entry.manga.title)
            .put("kind", entry.manga.kind.name).put("chapterId", ch.id).put("title", ch.title).put("number", ch.chapterNumber.orEmpty())
            .put("language", ch.language).put("groups", JSONArray(ch.scanlationGroups)).put("previous", ch.previousParserId.orEmpty())
            .put("token", entry.token).put("state", entry.state.name).put("done", entry.done).put("total", entry.total)
            .put("bytes", entry.bytes).put("wifi", entry.wifi).put("error", entry.error).put("automatic", entry.automatic)
        check(prefs.edit().putString(entry.key, j.toString()).commit()) { "Unable to save download state" }
    }
    fun queue(manga: MangaTitle, chapter: MangaChapter, wifi: Boolean, automatic: Boolean = false): OfflineChapter = synchronized(lock) {
        require(eligibleOfflineChapter(chapter) && manga.sourceId == chapter.sourceId && manga.id == chapter.mangaId)
        val key = offlineChapterKey(chapter)
        if (automatic) {
            check(!manuallyRemoved(key)) { "Chapter was manually removed" }
        } else {
            check(prefs.edit().remove("smart_removed:$key").commit()) { "Unable to restore manual download" }
        }
        val prior = read(chapter)
        if (prior?.state == OfflineState.COMPLETE || prior?.state == OfflineState.DOWNLOADING || prior?.state == OfflineState.QUEUED) return@synchronized prior
        OfflineChapter(manga.copy(coverUrl = null, largeCoverUrl = null, bannerUrl = null, description = ""),
            chapter.copy(title = chapter.title.take(200)), UUID.randomUUID().toString(), OfflineState.QUEUED,
            prior?.done ?: 0, prior?.total ?: 0, prior?.bytes ?: 0, wifi, automatic = automatic).also(::write)
    }
    fun active(key: String, token: String): Boolean = synchronized(lock) {
        read(key)?.let { it.token == token && it.state in setOf(OfflineState.QUEUED, OfflineState.DOWNLOADING) } == true
    }
    fun update(key: String, token: String, change: (OfflineChapter) -> OfflineChapter): Boolean = synchronized(lock) {
        val old = read(key) ?: return@synchronized false
        if (!active(key, token)) return@synchronized false
        write(change(old)); true
    }
    fun pause(key: String) = synchronized(lock) {
        val old = read(key) ?: return@synchronized
        if (old.state != OfflineState.COMPLETE) write(old.copy(token = UUID.randomUUID().toString(), state = OfflineState.PAUSED))
    }
    fun delete(key: String, manual: Boolean = true) = synchronized(lock) {
        require(validOfflineKey(key))
        val edit = prefs.edit().remove(key).remove("smart_status:$key")
        if (manual) edit.putBoolean("smart_removed:$key", true)
        check(edit.commit())
        dir(key).deleteRecursively()
    }
    fun completedFiles(key: String): List<File> = synchronized(lock) {
        val row = read(key) ?: return@synchronized emptyList()
        if (row.state != OfflineState.COMPLETE || row.total !in 1..MAX_PAGES || row.done != row.total) return@synchronized emptyList()
        List(row.total) { page(key, it) }.takeIf { files -> files.all { it.isFile && it.length() > 0 } }.orEmpty()
    }
    fun verifiedComplete(key: String): Boolean = synchronized(lock) {
        val files = completedFiles(key)
        files.isNotEmpty() && files.all { file ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000 &&
                bounds.outMimeType == if (key.length == 64) "image/png" else "image/jpeg"
        }
    }
    fun pages(key: String): List<MangaPage> = completedFiles(key).mapIndexed { i, file -> MangaPage(i, Uri.fromFile(file).toString()) }
    fun existing(key: String, token: String, index: Int): Long = synchronized(lock) {
        if (!active(key, token)) return@synchronized 0L
        page(key, index).takeIf { it.isFile && it.length() in 1..MAX_PAGE }?.length() ?: 0L
    }
    fun resetPartial(key: String, token: String): Boolean = synchronized(lock) {
        if (!active(key, token)) return@synchronized false
        check(!dir(key).exists() || dir(key).deleteRecursively())
        update(key, token) { it.copy(done = 0, total = 0, bytes = 0) }
    }
    fun putPage(key: String, token: String, index: Int, bytes: ByteArray): Boolean {
        require(bytes.size.toLong() in 1..MAX_PAGE)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000 && bounds.outMimeType == if (key.length == 64) "image/png" else "image/jpeg") { "Invalid page image" }
        return synchronized(lock) {
            if (!active(key, token)) return@synchronized false
            val folder = dir(key)
            check(folder.isDirectory || folder.mkdirs())
            val temp = File(folder, "page-" + index + ".tmp")
            try {
                temp.outputStream().use { it.write(bytes) }
                check(temp.renameTo(page(key, index))) { "Could not save page" }
                true
            } finally { temp.delete() }
        }
    }
    companion object {
        private val lock = Any()
        const val MAX_PAGE = 32L * 1024 * 1024
        const val MAX_CHAPTER = 512L * 1024 * 1024
        const val MAX_PAGES = 2000
    }
}
