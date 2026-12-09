package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer

class LumaMeterTest {
    private fun plane(
        rowStride: Int,
        rows: List<List<Int>>,
    ): ByteBuffer {
        val bytes = ByteArray(rowStride * rows.size)
        rows.forEachIndexed { y, row -> row.forEachIndexed { x, value -> bytes[y * rowStride + x] = value.toByte() } }
        return ByteBuffer.wrap(bytes)
    }

    @Test
    fun averageLuma_ofUniformPlane_isThatValue() {
        val buffer = plane(rowStride = 4, rows = List(4) { List(4) { 80 } })

        assertEquals(80.0, LumaMeter.averageLuma(buffer, width = 4, height = 4, rowStride = 4, pixelStride = 1, step = 1), 0.0)
    }

    @Test
    fun averageLuma_treatsBytesAsUnsigned() {
        val buffer = plane(rowStride = 2, rows = listOf(listOf(255, 255), listOf(255, 255)))

        assertEquals(255.0, LumaMeter.averageLuma(buffer, width = 2, height = 2, rowStride = 2, pixelStride = 1, step = 1), 0.0)
    }

    @Test
    fun averageLuma_ignoresRowPadding() {
        // 幅 2 に対して 1 行 4 バイト。末尾の 2 バイトは画素ではない
        val buffer = plane(rowStride = 4, rows = listOf(listOf(10, 20, 200, 200), listOf(30, 40, 200, 200)))

        assertEquals(25.0, LumaMeter.averageLuma(buffer, width = 2, height = 2, rowStride = 4, pixelStride = 1, step = 1), 0.0)
    }

    @Test
    fun averageLuma_followsPixelStride() {
        // pixelStride が 2 なので、間の値は画素ではない
        val buffer = plane(rowStride = 4, rows = listOf(listOf(10, 200, 30, 200)))

        assertEquals(20.0, LumaMeter.averageLuma(buffer, width = 2, height = 1, rowStride = 4, pixelStride = 2, step = 1), 0.0)
    }

    @Test
    fun averageLuma_samplesEveryStepPixels() {
        // step 2 なので (0,0) (2,0) (0,2) (2,2) だけを使う
        val rows =
            listOf(
                listOf(10, 99, 20, 99),
                listOf(99, 99, 99, 99),
                listOf(30, 99, 40, 99),
                listOf(99, 99, 99, 99),
            )
        val buffer = plane(rowStride = 4, rows = rows)

        assertEquals(25.0, LumaMeter.averageLuma(buffer, width = 4, height = 4, rowStride = 4, pixelStride = 1, step = 2), 0.0)
    }

    @Test
    fun averageLuma_doesNotMoveBufferPosition() {
        val buffer = plane(rowStride = 2, rows = listOf(listOf(1, 2)))

        LumaMeter.averageLuma(buffer, width = 2, height = 1, rowStride = 2, pixelStride = 1, step = 1)

        assertEquals(0, buffer.position())
    }
}
