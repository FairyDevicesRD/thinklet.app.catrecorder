package ai.fd.thinklet.app.catrecorder.domain

/**
 * 正規化座標（0.0〜1.0）で表したバウンディングボックス。
 */
data class BoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

data class DetectionResult(
    val boundingBox: BoundingBox,
    val label: String,
    val score: Float,
) {
    val text: String
        get() = "$label (${"%.2f".format(score)})"
}
