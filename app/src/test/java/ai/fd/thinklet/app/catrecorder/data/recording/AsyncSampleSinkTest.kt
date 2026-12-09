package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class AsyncSampleSinkTest {
    /** 積まれた処理を、[runAll] を呼ぶまで実行しない */
    private class QueueExecutor : Executor {
        private val tasks = ArrayDeque<Runnable>()

        override fun execute(command: Runnable) {
            tasks.addLast(command)
        }

        fun runAll() {
            while (tasks.isNotEmpty()) tasks.removeFirst().run()
        }
    }

    private val written = mutableListOf<EncodedSample>()
    private val executor = QueueExecutor()
    private val sink = AsyncSampleSink(target = { written += it }, executor = executor)

    @Test
    fun write_returnsWithoutWritingToTarget() {
        sink.write(video(0))

        assertTrue(written.isEmpty())
    }

    @Test
    fun write_writesToTargetInOrder_onExecutor() {
        val samples = listOf(video(0), video(33_000), video(66_000))

        samples.forEach(sink::write)
        executor.runAll()

        assertEquals(samples, written)
    }

    private fun video(ptsUs: Long) = EncodedSample(Track.VIDEO, ByteArray(1), ptsUs, isKeyFrame = false)
}
