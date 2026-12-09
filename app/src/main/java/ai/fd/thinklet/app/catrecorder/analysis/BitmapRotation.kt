package ai.fd.thinklet.app.catrecorder.analysis

import android.graphics.Bitmap
import android.graphics.Matrix

/** 時計回りに [degrees] 度回した画像。0 度のときは同じインスタンスを返す */
fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees == 0) return this
    val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
