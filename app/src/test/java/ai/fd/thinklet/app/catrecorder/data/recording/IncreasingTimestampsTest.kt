package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IncreasingTimestampsTest {
    private val timestamps = IncreasingTimestamps()

    @Test
    fun firstSample_isAccepted() {
        assertTrue(timestamps.accept(Track.VIDEO, 0L))
    }

    @Test
    fun laterSample_isAccepted() {
        timestamps.accept(Track.VIDEO, 100L)

        assertTrue(timestamps.accept(Track.VIDEO, 101L))
    }

    @Test
    fun sameTimestamp_isRejected() {
        timestamps.accept(Track.VIDEO, 100L)

        assertFalse(timestamps.accept(Track.VIDEO, 100L))
    }

    @Test
    fun earlierTimestamp_isRejected_andDoesNotMoveTheLatest() {
        timestamps.accept(Track.AUDIO, 100L)

        assertFalse(timestamps.accept(Track.AUDIO, 50L))
        // 戻った時刻を覚えてしまうと、その後の 50〜100 のサンプルを通してしまう
        assertFalse(timestamps.accept(Track.AUDIO, 80L))
    }

    @Test
    fun tracks_areCheckedIndependently() {
        timestamps.accept(Track.VIDEO, 100L)

        assertTrue(timestamps.accept(Track.AUDIO, 50L))
    }
}
