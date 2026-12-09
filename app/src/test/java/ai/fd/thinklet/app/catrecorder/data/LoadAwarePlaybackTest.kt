package ai.fd.thinklet.app.catrecorder.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LoadAwarePlaybackTest {
    private val played = mutableListOf<Int>()
    private val playback = LoadAwarePlayback { sampleId -> played += sampleId }

    @Test
    fun request_playsImmediately_whenSampleIsLoaded() {
        playback.onLoadComplete(sampleId = 1, succeeded = true)

        playback.request(1)

        assertEquals(listOf(1), played)
    }

    @Test
    fun request_isDeferredUntilSampleIsLoaded() {
        playback.request(1)
        assertEquals(emptyList<Int>(), played)

        playback.onLoadComplete(sampleId = 1, succeeded = true)

        assertEquals(listOf(1), played)
    }

    @Test
    fun deferredRequest_isPlayedOnlyOnce() {
        playback.request(1)
        playback.onLoadComplete(sampleId = 1, succeeded = true)

        playback.request(1)

        assertEquals(listOf(1, 1), played)
    }

    @Test
    fun loadingAnotherSample_doesNotPlayDeferredRequest() {
        playback.request(1)

        playback.onLoadComplete(sampleId = 2, succeeded = true)

        assertEquals(emptyList<Int>(), played)
    }

    @Test
    fun deferredRequest_isDropped_whenLoadFails() {
        playback.request(1)

        playback.onLoadComplete(sampleId = 1, succeeded = false)
        playback.request(1)

        assertEquals(emptyList<Int>(), played)
    }

    @Test
    fun deferredRequest_isDiscarded_whenClosedBeforeLoaded() {
        playback.request(1)

        playback.close()
        playback.onLoadComplete(sampleId = 1, succeeded = true)

        assertEquals(emptyList<Int>(), played)
    }

    @Test
    fun request_isIgnored_afterClose() {
        playback.onLoadComplete(sampleId = 1, succeeded = true)

        playback.close()
        playback.request(1)

        assertEquals(emptyList<Int>(), played)
    }
}
