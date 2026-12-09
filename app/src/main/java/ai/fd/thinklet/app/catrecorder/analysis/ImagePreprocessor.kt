package ai.fd.thinklet.app.catrecorder.analysis

/** 時計回りに [rotationDegrees] 回した後の幅と高さ */
internal fun rotatedSize(
    width: Int,
    height: Int,
    rotationDegrees: Int,
): Pair<Int, Int> = if (rotationDegrees % 180 == 0) width to height else height to width

/**
 * 幅 [width]・高さ [height] の画像を時計回りに [rotationDegrees] 回し、
 * [outWidth]×[outHeight] に最近傍法で縮めたときに、出力の各画素がどの入力の画素から来るか。
 */
internal fun sourceIndices(
    width: Int,
    height: Int,
    rotationDegrees: Int,
    outWidth: Int,
    outHeight: Int,
): IntArray {
    val (rotatedWidth, rotatedHeight) = rotatedSize(width, height, rotationDegrees)
    val rotation = (rotationDegrees % 360 + 360) % 360
    val indices = IntArray(outWidth * outHeight)
    for (y in 0 until outHeight) {
        // 出力の画素の中心に最も近い、回した後の画像の画素
        val ry = (2 * y + 1) * rotatedHeight / (2 * outHeight)
        for (x in 0 until outWidth) {
            val rx = (2 * x + 1) * rotatedWidth / (2 * outWidth)
            indices[y * outWidth + x] =
                when (rotation) {
                    90 -> (height - 1 - rx) * width + ry
                    180 -> (height - 1 - ry) * width + (width - 1 - rx)
                    270 -> rx * width + (width - 1 - ry)
                    else -> ry * width + rx
                }
        }
    }
    return indices
}

/** [indices] の順に [pixels]（ARGB）の RGB を 0〜1 に正規化して、[out] に HWC の順で書き込む */
internal fun writeNormalizedRgb(
    pixels: IntArray,
    indices: IntArray,
    out: FloatArray,
) {
    var o = 0
    for (index in indices) {
        val pixel = pixels[index]
        out[o++] = (pixel shr 16 and 0xFF) / 255f
        out[o++] = (pixel shr 8 and 0xFF) / 255f
        out[o++] = (pixel and 0xFF) / 255f
    }
}

/** 画像を回して縮め、RGB を 0〜1 に正規化して [out] に書き込む */
internal fun preprocessPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    rotationDegrees: Int,
    outWidth: Int,
    outHeight: Int,
    out: FloatArray,
) = writeNormalizedRgb(pixels, sourceIndices(width, height, rotationDegrees, outWidth, outHeight), out)
