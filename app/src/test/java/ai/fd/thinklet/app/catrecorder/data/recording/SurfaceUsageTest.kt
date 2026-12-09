package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class SurfaceUsageTest {
    private val usage = SurfaceUsage()
    private var releaseCount = 0

    @Test
    fun releasesAtOnce_whenSurfaceIsNotInUse() {
        usage.releaseWhenUnused { releaseCount++ }

        assertEquals(1, releaseCount)
    }

    @Test
    fun waitsUntilCameraStopsUsingSurface() {
        usage.onProvided()

        usage.releaseWhenUnused { releaseCount++ }
        assertEquals(0, releaseCount)

        usage.onReleased()
        assertEquals(1, releaseCount)
    }

    @Test
    fun waitsForEveryProvidedSurface() {
        // 回転などで CameraX が要求し直すと、前のサーフェスの使用終了より先に次を渡すことがある
        usage.onProvided()
        usage.onProvided()
        usage.releaseWhenUnused { releaseCount++ }

        usage.onReleased()
        assertEquals(0, releaseCount)

        usage.onReleased()
        assertEquals(1, releaseCount)
    }

    @Test
    fun releasesOnlyOnce() {
        usage.onProvided()
        usage.releaseWhenUnused { releaseCount++ }
        usage.onReleased()

        usage.onProvided()
        usage.onReleased()

        assertEquals(1, releaseCount)
    }
}
