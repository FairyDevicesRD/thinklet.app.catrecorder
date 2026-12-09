package ai.fd.thinklet.app.catrecorder.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatDetectionPolicyTest {
    private val box = BoundingBox(left = 0f, top = 0f, right = 1f, bottom = 1f)
    private val policy = CatDetectionPolicy()

    private fun detection(
        label: String,
        score: Float = 0.9f,
    ) = DetectionResult(boundingBox = box, label = label, score = score)

    @Test
    fun defaults_areScoreThresholdOfDetector_andTwoConsecutiveDetections() {
        assertEquals(0.25f, policy.scoreThreshold)
        assertEquals(2, policy.detectionsToStart)
    }

    @Test
    fun containsCat_returnsFalse_whenNothingIsDetected() {
        assertFalse(policy.containsCat(emptyList()))
    }

    @Test
    fun containsCat_returnsFalse_whenOnlyOtherObjectsAreDetected() {
        assertFalse(policy.containsCat(listOf(detection("dog"), detection("person"))))
    }

    @Test
    fun containsCat_returnsTrue_whenCatIsAmongDetections() {
        assertTrue(policy.containsCat(listOf(detection("dog"), detection("cat"))))
    }

    @Test
    fun catScore_isNull_whenNoCatIsDetected() {
        assertNull(policy.catScore(listOf(detection("dog", 0.9f))))
    }

    @Test
    fun catScore_isTheHighestScoreAmongCats() {
        val detections = listOf(detection("cat", 0.4f), detection("dog", 0.95f), detection("cat", 0.7f))

        assertEquals(0.7f, policy.catScore(detections))
    }

    @Test
    fun catsBelowScoreThreshold_areNotCats() {
        // 猫用の閾値。物体検出全体の閾値とは別に、猫と判定するスコアを上げられる
        val strict = CatDetectionPolicy(scoreThreshold = 0.6f)
        val detections = listOf(detection("cat", 0.4f), detection("cat", 0.59f))

        assertNull(strict.catScore(detections))
        assertFalse(strict.containsCat(detections))
        assertEquals(0.6f, strict.catScore(detections + detection("cat", 0.6f)))
    }
}
