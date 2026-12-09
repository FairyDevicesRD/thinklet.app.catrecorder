package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PrerollRecorderTest {
    private class FakeSink : SampleSink {
        val written = mutableListOf<EncodedSample>()

        override fun write(sample: EncodedSample) {
            written += sample
        }
    }

    private val recorder = PrerollRecorder(prerollUs = 3_000_000L)

    @Test
    fun isNotRecording_initially() {
        assertFalse(recorder.isRecording)
    }

    @Test
    fun start_writesBufferedSamplesFirst_thenFollowingSamples() {
        val buffered = listOf(video(0, key = true), audio(10_000), video(33_000))
        buffered.forEach(recorder::onSample)
        val sink = FakeSink()

        recorder.start(sink)
        val following = video(66_000)
        recorder.onSample(following)

        assertTrue(recorder.isRecording)
        assertEquals(buffered + following, sink.written)
    }

    @Test
    fun start_withEmptyBuffer_waitsForVideoKeyFrame() {
        val sink = FakeSink()
        recorder.start(sink)

        recorder.onSample(audio(0))
        recorder.onSample(video(33_000))
        val key = video(66_000, key = true)
        val afterKey = audio(70_000)
        recorder.onSample(key)
        recorder.onSample(afterKey)

        assertEquals(listOf(key, afterKey), sink.written)
    }

    @Test
    fun stop_returnsSinkAndStopsWriting() {
        val sink = FakeSink()
        recorder.onSample(video(0, key = true))
        recorder.start(sink)

        val stopped = recorder.stop()
        recorder.onSample(video(33_000, key = true))

        assertSame(sink, stopped)
        assertFalse(recorder.isRecording)
        assertEquals(1, sink.written.size)
    }

    @Test
    fun stop_returnsNull_whenNotRecording() {
        assertNull(recorder.stop())
    }

    @Test
    fun samplesAfterStop_areBufferedForNextRecording() {
        recorder.start(FakeSink())
        recorder.stop()
        val afterStop = video(1_000_000L, key = true)
        recorder.onSample(afterStop)
        val next = FakeSink()

        recorder.start(next)

        assertEquals(listOf(afterStop), next.written)
    }

    @Test
    fun samplesWrittenToRecording_areNotReusedAsNextPreroll() {
        recorder.start(FakeSink())
        recorder.onSample(video(0, key = true))
        recorder.stop()
        val next = FakeSink()

        recorder.start(next)

        assertTrue(next.written.isEmpty())
    }

    @Test
    fun prerollChangedWhileRecording_appliesToNextRecording() {
        // 録画中はバッファに貯めないので、長さを変えても今の録画には影響しない
        recorder.start(FakeSink())
        recorder.prerollUs = 1_000_000L
        recorder.stop()
        (0..5).forEach { second -> recorder.onSample(video(second * 1_000_000L, key = true)) }
        val next = FakeSink()

        recorder.start(next)

        assertEquals(1_000_000L, recorder.prerollUs)
        assertEquals(listOf(4_000_000L, 5_000_000L), next.written.map { it.presentationTimeUs })
    }

    private fun video(
        ptsUs: Long,
        key: Boolean = false,
    ) = EncodedSample(Track.VIDEO, ByteArray(1), ptsUs, isKeyFrame = key)

    private fun audio(ptsUs: Long) = EncodedSample(Track.AUDIO, ByteArray(1), ptsUs, isKeyFrame = true)
}
