package ai.fd.thinklet.app.catrecorder.analysis

import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.Environment
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class LiteRtEngineTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val environment = Environment.create()

    @After
    fun tearDown() {
        environment.close()
    }

    private fun detect(
        backend: InferenceBackend,
        bitmap: Bitmap,
    ): List<DetectionResult> =
        LiteRtEngine.create(context, environment, MODEL_PATH, backend, cpuThreads = 4).use { engine ->
            val (_, height, width) = engine.inputShape
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val input = FloatArray(width * height * 3)
            preprocessPixels(pixels, bitmap.width, bitmap.height, 0, width, height, input)
            parseDetections(engine.run(input), cocoLabels, scoreThreshold = 0.25f)
        }

    @Test
    fun cpu_findsNothing_inBlackImage() {
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)

        assertEquals(emptyList<DetectionResult>(), detect(InferenceBackend.CPU, bitmap))
    }

    /**
     * 同じ画像で、GPU（＋CPU）が CPU と同じ物体を見つけることを確かめる。
     * 画像はアプリの `files/detection_sample.jpg` に置く（無ければ飛ばす）。例:
     * `adb push sample.jpg /data/local/tmp/ && adb shell chmod 644 /data/local/tmp/sample.jpg && adb shell run-as ai.fd.thinklet.app.catrecorder cp /data/local/tmp/sample.jpg files/detection_sample.jpg`
     */
    @Test
    fun gpuWithCpu_findsSameObjectsAsCpu() {
        assumeTrue(Accelerator.GPU in environment.getAvailableAccelerators())
        val file = File(context.filesDir, "detection_sample.jpg")
        assumeTrue(file.exists())
        val bitmap = BitmapFactory.decodeFile(file.path)

        val cpu = detect(InferenceBackend.CPU, bitmap)
        val gpu = detect(InferenceBackend.GPU_WITH_CPU, bitmap)
        cpu.forEach { Log.i(TAG, "CPU: $it") }
        gpu.forEach { Log.i(TAG, "GPU_WITH_CPU: $it") }

        // しきい値付近の弱い検出は精度（fp16）の差で出入りしうるので、確かな検出だけを比べる
        val strongCpu = cpu.filter { it.score >= STRONG_SCORE }
        assumeTrue(strongCpu.isNotEmpty())
        strongCpu.forEach { expected ->
            val actual = gpu.single { it.label == expected.label && it.boundingBox.isNear(expected.boundingBox) }
            assertEquals(expected.score, actual.score, SCORE_TOLERANCE)
        }
    }

    private fun BoundingBox.isNear(other: BoundingBox): Boolean =
        abs(left - other.left) < BOX_TOLERANCE &&
            abs(top - other.top) < BOX_TOLERANCE &&
            abs(right - other.right) < BOX_TOLERANCE &&
            abs(bottom - other.bottom) < BOX_TOLERANCE

    private companion object {
        const val TAG = "LiteRtEngineTest"
        const val MODEL_PATH = "yolo26n_float16.tflite"
        const val STRONG_SCORE = 0.5f
        const val SCORE_TOLERANCE = 0.05f
        const val BOX_TOLERANCE = 0.02f
    }
}
