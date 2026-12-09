package ai.fd.thinklet.app.catrecorder.analysis

import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatAnalyzerTest {
    @Test
    fun inferenceThreadCount_leavesOneCoreForRecording() {
        assertEquals(3, inferenceThreadCount(availableProcessors = 4))
    }

    @Test
    fun inferenceThreadCount_isAtLeastOne() {
        assertEquals(1, inferenceThreadCount(availableProcessors = 1))
    }

    @Test
    fun inferenceThreadCount_isAtMostFour() {
        assertEquals(4, inferenceThreadCount(availableProcessors = 8))
    }

    @Test
    fun upgradeBackend_isGpuWithCpu_whenGpuIsAvailable() {
        assertEquals(InferenceBackend.GPU_WITH_CPU, upgradeBackend(gpuAvailable = true))
    }

    @Test
    fun upgradeBackend_isNone_whenGpuIsUnavailable() {
        assertNull(upgradeBackend(gpuAvailable = false))
    }

    @Test
    fun parseDetections_keepsDetectionsAboveThreshold_withKnownLabel() {
        // 1 件あたり [xmin, ymin, xmax, ymax, score, classId]
        val output =
            floatArrayOf(
                0.1f,
                0.2f,
                0.3f,
                0.4f,
                0.9f,
                15f,
                0.5f,
                0.5f,
                0.6f,
                0.6f,
                0.1f,
                15f,
                0.0f,
                0.0f,
                1.0f,
                1.0f,
                0.8f,
                99f,
            )

        val results = parseDetections(output, labels = cocoLabels, scoreThreshold = 0.25f)

        assertEquals(
            listOf(DetectionResult(BoundingBox(0.1f, 0.2f, 0.3f, 0.4f), "cat", 0.9f)),
            results,
        )
    }

    @Test
    fun rotatedSize_swapsWidthAndHeight_whenRotatedByQuarterTurn() {
        assertEquals(480 to 640, rotatedSize(width = 640, height = 480, rotationDegrees = 90))
        assertEquals(480 to 640, rotatedSize(width = 640, height = 480, rotationDegrees = 270))
    }

    @Test
    fun rotatedSize_keepsWidthAndHeight_whenRotatedByHalfTurn() {
        assertEquals(640 to 480, rotatedSize(width = 640, height = 480, rotationDegrees = 0))
        assertEquals(640 to 480, rotatedSize(width = 640, height = 480, rotationDegrees = 180))
    }
}
