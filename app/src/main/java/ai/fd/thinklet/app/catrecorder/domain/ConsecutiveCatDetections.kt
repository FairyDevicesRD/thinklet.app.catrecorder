package ai.fd.thinklet.app.catrecorder.domain

/**
 * 猫の検出が何フレーム続いたかを数える。猫の映らないフレームが来たら数え直す。
 *
 * スレッドセーフではないため、1 つのスレッドから呼び出すこと。
 */
class ConsecutiveCatDetections {
    /** いま続いている検出の回数 */
    var count = 0
        private set

    /** 猫を検出した。続いた回数が [detectionsToStart] に達していれば true */
    fun onCatDetected(detectionsToStart: Int): Boolean {
        count++
        return count >= detectionsToStart
    }

    /** 猫の映らないフレームが来た */
    fun onNoCat() {
        count = 0
    }

    fun reset() {
        count = 0
    }
}
