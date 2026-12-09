package ai.fd.thinklet.app.catrecorder.data.recording

import android.media.MediaCodec
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.ByteBuffer

@RunWith(AndroidJUnit4::class)
class EncodedSamplesTest {
    private val buffer = ByteBuffer.wrap(byteArrayOf(0, 1, 2, 3, 4, 5))

    @Test
    fun copiesOnlyTheRangeOfTheSample() {
        val info = MediaCodec.BufferInfo().apply { set(2, 3, 1_000L, 0) }

        val sample = buffer.toEncodedSample(Track.VIDEO, info)

        assertArrayEquals(byteArrayOf(2, 3, 4), sample.data)
        assertEquals(Track.VIDEO, sample.track)
        assertEquals(1_000L, sample.presentationTimeUs)
        assertFalse(sample.isKeyFrame)
    }

    @Test
    fun keyFrameFlag_isKept() {
        val info = MediaCodec.BufferInfo().apply { set(0, 6, 0L, MediaCodec.BUFFER_FLAG_KEY_FRAME) }

        assertTrue(buffer.toEncodedSample(Track.VIDEO, info).isKeyFrame)
    }

    @Test
    fun copy_isNotAffectedByLaterWritesToTheBuffer() {
        val info = MediaCodec.BufferInfo().apply { set(0, 2, 0L, 0) }
        val sample = buffer.toEncodedSample(Track.AUDIO, info)

        // エンコーダに返したバッファは次の出力で上書きされる
        buffer.put(0, 9)

        assertArrayEquals(byteArrayOf(0, 1), sample.data)
    }
}
