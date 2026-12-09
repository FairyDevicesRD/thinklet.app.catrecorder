package ai.fd.thinklet.app.catrecorder.analysis

import java.nio.ByteBuffer

/** カメラ画像の Y（輝度）プレーンから、映像の明るさを測る */
object LumaMeter {
    /** 明るさの判定には粗い値で足りるため、縦横とも 8 画素ごとに間引いて計算量を抑える */
    const val DEFAULT_STEP = 8

    /**
     * Y プレーンの平均輝度（0〜255）を返す。[buffer] の読み取り位置は変えない。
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
        var sum = 0L
        var count = 0
        for (y in 0 until height step step) {
            val rowStart = y * rowStride
            for (x in 0 until width step step) {
                sum += buffer.get(rowStart + x * pixelStride).toInt() and 0xFF
                count++
            }
        }
        return if (count == 0) 0.0 else sum.toDouble() / count
    }
}
