package ai.fd.thinklet.app.catrecorder.data.recording

/** 録画ファイルへの書き出し先 */
fun interface SampleSink {
    fun write(sample: EncodedSample)
}

/**
 * 常時エンコードされるサンプルを受け取り、待機中は直近 [prerollUs] 分を [PrerollBuffer] に貯める。
 * 録画を開始すると、貯めておいたサンプルを先頭に書き出してから、以降のサンプルを書き続ける。
 *
 * スレッドセーフではないため、1 つのスレッドから呼び出すこと。
 */
class PrerollRecorder(
    prerollUs: Long,
) {
    private val buffer = PrerollBuffer(prerollUs)

    /** プリロールの長さ。録画中はバッファに貯めないので、変えても次の録画から効く */
    var prerollUs: Long
        get() = buffer.durationUs
        set(value) {
            buffer.durationUs = value
        }
    private var sink: SampleSink? = null

    /** 書き出したサンプルが映像のキーフレームから始まるようにするため、最初のキーフレームまでは書き出さない */
    private var hasWrittenKeyFrame = false

    val isRecording: Boolean
        get() = sink != null

    fun onSample(sample: EncodedSample) {
        val sink = sink
        if (sink == null) {
            buffer.add(sample)
        } else {
            writeTo(sink, sample)
        }
    }

    fun start(sink: SampleSink) {
        this.sink = sink
        hasWrittenKeyFrame = false
        buffer.drain().forEach { writeTo(sink, it) }
    }

    /** 録画を止め、書き出し先を返す。以降のサンプルは次の録画のプリロールとして貯める */
    fun stop(): SampleSink? = sink.also { sink = null }

    private fun writeTo(
        sink: SampleSink,
        sample: EncodedSample,
    ) {
        if (!hasWrittenKeyFrame) {
            if (sample.track != Track.VIDEO || !sample.isKeyFrame) return
            hasWrittenKeyFrame = true
        }
        sink.write(sample)
    }
}
