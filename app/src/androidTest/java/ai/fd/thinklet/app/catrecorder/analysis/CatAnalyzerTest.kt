package ai.fd.thinklet.app.catrecorder.analysis

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatAnalyzerTest {
    @Test
    fun detect_returnsEmptyList_whenNoObjectIsPresent() {
        // Contextの取得
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        // CatAnalyzerのインスタンスを作成
        // onObjectsDetectedコールバックは、detectメソッドを直接呼び出すこのテストでは不要
        val catAnalyzer = CatAnalyzer(context, onObjectsDetected = { _, _ -> })

        // 640x640の黒いBitmapを作成
        val testBitmap = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)

        // 物体検出を実行
        val results = catAnalyzer.detect(testBitmap, 0)

        // 猫がいないので、検出結果が0件であることを確認
        assertEquals(0, results.size)
    }

    @Test
    fun detect_returnsEmptyList_whenCalledRepeatedlyWithRotation() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val catAnalyzer = CatAnalyzer(context, onObjectsDetected = { _, _ -> })
        val testBitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)

        // 前処理と出力のバッファを使い回しても、続けて推論できること
        repeat(3) {
            assertEquals(0, catAnalyzer.detect(testBitmap, 90).size)
        }
        catAnalyzer.close()
    }
}
