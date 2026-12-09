package ai.fd.thinklet.app.catrecorder.analysis

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BitmapRotationTest {
    @Test
    fun rotate_returnsSameBitmap_whenDegreesIsZero() {
        val bitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)

        assertSame(bitmap, bitmap.rotate(0))
    }

    @Test
    fun rotate_turnsClockwise() {
        // 左上だけ赤い横長の画像を時計回りに 90 度回すと、縦長になり赤は右上に来る
        val bitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888).apply { setPixel(0, 0, Color.RED) }

        val rotated = bitmap.rotate(90)

        assertEquals(2, rotated.width)
        assertEquals(4, rotated.height)
        assertEquals(Color.RED, rotated.getPixel(1, 0))
        assertEquals(Color.TRANSPARENT, rotated.getPixel(0, 0))
    }
}
