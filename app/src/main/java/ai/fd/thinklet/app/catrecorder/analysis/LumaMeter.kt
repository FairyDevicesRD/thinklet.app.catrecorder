package ai.fd.thinklet.app.catrecorder.analysis

import java.nio.ByteBuffer

/** カメラ画像（RGBA_8888）から、映像の明るさを測る */
object LumaMeter {
    /** 明るさの判定には粗い値で足りるため、縦横とも 8 画素ごとに間引いて計算量を抑える */
    const val DEFAULT_STEP = 8

    /** RGB から輝度を求める重み（ITU-R BT.601）。合わせて [WEIGHT_TOTAL] */
    private const val RED_WEIGHT = 299
    private const val GREEN_WEIGHT = 587
    private const val BLUE_WEIGHT = 114
    private const val WEIGHT_TOTAL = 1_000

    /**
     * RGBA_8888 のプレーン（1 画素が R・G・B・A の順）の平均輝度（0〜255）を返す。[buffer] の読み取り位置は変えない。
     * [rowStride] と [pixelStride] は `ImageProxy.PlaneProxy` の値をそのまま渡す。
     */
    fun averageLuma(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
        step: Int = DEFAULT_STEP,
    ): Double {
        var weightedSum = 0L
        var count = 0
        for (y in 0 until height step step) {
            val rowStart = y * rowStride
            for (x in 0 until width step step) {
                val offset = rowStart + x * pixelStride
                weightedSum +=
                    RED_WEIGHT * buffer.unsignedByte(offset) +
                    GREEN_WEIGHT * buffer.unsignedByte(offset + 1) +
                    BLUE_WEIGHT * buffer.unsignedByte(offset + 2)
                count++
            }
        }
        return if (count == 0) 0.0 else weightedSum.toDouble() / WEIGHT_TOTAL / count
    }

    private fun ByteBuffer.unsignedByte(index: Int): Int = get(index).toInt() and 0xFF
}
