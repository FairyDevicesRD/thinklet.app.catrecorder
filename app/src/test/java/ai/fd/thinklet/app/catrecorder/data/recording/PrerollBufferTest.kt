package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrerollBufferTest {
    private val buffer = PrerollBuffer(durationUs = 3_000_000L)

    @Test
    fun drain_isEmpty_whenNothingIsAdded() {
        assertTrue(buffer.drain().isEmpty())
    }

    @Test
    fun drain_returnsSamplesInOrderFromFirstKeyFrame() {
        val samples = listOf(video(0, key = true), audio(10_000), video(33_000), audio(20_000))
        samples.forEach(buffer::add)

        assertEquals(samples, buffer.drain())
    }

    @Test
    fun drain_skipsSamplesBeforeFirstKeyFrame_becauseTheyCannotBeDecoded() {
        buffer.add(video(0))
        buffer.add(audio(10_000))
        val key = video(33_000, key = true)
        buffer.add(key)

        assertEquals(listOf(key), buffer.drain())
    }

    @Test
    fun drain_clearsBuffer() {
        buffer.add(video(0, key = true))

        buffer.drain()

        assertTrue(buffer.drain().isEmpty())
    }

    @Test
    fun oldSamples_areDiscarded_fromLatestKeyFrameThatStillCoversDuration() {
        // キーフレームは 1 秒ごと。最新は 5.5 秒なので、2.5 秒以前で最新のキーフレーム（2 秒）から残す
        (0..5).forEach { second -> buffer.add(video(second * 1_000_000L, key = true)) }
        buffer.add(video(5_500_000L))

        val drained = buffer.drain()

        assertEquals(2_000_000L, drained.first().presentationTimeUs)
        assertEquals(listOf(2_000_000L, 3_000_000L, 4_000_000L, 5_000_000L, 5_500_000L), drained.map { it.presentationTimeUs })
    }

    @Test
    fun oldSamples_areKept_whenNoKeyFrameIsOldEnough() {
        buffer.add(video(0, key = true))
        buffer.add(video(1_000_000L))
        buffer.add(video(2_000_000L))
        buffer.add(video(2_900_000L))

        assertEquals(4, buffer.drain().size)
    }

    @Test
    fun audioSamplesBeforeRetainedKeyFrame_areDiscardedToo() {
        buffer.add(video(0, key = true))
        buffer.add(audio(500_000L))
        buffer.add(video(1_000_000L, key = true))
        buffer.add(audio(1_500_000L))
        buffer.add(video(4_000_000L))

        val drained = buffer.drain()

        assertEquals(listOf(1_000_000L, 1_500_000L, 4_000_000L), drained.map { it.presentationTimeUs })
    }

    @Test
    fun samplesBeforeLongGap_areDiscarded_soThatRecordingDoesNotFreezeAcrossIt() {
        // アプリがバックグラウンドにある間などはカメラが止まり、映像が途切れる
        buffer.add(video(0, key = true))
        buffer.add(audio(10_000))
        buffer.add(video(33_000))
        val afterGap = video(60_000_000L, key = true)
        buffer.add(afterGap)

        assertEquals(listOf(afterGap), buffer.drain())
    }

    @Test
    fun nonKeyFrameAfterLongGap_isDiscardedToo() {
        buffer.add(video(0, key = true))
        buffer.add(video(60_000_000L))
        val key = video(60_033_000L, key = true)
        buffer.add(key)

        assertEquals(listOf(key), buffer.drain())
    }

    @Test
    fun audioWhileVideoIsPaused_isNotAccumulated() {
        // 暗いときはエンコーダに映像を流さないが、音声は届き続ける
        buffer.add(video(0, key = true))
        (1..600).forEach { i -> buffer.add(audio(i * 100_000L)) }

        // 映像が途切れて保持期間を過ぎた時点で、途切れる前の映像ごと捨てる
        assertTrue(buffer.drain().isEmpty())
    }

    @Test
    fun audioRightAfterVideo_isKept() {
        buffer.add(video(0, key = true))
        buffer.add(audio(3_000_000L))

        assertEquals(2, buffer.drain().size)
    }

    @Test
    fun videoAfterPause_startsFreshPreroll() {
        buffer.add(video(0, key = true))
        buffer.add(audio(10_000_000L))
        val key = video(60_000_000L, key = true)
        buffer.add(key)

        assertEquals(listOf(key), buffer.drain())
    }

    // ---- 長さの変更 ----

    @Test
    fun shorteningDuration_discardsOldSamples_whenNextVideoSampleIsAdded() {
        (0..5).forEach { second -> buffer.add(video(second * 1_000_000L, key = true)) }

        buffer.durationUs = 1_000_000L
        buffer.add(video(5_500_000L))

        assertEquals(listOf(4_000_000L, 5_000_000L, 5_500_000L), buffer.drain().map { it.presentationTimeUs })
    }

    @Test
    fun shorteningDuration_doesNotDiscardUntilNextVideoSample() {
        (0..5).forEach { second -> buffer.add(video(second * 1_000_000L, key = true)) }

        buffer.durationUs = 1_000_000L

        assertEquals(4, buffer.drain().size)
    }

    @Test
    fun lengtheningDuration_keepsMoreFromThenOn() {
        (0..5).forEach { second -> buffer.add(video(second * 1_000_000L, key = true)) }

        buffer.durationUs = 5_000_000L
        (6..9).forEach { second -> buffer.add(video(second * 1_000_000L, key = true)) }

        // 変えた時点では 2〜5 秒しか無く、その後は 5 秒ぶん（4〜9 秒）まで溜まる
        assertEquals((4L..9L).map { it * 1_000_000L }, buffer.drain().map { it.presentationTimeUs })
    }

    @Test
    fun zeroDuration_keepsFromLatestKeyFrame() {
        val zero = PrerollBuffer(durationUs = 0L)
        zero.add(video(0, key = true))
        zero.add(video(33_000))
        val key = video(1_000_000L, key = true)
        zero.add(key)

        assertEquals(listOf(key), zero.drain())
    }

    @Test
    fun zeroDuration_keepsFramesSinceLatestKeyFrame_insteadOfTreatingEveryFrameAsGap() {
        // 0 にしても、キーフレームの間のフレームを途切れとみなして捨てない（直前のキーフレームからの映像が残る）
        val zero = PrerollBuffer(durationUs = 0L)
        val key = video(0, key = true)
        val following = video(33_000)
        zero.add(key)
        zero.add(following)
        zero.add(audio(40_000))

        assertEquals(listOf(key, following).map { it.presentationTimeUs } + 40_000L, zero.drain().map { it.presentationTimeUs })
    }

    @Test
    fun shortDuration_stillDiscardsAcrossGapLongerThanKeyFrameInterval() {
        val zero = PrerollBuffer(durationUs = 0L)
        zero.add(video(0, key = true))
        val afterGap = video(1_000_001L, key = true)
        zero.add(afterGap)

        assertEquals(listOf(afterGap), zero.drain())
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeDuration_isRejected() {
        buffer.durationUs = -1L
    }

    private fun video(
        ptsUs: Long,
        key: Boolean = false,
    ) = EncodedSample(Track.VIDEO, ByteArray(1), ptsUs, isKeyFrame = key)

    private fun audio(ptsUs: Long) = EncodedSample(Track.AUDIO, ByteArray(1), ptsUs, isKeyFrame = true)
}
