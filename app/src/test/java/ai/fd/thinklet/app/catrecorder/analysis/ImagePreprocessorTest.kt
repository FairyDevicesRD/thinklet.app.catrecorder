package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class ImagePreprocessorTest {
    private val red = 0xFFFF0000.toInt()
    private val green = 0xFF00FF00.toInt()
    private val blue = 0xFF0000FF.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private fun rgb(vararg pixels: Int): FloatArray =
        pixels
            .flatMap {
                listOf(
                    (it shr 16 and 0xFF) / 255f,
                    (it shr 8 and 0xFF) / 255f,
                    (it and 0xFF) / 255f,
                )
            }.toFloatArray()

    private fun preprocess(
        pixels: IntArray,
        width: Int,
        height: Int,
        rotationDegrees: Int,
        outWidth: Int,
        outHeight: Int,
    ): FloatArray {
        val out = FloatArray(outWidth * outHeight * 3)
        preprocessPixels(pixels, width, height, rotationDegrees, outWidth, outHeight, out)
        return out
    }

    @Test
    fun preprocessPixels_writesNormalizedRgbInRowMajorOrder() {
        val pixels = intArrayOf(red, green, blue, 0x80402010.toInt())

        val out = preprocess(pixels, width = 2, height = 2, rotationDegrees = 0, outWidth = 2, outHeight = 2)

        // アルファは捨て、RGB を 0〜1 に正規化して HWC の順に並べる
        assertArrayEquals(rgb(red, green, blue, 0xFF402010.toInt()), out, 1e-6f)
    }

    @Test
    fun preprocessPixels_rotatesClockwise() {
        // 横長 3x1（赤・緑・青）
        val pixels = intArrayOf(red, green, blue)

        // 時計回りに 90 度回すと、左端の赤が上に来る縦長 1x3 になる
        assertArrayEquals(
            rgb(red, green, blue),
            preprocess(pixels, width = 3, height = 1, rotationDegrees = 90, outWidth = 1, outHeight = 3),
            1e-6f,
        )
        assertArrayEquals(
            rgb(blue, green, red),
            preprocess(pixels, width = 3, height = 1, rotationDegrees = 180, outWidth = 3, outHeight = 1),
            1e-6f,
        )
        assertArrayEquals(
            rgb(blue, green, red),
            preprocess(pixels, width = 3, height = 1, rotationDegrees = 270, outWidth = 1, outHeight = 3),
            1e-6f,
        )
    }

    @Test
    fun preprocessPixels_rotatesClockwise_whenImageHasSeveralRows() {
        // 2x2（上段: 赤・緑、下段: 青・白）
        val pixels = intArrayOf(red, green, blue, white)

        // 時計回りに 90 度回すと、上段: 青・赤、下段: 白・緑
        assertArrayEquals(
            rgb(blue, red, white, green),
            preprocess(pixels, width = 2, height = 2, rotationDegrees = 90, outWidth = 2, outHeight = 2),
            1e-6f,
        )
        // 時計回りに 270 度回すと、上段: 緑・白、下段: 赤・青
        assertArrayEquals(
            rgb(green, white, red, blue),
            preprocess(pixels, width = 2, height = 2, rotationDegrees = 270, outWidth = 2, outHeight = 2),
            1e-6f,
        )
    }

    @Test
    fun preprocessPixels_resizesWithNearestNeighbor() {
        // 4x1 を 2x1 に縮めると、それぞれの区間の中央に近い画素を取る
        val pixels = intArrayOf(red, green, blue, white)

        assertArrayEquals(
            rgb(green, white),
            preprocess(pixels, width = 4, height = 1, rotationDegrees = 0, outWidth = 2, outHeight = 1),
            1e-6f,
        )
        // 1x1 を 2x2 に広げると、すべて同じ画素になる
        assertArrayEquals(
            rgb(red, red, red, red),
            preprocess(intArrayOf(red), width = 1, height = 1, rotationDegrees = 0, outWidth = 2, outHeight = 2),
            1e-6f,
        )
    }
}
