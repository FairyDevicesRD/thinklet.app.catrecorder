package ai.fd.thinklet.app.catrecorder.domain

/**
 * 映像が暗いときに猫の検出などを休止するための設定値。
 * 平均輝度（0〜255）が [darkLuma] を下回った状態が [dormantAfterMillis] 続いたら休止し、
 * [brightLuma] を上回ったら復帰する。しきい値を分けることで、明るさの揺らぎで休止と復帰を繰り返さないようにする。
 */
data class DarknessPolicy(
    val darkLuma: Double = DEFAULT_DARK_LUMA,
    val brightLuma: Double = DEFAULT_BRIGHT_LUMA,
    val dormantAfterMillis: Long = DEFAULT_DORMANT_AFTER_MILLIS,
) {
    companion object {
        const val DEFAULT_DARK_LUMA = 30.0
        const val DEFAULT_BRIGHT_LUMA = 50.0
        const val DEFAULT_DORMANT_AFTER_MILLIS = 30_000L
    }
}
