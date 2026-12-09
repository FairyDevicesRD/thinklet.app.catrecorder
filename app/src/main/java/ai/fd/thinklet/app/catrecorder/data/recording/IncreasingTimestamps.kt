package ai.fd.thinklet.app.catrecorder.data.recording

/**
 * MP4 にはトラックごとに時刻が増えていく順でしか書けない（音声の再開直後などに戻ることがある）ため、
 * それまでに書いた時刻より後のサンプルだけを通す
 */
class IncreasingTimestamps {
    private val latestUs = mutableMapOf<Track, Long>()

    fun accept(
        track: Track,
        presentationTimeUs: Long,
    ): Boolean {
        if (presentationTimeUs <= (latestUs[track] ?: Long.MIN_VALUE)) return false
        latestUs[track] = presentationTimeUs
        return true
    }
}
