package ai.fd.thinklet.app.catrecorder.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsecutiveCatDetectionsTest {
    private val detections = ConsecutiveCatDetections()

    @Test
    fun reachesCount_onFirstDetection_whenOneIsEnough() {
        assertTrue(detections.onCatDetected(detectionsToStart = 1))
    }

    @Test
    fun reachesCount_onlyAfterEnoughConsecutiveDetections() {
        assertFalse(detections.onCatDetected(detectionsToStart = 3))
        assertFalse(detections.onCatDetected(detectionsToStart = 3))
        assertTrue(detections.onCatDetected(detectionsToStart = 3))
    }

    @Test
    fun frameWithoutCat_restartsCounting() {
        detections.onCatDetected(detectionsToStart = 2)

        detections.onNoCat()

        assertFalse(detections.onCatDetected(detectionsToStart = 2))
        assertTrue(detections.onCatDetected(detectionsToStart = 2))
    }

    @Test
    fun keepsReportingReached_whileCatStaysDetected() {
        detections.onCatDetected(detectionsToStart = 2)
        detections.onCatDetected(detectionsToStart = 2)

        assertTrue(detections.onCatDetected(detectionsToStart = 2))
    }

    @Test
    fun reset_restartsCounting() {
        detections.onCatDetected(detectionsToStart = 2)

        detections.reset()

        assertFalse(detections.onCatDetected(detectionsToStart = 2))
    }

    @Test
    fun count_isTheNumberOfConsecutiveDetections() {
        assertEquals(0, detections.count)

        detections.onCatDetected(detectionsToStart = 3)
        detections.onCatDetected(detectionsToStart = 3)

        assertEquals(2, detections.count)
    }

    @Test
    fun count_isZero_afterFrameWithoutCat() {
        detections.onCatDetected(detectionsToStart = 3)

        detections.onNoCat()

        assertEquals(0, detections.count)
    }
}
