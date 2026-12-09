package ai.fd.thinklet.app.catrecorder.data.recording

/**
 * カメラに渡したサーフェスが使われているかを数え、使われなくなってから解放する。
 * カメラが書き込み中のサーフェスを解放すると、撮影中のフレームのバッファが宙に浮くため。
 * スレッド安全ではないので、同じスレッドから呼び出すこと。
 */
class SurfaceUsage {
    private var inUseCount = 0
    private var pendingRelease: (() -> Unit)? = null
    private var isReleased = false

    /** サーフェスをカメラに渡した */
    fun onProvided() {
        inUseCount++
    }

    /** カメラがサーフェスを使い終えた */
    fun onReleased() {
        inUseCount--
        releaseIfUnused()
    }

    /** サーフェスが使われていなければすぐ、使われていれば使い終えたときに [release] を 1 回だけ呼ぶ */
    fun releaseWhenUnused(release: () -> Unit) {
        pendingRelease = release
        releaseIfUnused()
    }

    private fun releaseIfUnused() {
        val release = pendingRelease ?: return
        if (inUseCount > 0 || isReleased) return
        isReleased = true
        pendingRelease = null
        release()
    }
}
