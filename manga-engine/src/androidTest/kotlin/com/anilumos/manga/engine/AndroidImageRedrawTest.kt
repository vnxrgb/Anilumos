package com.anilumos.manga.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.koitharu.kotatsu.parsers.bitmap.Rect
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class AndroidImageRedrawTest {
    @Test fun reconstructsSyntheticImageWithoutChangingResolution() {
        val input = Bitmap.createBitmap(4, 6, Bitmap.Config.ARGB_8888)
        val bytes = try {
            for (y in 0 until 6) for (x in 0 until 4) {
                input.setPixel(x, y, if (y < 2) Color.BLUE else if (y < 4) Color.RED else Color.GREEN)
            }
            ByteArrayOutputStream().use { out ->
                assertTrue(input.compress(Bitmap.CompressFormat.PNG, 100, out))
                out.toByteArray()
            }
        } finally { input.recycle() }
        val rendered = AndroidImageRedraw.render(bytes) { source ->
            AndroidImageRedraw.create(source.width, source.height).also { target ->
                target.drawBitmap(source, Rect(0, 0, 4, 2), Rect(0, 4, 4, 6))
                target.drawBitmap(source, Rect(0, 2, 4, 4), Rect(0, 0, 4, 2))
                target.drawBitmap(source, Rect(0, 4, 4, 6), Rect(0, 2, 4, 4))
            }
        }
        val result = requireNotNull(BitmapFactory.decodeByteArray(rendered, 0, rendered.size))
        try {
            assertEquals(4, result.width)
            assertEquals(6, result.height)
            for (y in 0 until 6) for (x in 0 until 4) {
                assertEquals(if (y < 2) Color.RED else if (y < 4) Color.GREEN else Color.BLUE, result.getPixel(x, y))
            }
        } finally { result.recycle() }
    }

    @Test fun rejectsOversizedAndUnownedBitmaps() {
        assertThrows(IOException::class.java) { AndroidImageRedraw.validateSize(16384, 16384) }
        assertThrows(IOException::class.java) { AndroidImageRedraw.create(4, 4) }
        assertThrows(IOException::class.java) { AndroidImageRedraw.render(byteArrayOf(1, 2, 3)) { it } }
    }
}
