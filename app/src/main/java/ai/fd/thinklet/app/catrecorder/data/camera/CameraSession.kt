package ai.fd.thinklet.app.catrecorder.data.camera

import ai.fd.thinklet.app.catrecorder.analysis.CatAnalyzer
import ai.fd.thinklet.app.catrecorder.data.recording.FrameClock
import ai.fd.thinklet.app.catrecorder.data.recording.PrerollVideoRecorder
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import ai.fd.thinklet.app.catrecorder.domain.RecordingPolicy
import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.util.Log
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CameraXのユースケースと物体検出器をまとめて保持する。
 * 画面回転をまたいで録画を継続できるよう、ViewModelと同じ寿命で管理する。
 */
class CameraSession(
    context: Context,
    recordingPolicy: RecordingPolicy = RecordingPolicy(),
) : AutoCloseable {
    private val appContext = context.applicationContext

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    @Volatile
    private var detectionListener: ((List<DetectionResult>, Bitmap) -> Unit)? = null

    @Volatile
    private var brightnessListener: ((Double, Long) -> Unit)? = null

    /** [bind] で得たもの。[close] でユースケースを外すのに使う */
    private var cameraProvider: ProcessCameraProvider? = null

    private val catAnalyzer =
        CatAnalyzer(
            context = appContext,
            onObjectsDetected = { detections, image ->
                detectionListener?.invoke(detections, image)
            },
            onSceneBrightnessMeasured = { luma, timestampMillis ->
                brightnessListener?.invoke(luma, timestampMillis)
            },
        )

    private val imageAnalysis: ImageAnalysis =
        ImageAnalysis
            .Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            // 推論には RGB が要るので、YUV から Bitmap への変換を毎フレーム行わずに済むようにする
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()

    /** 録画前の映像（プリロール）も残せるよう、カメラの映像を常時エンコードする */
    val videoRecorder = PrerollVideoRecorder(appContext, prerollMillis = recordingPolicy.prerollMillis)

    /**
     * カメラの映像をエンコーダに直接書き込むためのプレビュー。画面には表示しない。
     * CameraX が同時に使える組み合わせに収めるため、画面のプレビューは使わず、推論に使った画像を画面に出す。
     */
    private val encoderPreview: Preview =
        Preview
            .Builder()
            .setResolutionSelector(
                ResolutionSelector
                    .Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    // エンコーダの入力サーフェスは VIDEO_SIZE で作るため、ほかの大きさには落とさない
                    .setResolutionStrategy(
                        ResolutionStrategy(PrerollVideoRecorder.VIDEO_SIZE, ResolutionStrategy.FALLBACK_RULE_NONE),
                    ).build(),
            ).setTargetFrameRate(Range(PrerollVideoRecorder.FRAME_RATE, PrerollVideoRecorder.FRAME_RATE))
            .build()
            .apply { surfaceProvider = videoRecorder.surfaceProvider }

    /** 画面が表示されている間だけマイクを使う */
    private val audioLifecycleObserver =
        object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = videoRecorder.startAudio()

            override fun onStop(owner: LifecycleOwner) = videoRecorder.stopAudio()
        }

    /**
     * カメラのバインドはメインスレッドで行う必要があるため、メインスレッドから呼び出すこと。
     */
    suspend fun bind(lifecycleOwner: LifecycleOwner) {
        val cameraProvider = ProcessCameraProvider.awaitInstance(appContext).also { this.cameraProvider = it }
        try {
            // フレームの時刻から基準を見分けられないときのために、カメラが宣言する基準を伝えておく
            videoRecorder.declaredFrameClock = frameClockOf(cameraProvider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA))
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                UseCaseGroup
                    .Builder()
                    .addUseCase(encoderPreview)
                    .addUseCase(imageAnalysis)
                    .build(),
            )
            lifecycleOwner.lifecycle.addObserver(audioLifecycleObserver)
        } catch (exc: Exception) {
            Log.e(TAG, "Use case binding failed", exc)
        }
    }

    /**
     * 画面から外れる。マイクと解析の通知を止め、画面の寿命に合わせたマイクの制御も外す。
     * また [bind] すればマイクも戻る
     */
    fun unbind(lifecycleOwner: LifecycleOwner) {
        lifecycleOwner.lifecycle.removeObserver(audioLifecycleObserver)
        videoRecorder.stopAudio()
        // 解析中のフレームの結果が、外れた画面に届いて録画を始めないようにする。カメラの画面に戻れば startAnalysis で戻る
        imageAnalysis.clearAnalyzer()
        detectionListener = null
        brightnessListener = null
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun frameClockOf(cameraInfo: CameraInfo): FrameClock =
        FrameClock.fromTimestampSource(
            Camera2CameraInfo.from(cameraInfo).getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE),
        )

    fun startAnalysis(
        onObjectsDetected: (List<DetectionResult>, Bitmap) -> Unit,
        onSceneBrightnessMeasured: (Double, Long) -> Unit,
    ) {
        detectionListener = onObjectsDetected
        brightnessListener = onSceneBrightnessMeasured
        imageAnalysis.setAnalyzer(executor, catAnalyzer)
    }

    /** 映像が暗い間は、猫の検出とプリロールのエンコードを止める。明るさの測定は続ける */
    fun setDormant(isDormant: Boolean) {
        catAnalyzer.isDetectionPaused = isDormant
        videoRecorder.isEncodingPaused = isDormant
    }

    /**
     * カメラのユースケースを外してから資源を解放する。カメラが書き込み中のエンコーダを解放しないため。
     * ユースケースを外す操作はメインスレッドで行う必要があるため、メインスレッドから呼び出すこと。
     */
    override fun close() {
        cameraProvider?.unbind(encoderPreview, imageAnalysis)
        imageAnalysis.clearAnalyzer()
        detectionListener = null
        brightnessListener = null
        // 実行中・待機中の推論が終わってから推論のモデルを解放する
        executor.execute { catAnalyzer.close() }
        executor.shutdown()
        videoRecorder.close()
    }

    private companion object {
        const val TAG = "CameraSession"
    }
}
