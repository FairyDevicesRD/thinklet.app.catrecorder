package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayGeometryTest {
    private val wholeImage = BoundingBox(0f, 0f, 1f, 1f)
    private val squareCanvas = Size(100f, 100f)

    @Test
    fun fit_widerImage_isLetterboxedVertically() {
        // 200x100 を 100x100 に収めると 0.5 倍になり、上下に 25 ずつ余白ができる
        assertEquals(
            Rect(0f, 25f, 100f, 75f),
            mapToCanvas(wholeImage, imageWidth = 200, imageHeight = 100, squareCanvas, OverlayScaleType.FIT),
        )
    }

    @Test
    fun fit_tallerImage_isLetterboxedHorizontally() {
        assertEquals(
            Rect(25f, 0f, 75f, 100f),
            mapToCanvas(wholeImage, imageWidth = 100, imageHeight = 200, squareCanvas, OverlayScaleType.FIT),
        )
    }

    @Test
    fun fill_widerImage_isCroppedHorizontally() {
        // 200x100 で埋めると等倍になり、左右 50 ずつがはみ出す
        assertEquals(
            Rect(0f, 0f, 100f, 100f),
            mapToCanvas(BoundingBox(0.25f, 0f, 0.75f, 1f), imageWidth = 200, imageHeight = 100, squareCanvas, OverlayScaleType.FILL),
        )
    }

    @Test
    fun fill_tallerImage_isCroppedVertically() {
        assertEquals(
            Rect(0f, 0f, 100f, 100f),
            mapToCanvas(BoundingBox(0f, 0.25f, 1f, 0.75f), imageWidth = 100, imageHeight = 200, squareCanvas, OverlayScaleType.FILL),
        )
    }

    @Test
    fun boxInsideImage_isScaledAndOffset() {
        assertEquals(
            Rect(10f, 30f, 50f, 50f),
            mapToCanvas(BoundingBox(0.1f, 0.1f, 0.5f, 0.5f), imageWidth = 200, imageHeight = 100, squareCanvas, OverlayScaleType.FIT),
        )
    }
}
