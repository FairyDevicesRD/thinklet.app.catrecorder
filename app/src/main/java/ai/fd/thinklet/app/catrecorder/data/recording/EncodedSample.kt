package ai.fd.thinklet.app.catrecorder.data.recording

enum class Track { VIDEO, AUDIO }

/** エンコード済みの 1 サンプル（映像の 1 フレーム、音声の 1 フレーム群）。時刻は `System.nanoTime` 基準のマイクロ秒 */
class EncodedSample(
    val track: Track,
    val data: ByteArray,
    val presentationTimeUs: Long,
    val isKeyFrame: Boolean,
)
