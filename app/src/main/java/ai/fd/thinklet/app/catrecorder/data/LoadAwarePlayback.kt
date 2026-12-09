package ai.fd.thinklet.app.catrecorder.data

/**
 * SoundPool の読み込みは非同期のため、読み込みが終わる前に鳴らそうとした音は、読み込みが終わってから鳴らす。
 * 録画の終了は別スレッドから通知されることがあるため、スレッドをまたいで呼べるようにする。
 */
class LoadAwarePlayback(
    private val play: (sampleId: Int) -> Unit,
) {
    private val loaded = mutableSetOf<Int>()
    private val pending = mutableSetOf<Int>()
    private var closed = false

    fun request(sampleId: Int) {
        val canPlay =
            synchronized(this) {
                if (closed) return
                (sampleId in loaded).also { if (!it) pending += sampleId }
            }
        if (canPlay) play(sampleId)
    }

    fun onLoadComplete(
        sampleId: Int,
        succeeded: Boolean,
    ) {
        val wasPending =
            synchronized(this) {
                if (closed) return
                if (succeeded) loaded += sampleId
                pending.remove(sampleId)
            }
        if (succeeded && wasPending) play(sampleId)
    }

    /** 以降は鳴らさず、読み込み待ちの音も捨てる */
    fun close() {
        synchronized(this) {
            closed = true
            pending.clear()
        }
    }
}
