package ai.fd.thinklet.app.catrecorder.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class DetectionResultTest {
    private val box = BoundingBox(left = 0.1f, top = 0.2f, right = 0.3f, bottom = 0.4f)

    @Test
    fun text_combinesLabelAndScoreWithTwoDecimals() {
        val defaultLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            val result = DetectionResult(boundingBox = box, label = "cat", score = 0.8765f)

            assertEquals("cat (0.88)", result.text)
        } finally {
            Locale.setDefault(defaultLocale)
        }
    }
}
