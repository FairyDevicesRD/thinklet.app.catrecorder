package ai.fd.thinklet.app.catrecorder.ui

/** 経過時間を `mm:ss` に整える。1 秒未満は切り捨て、負の値は 0 とみなす */
fun formatMinutesSeconds(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0L) / 1_000
    return "${twoDigits(totalSeconds / 60)}:${twoDigits(totalSeconds % 60)}"
}

private fun twoDigits(value: Long): String = value.toString().padStart(2, '0')
