package ai.fd.thinklet.app.catrecorder.analysis

import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import android.content.Context
import android.graphics.Bitmap
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.Environment
import java.util.concurrent.Executors

/** 推論に使うスレッド数。録画のエンコードなどのために 1 コア残す */
internal fun inferenceThreadCount(availableProcessors: Int): Int = (availableProcessors - 1).coerceIn(1, MAX_INFERENCE_THREADS)

private const val MAX_INFERENCE_THREADS = 4

/** 検出 1 件あたりの出力の要素数（[xmin, ymin, xmax, ymax, score, classId]） */
private const val ELEMENTS_PER_DETECTION = 6

/** モデルが検出する物体の名前（COCO の 80 クラス） */
internal val cocoLabels =
    listOf(
        "person",
        "bicycle",
        "car",
        "motorcycle",
        "airplane",
        "bus",
        "train",
        "truck",
        "boat",
        "traffic light",
        "fire hydrant",
        "stop sign",
        "parking meter",
        "bench",
        "bird",
        "cat",
        "dog",
        "horse",
        "sheep",
        "cow",
        "elephant",
        "bear",
        "zebra",
        "giraffe",
        "backpack",
        "umbrella",
        "handbag",
        "tie",
        "suitcase",
        "frisbee",
        "skis",
        "snowboard",
        "sports ball",
        "kite",
        "baseball bat",
        "baseball glove",
        "skateboard",
        "surfboard",
        "tennis racket",
        "bottle",
        "wine glass",
        "cup",
        "fork",
        "knife",
        "spoon",
        "bowl",
        "banana",
        "apple",
        "sandwich",
        "orange",
        "broccoli",
        "carrot",
        "hot dog",
        "pizza",
        "donut",
        "cake",
        "chair",
        "couch",
        "potted plant",
        "bed",
        "dining table",
        "toilet",
        "tv",
        "laptop",
        "mouse",
        "remote",
        "keyboard",
        "cell phone",
        "microwave",
        "oven",
        "toaster",
        "sink",
        "refrigerator",
        "book",
        "clock",
        "vase",
        "scissors",
        "teddy bear",
        "hair drier",
        "toothbrush",
    )

/** モデルの出力から、スコアが [scoreThreshold] 以上で名前の分かる検出を取り出す */
internal fun parseDetections(
    output: FloatArray,
    labels: List<String>,
    scoreThreshold: Float,
): List<DetectionResult> {
    val results = mutableListOf<DetectionResult>()
    for (offset in 0..output.size - ELEMENTS_PER_DETECTION step ELEMENTS_PER_DETECTION) {
        val score = output[offset + 4]
        val classId = output[offset + 5].toInt()
        if (score >= scoreThreshold && classId in labels.indices) {
            results.add(
                DetectionResult(
                    boundingBox = BoundingBox(output[offset], output[offset + 1], output[offset + 2], output[offset + 3]),
                    label = labels[classId],
                    score = score,
                ),
            )
        }
    }
    return results
}

/**
 * カメラの映像から物体を検出する。
 * すぐ使える CPU で検出を始め、GPU が使える端末では裏で GPU の準備（十数秒かかる）をして、終わったら切り替える。
 */
class CatAnalyzer(
    context: Context,
    /** 検出結果と、検出に使った画像（回転済み）を渡す。画像は呼び出し側に渡したら書き換えない */
    private val onObjectsDetected: (List<DetectionResult>, Bitmap) -> Unit,
    private val scoreThreshold: Float = 0.25f,
    /** フレームごとに映像の平均輝度（0〜255）とその撮影時刻（ミリ秒）を渡す。休止中も呼ぶ */
    private val onSceneBrightnessMeasured: (Double, Long) -> Unit = { _, _ -> },
) : ImageAnalysis.Analyzer,
    AutoCloseable {
    /** 映像が暗いときは推論を止めて、電池の消費と誤検知を抑える。明るさの測定は続ける */
    @Volatile
    var isDetectionPaused: Boolean = false

    private val environment = Environment.create()
    private val engine: SwitchableEngine

    /** GPU の準備と、その後の [environment] の解放を行う */
    private val gpuInitializer =
        Executors.newSingleThreadExecutor { runnable ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                runnable.run()
            }, "CatAnalyzer-GPU")
        }

    internal val inputWidth: Int
    internal val inputHeight: Int

    /** 前処理の作業領域。カメラの画像の大きさと回転角は変わらないので使い回す */
    private var pixels = IntArray(0)
    private var indicesKey: Triple<Int, Int, Int>? = null
    private var indices = IntArray(0)
    private val input: FloatArray

    init {
        val appContext = context.applicationContext
        val cpuThreads = inferenceThreadCount(Runtime.getRuntime().availableProcessors())
        val cpu = timed(InferenceBackend.CPU) { LiteRtEngine.create(appContext, environment, MODEL_PATH, InferenceBackend.CPU, cpuThreads) }
        inputHeight = cpu.inputShape[1]
        inputWidth = cpu.inputShape[2]
        input = FloatArray(inputWidth * inputHeight * 3)
        engine = SwitchableEngine(cpu)

        upgradeBackend(Accelerator.GPU in environment.getAvailableAccelerators())?.let { backend ->
            gpuInitializer.execute {
                try {
                    engine.offer(timed(backend) { LiteRtEngine.create(appContext, environment, MODEL_PATH, backend, cpuThreads) })
                } catch (e: Exception) {
                    Log.w(TAG, "init: $backend is unavailable, keep using ${InferenceBackend.CPU}", e)
                }
            }
        }
    }

    private fun <T> timed(
        backend: InferenceBackend,
        block: () -> T,
    ): T {
        val startedAt = SystemClock.elapsedRealtime()
        return block().also { Log.i(TAG, "init: backend=$backend, took=${SystemClock.elapsedRealtime() - startedAt}ms") }
    }

    override fun analyze(imageProxy: ImageProxy) {
        imageProxy.use {
            // ImageAnalysis の出力を RGBA_8888 にしているので、プレーンは 1 枚で、輝度（Y）のプレーンは無い
            val rgbaPlane = it.planes[0]
            val luma = LumaMeter.averageLuma(rgbaPlane.buffer, it.width, it.height, rgbaPlane.rowStride, rgbaPlane.pixelStride)
            onSceneBrightnessMeasured(luma, it.imageInfo.timestamp / 1_000_000)
            if (isDetectionPaused) return

            val startedAt = SystemClock.elapsedRealtimeNanos()
            val bitmap = it.toBitmap()
            val rotation = it.imageInfo.rotationDegrees
            val results = detect(bitmap, rotation)
            val image = bitmap.rotate(rotation)
            Log.d(TAG, "analyze: total=${(SystemClock.elapsedRealtimeNanos() - startedAt) / 1_000_000}ms")
            onObjectsDetected(results, image)
        }
    }

    /**
     * [bitmap] を時計回りに [rotation] 度回した画像から物体を検出する。
     * 前処理や推論のバッファを使い回すため、同じスレッドから呼び出すこと。
     */
    fun detect(
        bitmap: Bitmap,
        rotation: Int,
    ): List<DetectionResult> {
        val startedAt = SystemClock.elapsedRealtimeNanos()
        preprocess(bitmap, rotation)
        val preprocessedAt = SystemClock.elapsedRealtimeNanos()

        val output = engine.run(input)
        val inferredAt = SystemClock.elapsedRealtimeNanos()

        val results = parseDetections(output, cocoLabels, scoreThreshold)
        val finishedAt = SystemClock.elapsedRealtimeNanos()
        Log.d(
            TAG,
            "detect: backend=${engine.name}, " +
                "preprocess=${(preprocessedAt - startedAt) / 1_000_000}ms, " +
                "inference=${(inferredAt - preprocessedAt) / 1_000_000}ms, " +
                "postprocess=${(finishedAt - inferredAt) / 1_000_000}ms",
        )
        return results
    }

    private fun preprocess(
        bitmap: Bitmap,
        rotation: Int,
    ) {
        val width = bitmap.width
        val height = bitmap.height
        if (pixels.size != width * height) pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val key = Triple(width, height, rotation)
        if (indicesKey != key) {
            indices = sourceIndices(width, height, rotation, inputWidth, inputHeight)
            indicesKey = key
        }
        writeNormalizedRgb(pixels, indices, input)
    }

    override fun close() {
        engine.close()
        // GPU の準備中なら、終わってから解放する
        gpuInitializer.execute { environment.close() }
        gpuInitializer.shutdown()
    }

    private companion object {
        const val TAG = "CatAnalyzer"
        const val MODEL_PATH = "yolo26n_float16.tflite"
    }
}
