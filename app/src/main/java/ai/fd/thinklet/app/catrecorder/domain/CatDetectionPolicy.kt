package ai.fd.thinklet.app.catrecorder.domain

/**
 * 検出結果から猫を判定する設定値。
 * スコアが [scoreThreshold] 以上の `cat` を猫とみなし、猫の検出が [detectionsToStart] 回続いたら録画を始める
 * （連続した検出は [ConsecutiveCatDetections] が数える）。
 *
 * [scoreThreshold] は物体検出全体の閾値（`CatAnalyzer`、0.25）とは別で、それより低くしても 0.25 未満の検出は届かない。
 */
data class CatDetectionPolicy(
    val scoreThreshold: Float = DEFAULT_SCORE_THRESHOLD,
    val detectionsToStart: Int = DEFAULT_DETECTIONS_TO_START,
) {
    fun containsCat(detections: List<DetectionResult>): Boolean = catScore(detections) != null

    /** 検出した猫のうち最も高いスコア。猫がいなければ null */
    fun catScore(detections: List<DetectionResult>): Float? =
        detections.filter { it.label == CAT_LABEL && it.score >= scoreThreshold }.maxOfOrNull { it.score }

    companion object {
        private const val CAT_LABEL = "cat"

        const val DEFAULT_SCORE_THRESHOLD = 0.25f

        /** 1 フレームだけの誤検出で録画しないよう、2 回続けて検出してから始める */
        const val DEFAULT_DETECTIONS_TO_START = 2
    }
}
