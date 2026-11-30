package com.anilili.manga

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import org.json.JSONObject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import android.content.SharedPreferences

internal val openComicTitle = MangaTitle(OPEN_COMIC_SOURCE_ID, "pepper-carrot", "Pepper & Carrot",
    "David Revoy and contributors · CC BY 4.0 · https://www.peppercarrot.com", null,
    authors = listOf("David Revoy and contributors"), genres = listOf("Fantasy", "Adventure"))

internal enum class OfflineState { QUEUED, DOWNLOADING, PAUSED, FAILED, COMPLETE }
internal data class OfflineChapter(val number: Int, val title: String, val token: String,
    val state: OfflineState, val done: Int = 0, val total: Int = 0, val bytes: Long = 0, val wifi: Boolean = true,
    val error: String = "") {
    fun chapter() = MangaChapter(OPEN_COMIC_SOURCE_ID, number.toString(), openComicTitle.id, title,
        number.toString(), "en", listOf("David Revoy and contributors · CC BY 4.0"))
}
internal fun offlineProfileKey(profile: String?): String = MessageDigest.getInstance("SHA-256")
    .digest((profile ?: "default").toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
internal fun eligibleOfflineChapter(chapter: MangaChapter): Boolean = chapter.sourceId == OPEN_COMIC_SOURCE_ID &&
    chapter.mangaId == openComicTitle.id && chapter.language == "en" && chapter.id.toIntOrNull()?.let { it in 1..250 && it.toString() == chapter.id } == true

/** Per-profile offline data. Only explicitly authorized content is admitted. No remote URLs or
 * credentials are persisted. All mutations compare the current generation under one process lock. */
internal class MangaOfflineStore(context: Context, val profileKey: String) {
    private val app = context.applicationContext
    init { require(profileKey.matches(Regex("[a-f0-9]{64}"))) }
    private val prefs = app.getSharedPreferences("manga_offline_" + profileKey, Context.MODE_PRIVATE)
    private val root = File(app.noBackupFilesDir, "manga_offline/" + profileKey)
    private fun dir(number: Int): File { require(number in 1..250); return File(root, number.toString()) }
    private fun page(number: Int, index: Int): File { require(index in 0..100); return File(dir(number), "page-" + index.toString().padStart(3, '0') + ".jpg") }
    fun wifiOnly(): Boolean = prefs.getBoolean("wifi_only", true)
    fun setWifiOnly(value: Boolean) { prefs.edit().putBoolean("wifi_only", value).apply() }
    fun autoNext(): Boolean = prefs.getBoolean("auto_next", false)
    fun setAutoNext(value: Boolean) { prefs.edit().putBoolean("auto_next", value).apply() }
    fun read(number: Int): OfflineChapter? = synchronized(lock) {
        require(number in 1..250)
        runCatching {
            val j = JSONObject(prefs.getString(number.toString(), null) ?: return@synchronized null)
            OfflineChapter(number, j.getString("title"), j.getString("token"), OfflineState.valueOf(j.getString("state")),
                j.optInt("done"), j.optInt("total"), j.optLong("bytes"), j.optBoolean("wifi", true), j.optString("error"))
        }.getOrNull()
    }
    fun all(): List<OfflineChapter> = synchronized(lock) { prefs.all.keys.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 1..250 }?.let(::read) }.sortedByDescending { it.number } }
    fun observe() = callbackFlow<List<OfflineChapter>> {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(all()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(all())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    private fun write(entry: OfflineChapter) {
        val j = JSONObject().put("title", entry.title).put("token", entry.token).put("state", entry.state.name)
            .put("done", entry.done).put("total", entry.total).put("bytes", entry.bytes).put("wifi", entry.wifi).put("error", entry.error)
        check(prefs.edit().putString(entry.number.toString(), j.toString()).commit()) { "Unable to save download state" }
    }
    fun queue(chapter: MangaChapter, wifi: Boolean): OfflineChapter = synchronized(lock) {
        require(eligibleOfflineChapter(chapter))
        val n = chapter.id.toInt()
        val prior = read(n)
        if (prior?.state == OfflineState.COMPLETE || prior?.state == OfflineState.DOWNLOADING || prior?.state == OfflineState.QUEUED) return@synchronized prior
        OfflineChapter(n, chapter.title.take(200), UUID.randomUUID().toString(), OfflineState.QUEUED,
            prior?.done ?: 0, prior?.total ?: 0, prior?.bytes ?: 0, wifi).also(::write)
    }
    fun active(number: Int, token: String): Boolean = synchronized(lock) {
        read(number)?.let { it.token == token && it.state in setOf(OfflineState.QUEUED, OfflineState.DOWNLOADING) } == true
    }
    fun update(number: Int, token: String, change: (OfflineChapter) -> OfflineChapter): Boolean = synchronized(lock) {
        val old = read(number) ?: return@synchronized false
        if (!active(number, token)) return@synchronized false
        write(change(old)); true
    }
    fun pause(number: Int) = synchronized(lock) {
        val old = read(number) ?: return@synchronized
        if (old.state != OfflineState.COMPLETE) write(old.copy(token = UUID.randomUUID().toString(), state = OfflineState.PAUSED))
    }
    fun delete(number: Int) = synchronized(lock) {
        check(prefs.edit().remove(number.toString()).commit())
        dir(number).deleteRecursively()
    }
    fun completedFiles(number: Int): List<File> = synchronized(lock) {
        val row = read(number) ?: return@synchronized emptyList()
        if (row.state != OfflineState.COMPLETE || row.total !in 1..101 || row.done != row.total) return@synchronized emptyList()
        List(row.total) { page(number, it) }.takeIf { files -> files.all { it.isFile && it.length() > 0 } }.orEmpty()
    }
    fun pages(number: Int): List<MangaPage> = completedFiles(number).mapIndexed { i, file -> MangaPage(i, Uri.fromFile(file).toString()) }
    fun existing(number: Int, token: String, index: Int): Long = synchronized(lock) {
        if (!active(number, token)) return@synchronized 0L
        page(number, index).takeIf { it.isFile && it.length() in 1..MAX_PAGE }?.length() ?: 0L
    }
    fun putPage(number: Int, token: String, index: Int, bytes: ByteArray): Boolean {
        require(bytes.size.toLong() in 1..MAX_PAGE)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000 && bounds.outMimeType == "image/jpeg") { "Invalid publisher image" }
        return synchronized(lock) {
            if (!active(number, token)) return@synchronized false
            val folder = dir(number)
            check(folder.isDirectory || folder.mkdirs())
            val temp = File(folder, "page-" + index + ".tmp")
            try {
                temp.outputStream().use { it.write(bytes) }
                check(temp.renameTo(page(number, index))) { "Could not save page" }
                true
            } finally { temp.delete() }
        }
    }
    companion object {
        private val lock = Any()
        const val MAX_PAGE = 16L * 1024 * 1024
        const val MAX_CHAPTER = 512L * 1024 * 1024
    }
}
