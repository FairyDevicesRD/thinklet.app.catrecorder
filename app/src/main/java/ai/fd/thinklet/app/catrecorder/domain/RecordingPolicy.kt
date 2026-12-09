package ai.fd.thinklet.app.catrecorder.domain

/**
 * 可変長録画の設定値。
 * 猫を検出する前の [prerollMillis] ぶんも録画の先頭に含める（プリロール）。
 * 猫が映るたびに終了までの猶予がリセットされ、猫が映らないまま [gracePeriodMillis] が過ぎるか、
 * 録画開始から [maxDurationMillis] に達したら録画を終える。
 * 録画を終えた後の [cooldownAfterRecordingMillis] と、手で録画を止めた後の [manualStopCooldownMillis] の間は、
 * 猫が映っても自動では録画を始めない。
 */
data class RecordingPolicy(
    val prerollMillis: Long = DEFAULT_PREROLL_MILLIS,
    val gracePeriodMillis: Long = DEFAULT_GRACE_PERIOD_MILLIS,
    val maxDurationMillis: Long = DEFAULT_MAX_DURATION_MILLIS,
    val manualStopCooldownMillis: Long = DEFAULT_MANUAL_STOP_COOLDOWN_MILLIS,
    val cooldownAfterRecordingMillis: Long = DEFAULT_COOLDOWN_AFTER_RECORDING_MILLIS,
) {
    companion object {
        /** THINKLET は推論 1 回に 0.5〜2 秒ほどかかり、猫が映ってから検出まで数秒遅れるため、余裕をみて 5 秒 */
        const val DEFAULT_PREROLL_MILLIS = 5_000L
        const val DEFAULT_GRACE_PERIOD_MILLIS = 10_000L
        const val DEFAULT_MAX_DURATION_MILLIS = 60_000L
        const val DEFAULT_MANUAL_STOP_COOLDOWN_MILLIS = 30_000L

        /** 録画を終えた直後に、まだ映っている猫で続けて録画しないようにする */
        const val DEFAULT_COOLDOWN_AFTER_RECORDING_MILLIS = 10_000L
    }
}
