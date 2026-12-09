package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer

class LumaMeterTest {
    private data class Rgb(
        val red: Int,
        val green: Int,
        val blue: Int,
    )

    private fun gray(value: Int) = Rgb(value, value, value)

    /** RGBA_8888 のプレーン。行の末尾は [rowStride] まで、画素ではない値（200）で埋める */
    private fun rgbaPlane(
        rows: List<List<Rgb>>,
        rowStride: Int = rows.first().size * PIXEL_STRIDE,
    ): ByteBuffer {
        val bytes = ByteArray(rowStride * rows.size) { 200.toByte() }
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, pixel ->
                val offset = y * rowStride + x * PIXEL_STRIDE
                bytes[offset] = pixel.red.toByte()
                bytes[offset + 1] = pixel.green.toByte()
                bytes[offset + 2] = pixel.blue.toByte()
                bytes[offset + 3] = 255.toByte()
            }
        }
        return ByteBuffer.wrap(bytes)
    }

    private fun averageLuma(
        rows: List<List<Rgb>>,
        rowStride: Int = rows.first().size * PIXEL_STRIDE,
        step: Int = 1,
    ): Double =
        LumaMeter.averageLuma(
            buffer = rgbaPlane(rows, rowStride),
            width = rows.first().size,
            height = rows.size,
            rowStride = rowStride,
            pixelStride = PIXEL_STRIDE,
            step = step,
        )

    @Test
    fun averageLuma_ofUniformGray_isThatValue() {
        assertEquals(80.0, averageLuma(List(4) { List(4) { gray(80) } }), 0.0)
    }

    @Test
    fun averageLuma_treatsBytesAsUnsigned() {
        assertEquals(255.0, averageLuma(List(2) { List(2) { gray(255) } }), 0.0)
    }

    @Test
    fun averageLuma_weightsRedGreenAndBlue() {
        // 緑がいちばん明るく、青がいちばん暗く見える（ITU-R BT.601）
        assertEquals(76.245, averageLuma(listOf(listOf(Rgb(255, 0, 0)))), DELTA)
        assertEquals(149.685, averageLuma(listOf(listOf(Rgb(0, 255, 0)))), DELTA)
        assertEquals(29.07, averageLuma(listOf(listOf(Rgb(0, 0, 255)))), DELTA)
    }

    @Test
    fun averageLuma_ignoresAlpha() {
        // アルファは常に 255 で届く。明るさには数えない
        assertEquals(0.0, averageLuma(listOf(listOf(gray(0)))), 0.0)
    }

    @Test
    fun averageLuma_ignoresRowPadding() {
        // 幅 2（8 バイト）に対して 1 行 16 バイト。末尾の 8 バイトは画素ではない
        val rows = listOf(listOf(gray(10), gray(20)), listOf(gray(30), gray(40)))

        assertEquals(25.0, averageLuma(rows, rowStride = 16), 0.0)
    }

    @Test
    fun averageLuma_samplesEveryStepPixels() {
        // step 2 なので (0,0) (2,0) (0,2) (2,2) だけを使う
        val rows =
            listOf(
                listOf(gray(10), gray(99), gray(20), gray(99)),
                List(4) { gray(99) },
                listOf(gray(30), gray(99), gray(40), gray(99)),
                List(4) { gray(99) },
            )

        assertEquals(25.0, averageLuma(rows, step = 2), 0.0)
    }

    @Test
    fun averageLuma_doesNotMoveBufferPosition() {
        val buffer = rgbaPlane(listOf(listOf(gray(1), gray(2))))

        LumaMeter.averageLuma(buffer, width = 2, height = 1, rowStride = 8, pixelStride = PIXEL_STRIDE, step = 1)

        assertEquals(0, buffer.position())
    }

    private companion object {
        const val PIXEL_STRIDE = 4
        const val DELTA = 1e-9
    }
}
