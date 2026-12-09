package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

enum class OverlayScaleType {
    FIT,
    FILL,
}

@Composable
fun ObjectDetectionOverlay(
    modifier: Modifier = Modifier,
    detectedObjects: List<DetectionResult>,
    imageWidth: Int,
    imageHeight: Int,
    scaleType: OverlayScaleType = OverlayScaleType.FIT,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        if (imageWidth <= 0 || imageHeight <= 0) return@Canvas

        val textPaint =
            Paint().apply {
                color = Color.White.toArgb()
                textSize = 40f
            }
        val backgroundPaint =
            Paint().apply {
                color = Color.Black.copy(alpha = 0.5f).toArgb()
            }

        detectedObjects.forEach { detectionResult ->
            val rect = mapToCanvas(detectionResult.boundingBox, imageWidth, imageHeight, size, scaleType)

            drawRect(
                color = Color.Red,
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = 4f),
            )

            val textBounds = android.graphics.Rect()
            textPaint.getTextBounds(detectionResult.text, 0, detectionResult.text.length, textBounds)
            val textHeight = textBounds.height()
            val textWidth = textBounds.width()

            val backgroundRect =
                RectF(
                    rect.left,
                    rect.top,
                    rect.left + textWidth + 8,
                    rect.top + textHeight + 8,
                )

            drawContext.canvas.nativeCanvas.drawRect(backgroundRect, backgroundPaint)
            drawContext.canvas.nativeCanvas.drawText(
                detectionResult.text,
                rect.left + 4,
                rect.top + textHeight + 4,
                textPaint,
            )
        }
    }
}

/**
 * 画像上の正規化座標の [box] を、画像を [canvasSize] に [scaleType] で収めたときのキャンバス上の座標に変換する。
 */
internal fun mapToCanvas(
    box: BoundingBox,
    imageWidth: Int,
    imageHeight: Int,
    canvasSize: Size,
    scaleType: OverlayScaleType,
): Rect {
    // FIT は画像全体が収まる縮尺、FILL はキャンバス全体を覆う縮尺にして、中央に置く
    val widthRatio = canvasSize.width / imageWidth
    val heightRatio = canvasSize.height / imageHeight
    val scale =
        when (scaleType) {
            OverlayScaleType.FIT -> min(widthRatio, heightRatio)
            OverlayScaleType.FILL -> max(widthRatio, heightRatio)
        }
    val displayedImageWidth = imageWidth * scale
    val displayedImageHeight = imageHeight * scale
    val offsetX = (canvasSize.width - displayedImageWidth) / 2f
    val offsetY = (canvasSize.height - displayedImageHeight) / 2f

    return Rect(
        left = box.left * displayedImageWidth + offsetX,
        top = box.top * displayedImageHeight + offsetY,
        right = box.right * displayedImageWidth + offsetX,
        bottom = box.bottom * displayedImageHeight + offsetY,
    )
}
