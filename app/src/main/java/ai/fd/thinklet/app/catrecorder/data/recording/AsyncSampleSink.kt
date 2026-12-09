package ai.fd.thinklet.app.catrecorder.data.recording

import java.util.concurrent.Executor

/**
 * 書き出しを [executor] のスレッドに任せ、呼び出し元をすぐに返す。
 *
 * エンコーダの出力を受け取るスレッドで録画ファイルに書き込むと、プリロールをまとめて書く間などに出力が取り出されず、
 * 入力のフレームが落ちるため。[target] は [executor] のスレッドだけで触ること。
 */
class AsyncSampleSink(
    private val target: SampleSink,
    private val executor: Executor,
) : SampleSink {
    override fun write(sample: EncodedSample) {
        executor.execute { target.write(sample) }
    }
}
