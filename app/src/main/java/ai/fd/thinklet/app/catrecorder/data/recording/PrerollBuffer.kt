package ai.fd.thinklet.app.catrecorder.data.recording

/**
 * 録画開始前の直近 [durationUs] 分のサンプルを保持するリングバッファ。
 *
 * 映像はキーフレームからでないと再生できないため、常に映像のキーフレームから始まるように保持する。
 * 古いサンプルは「最新の映像から [durationUs] 以上前で、最も新しいキーフレーム」より前を捨てるので、
 * 取り出せる長さは [durationUs] 以上（最大でキーフレーム間隔ぶん長い）になる。
 * [durationUs] は動作中に変えられる。短くしたら次の映像のサンプルを足すときに古いものを捨て、
 * 長くしたらそこから溜まる（すぐには長くならない）
 */
class PrerollBuffer(
    durationUs: Long,
) {
    var durationUs: Long = durationUs
        set(value) {
            require(value >= 0) { "durationUs must not be negative: $value" }
            field = value
        }

    private val samples = ArrayDeque<EncodedSample>()
    private var lastVideoUs: Long? = null

    fun add(sample: EncodedSample) {
        // アプリがバックグラウンドにある間や暗くて休止している間などで映像が途切れたら、途切れる前の映像は捨てる
        // （残すと、録画が途切れていた時間ずっと止まった映像になる）。
        // 音声は映像が途切れている間も届くため、音声で判定することで溜まり続けないようにする
        // 途切れの判定は、プリロールを 0 にしても直前のキーフレームからの映像（GOP）を残せるよう、キーフレーム間隔より短くしない
        val last = lastVideoUs
        if (last != null && sample.presentationTimeUs - last > maxOf(durationUs, MIN_GAP_US)) samples.clear()
        if (sample.track == Track.VIDEO) lastVideoUs = sample.presentationTimeUs
        if (samples.isEmpty() && !sample.isVideoKeyFrame()) return
        samples.addLast(sample)
        if (sample.track == Track.VIDEO) discardOldSamples(latestVideoUs = sample.presentationTimeUs)
    }

    /** 保持しているサンプルを古い順に返し、空にする */
    fun drain(): List<EncodedSample> = samples.toList().also { samples.clear() }

    private fun discardOldSamples(latestVideoUs: Long) {
        val oldestNeededKeyFrame =
            samples.lastOrNull { it.isVideoKeyFrame() && it.presentationTimeUs <= latestVideoUs - durationUs } ?: return
        while (samples.first() !== oldestNeededKeyFrame) {
            samples.removeFirst()
        }
    }

    private fun EncodedSample.isVideoKeyFrame() = track == Track.VIDEO && isKeyFrame

    private companion object {
        /** 映像が途切れたとみなす最短の間隔（キーフレーム間隔 [VideoEncoder.I_FRAME_INTERVAL_SECONDS] と同じ 1 秒） */
        const val MIN_GAP_US = 1_000_000L
    }
}
