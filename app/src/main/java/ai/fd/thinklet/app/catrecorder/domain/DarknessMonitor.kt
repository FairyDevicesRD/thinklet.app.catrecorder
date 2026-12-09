package ai.fd.thinklet.app.catrecorder.domain

/**
 * 映像の明るさから、猫の検出などを休止するかを決める。
 * 録画を途中で切らないよう、録画中は休止しない。
 *
 * スレッドセーフではないため、1 つのスレッドから呼び出すこと。
 */
class DarknessMonitor(
    private val policy: DarknessPolicy = DarknessPolicy(),
) {
    var isDormant: Boolean = false
        private set

    /** 暗くなった時刻。暗くないときは null */
    private var darkSinceMillis: Long? = null

    /** 明るさを測るたびに呼び、休止すべきかを返す */
    fun update(
        luma: Double,
        nowMillis: Long,
        isRecording: Boolean,
    ): Boolean {
        if (isDormant) {
            if (luma > policy.brightLuma) {
                isDormant = false
                darkSinceMillis = null
            }
            return isDormant
        }
        if (luma >= policy.darkLuma) {
            darkSinceMillis = null
            return false
        }
        val darkSince = darkSinceMillis ?: nowMillis.also { darkSinceMillis = it }
        isDormant = !isRecording && nowMillis - darkSince >= policy.dormantAfterMillis
        return isDormant
    }
}
