package com.anilili.manga

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MangaOfflineStorageTest {
    @Test fun manualDeletionSurvivesNewStoreAndBlocksAutomaticQueueUntilManualRestore() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = offlineProfileKey("test-" + UUID.randomUUID())
        val store = MangaOfflineStore(context, profile)
        val first = MangaChapter(OPEN_COMIC_SOURCE_ID, "1", "pepper-carrot", "Chapter 1", "1", "en")
        val second = first.copy(id = "2", title = "Chapter 2", chapterNumber = "2")
        val original = store.queue(openComicTitle, first, true, automatic = true)
        store.delete(original.key)
        val reopened = MangaOfflineStore(context, profile)
        assertTrue(reopened.manuallyRemoved(original.key))
        assertNull(reopened.queueUnlessRemoved(openComicTitle, first, true, automatic = true))
        assertFalse(reopened.active(original.key, original.token))
        val other = reopened.queueUnlessRemoved(openComicTitle, second, true, automatic = true)
        assertNotNull(other)
        reopened.delete("2", manual = false)
        assertFalse(reopened.manuallyRemoved("2"))
        val restored = reopened.queueUnlessRemoved(openComicTitle, first, true, automatic = false)
        assertNotNull(restored)
        assertFalse(reopened.manuallyRemoved(original.key))
        assertNotEquals(original.token, restored!!.token)
        reopened.delete("1", manual = false)
    }

    @Test fun pauseResumeAndDeletionNeverPublishPartialChapters() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = MangaOfflineStore(context, offlineProfileKey("test-" + UUID.randomUUID()))
        val chapter = MangaChapter(OPEN_COMIC_SOURCE_ID, "1", "pepper-carrot", "Chapter 1", "1", "en")
        val image = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val bytes = ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        image.recycle()
        try {
            val queued = store.queue(openComicTitle, chapter, true)
            assertTrue(store.putPage("1", queued.token, 0, bytes))
            assertTrue(store.pages("1").isEmpty())
            store.pause("1")
            assertFalse(store.putPage("1", queued.token, 1, bytes))
            val resumed = store.queue(openComicTitle, chapter, true)
            assertNotEquals(queued.token, resumed.token)
            assertEquals(bytes.size.toLong(), store.existing("1", resumed.token, 0))
            assertTrue(store.putPage("1", resumed.token, 1, bytes))
            assertTrue(store.update("1", resumed.token) { it.copy(state = OfflineState.COMPLETE, total = 2, done = 2, bytes = bytes.size * 2L) })
            assertEquals(2, store.pages("1").size)
            store.delete("1")
            assertTrue(store.pages("1").isEmpty())
            assertFalse(store.putPage("1", resumed.token, 0, bytes))
        } finally { store.delete("1") }
    }
}
