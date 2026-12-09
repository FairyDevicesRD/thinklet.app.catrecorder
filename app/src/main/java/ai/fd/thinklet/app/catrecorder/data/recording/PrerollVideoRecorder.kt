package ai.fd.thinklet.app.catrecorder.data.recording

import ai.fd.thinklet.app.catrecorder.data.RecordingResult
import ai.fd.thinklet.app.catrecorder.data.VideoRecorder
import ai.fd.thinklet.app.catrecorder.domain.RecordingPolicy
import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.util.Size
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * 映像・音声を常時エンコードし、録画開始時に直近 [prerollMillis] ミリ秒ぶん（プリロール）を含めて録画する。
 *
 * 映像は [surfaceProvider] を CameraX のプレビューの出力先として使い、カメラからエンコーダに直接書き込ませる。
 * エンコード結果の振り分けは専用のスレッドで行う。録画ファイルへの書き出しは、エンコーダの出力の取り出しを
 * 止めないよう（止まると入力のフレームが落ちる）、さらに別のスレッドで行う。
 */
class PrerollVideoRecorder(
    context: Context,
    prerollMillis: Long = RecordingPolicy.DEFAULT_PREROLL_MILLIS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : VideoRecorder,
    AutoCloseable {
    private val appContext = context.applicationContext
    private val thread = HandlerThread("PrerollVideoRecorder").apply { start() }
    private val handler = Handler(thread.looper)
    private val writerThread = HandlerThread("RecordingWriter").apply { start() }
    private val writerHandler = Handler(writerThread.looper)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val prerollRecorder = PrerollRecorder(prerollUs = prerollMillis * 1_000)
    private val videoEncoder = VideoEncoder(VIDEO_SIZE.width, VIDEO_SIZE.height, FRAME_RATE, handler, prerollRecorder::onSample)
    private val audioEncoder = AudioEncoder(appContext) { sample -> handler.post { prerollRecorder.onSample(sample) } }
    val surfaceProvider =
        EncoderSurfaceProvider(
            encoderSurface = videoEncoder.inputSurface,
            encoderSize = VIDEO_SIZE,
            executor = { handler.post(it) },
            onConnected = videoEncoder::onCameraConnected,
        )

    /** カメラが宣言するフレーム時刻の基準。届いた時刻から基準を見分けられないときに使う。カメラにつなぐ前に設定すること */
    var declaredFrameClock: FrameClock
        get() = videoEncoder.declaredFrameClock
        set(value) {
            videoEncoder.declaredFrameClock = value
        }

    /** 映像が暗いときはエンコードを止めて、負荷を抑える */
    var isEncodingPaused: Boolean
        get() = videoEncoder.isSuspended
        set(value) {
            videoEncoder.isSuspended = value
        }

    private var activeRecording: ActiveRecording? = null

    private class ActiveRecording(
        val file: MediaStoreVideoFile,
        val sink: MuxerSink,
        val onFinalized: (RecordingResult) -> Unit,
    )

    /** 画面が表示されている間だけマイクを使う。画面の表示に合わせて呼ぶこと */
    fun startAudio() {
        handler.post { audioEncoder.start() }
    }

    fun stopAudio() {
        handler.post { audioEncoder.stop() }
    }

    override suspend fun start(onFinalized: (RecordingResult) -> Unit) {
        val file =
            try {
                withContext(ioDispatcher) { MediaStoreVideoFile.create(appContext, System.currentTimeMillis()) }
            } catch (e: IOException) {
                Log.e(TAG, "Failed to create a video file", e)
                onFinalized(RecordingResult.Failure(ERROR_OUTPUT))
                return
            }
        handler.post { startWriting(file, onFinalized) }
    }

    override fun stop() {
        handler.post { finishWriting() }
    }

    /**
     * 破棄時は録画中のファイルを書き終えてから、エンコーダを止める。
     * 映像のエンコーダは、カメラが入力サーフェスを使い終えてから解放する。先にカメラのユースケースを外しておくこと
     */
    override fun close() {
        stop()
        handler.post { audioEncoder.stop() }
        // 録画中のファイルを書き終える処理は、stop() で handler から writerHandler に積まれるため、その後に止める
        handler.post { writerThread.quitSafely() }
        surfaceProvider.releaseWhenUnused {
            videoEncoder.release()
            thread.quitSafely()
        }
    }

    private fun startWriting(
        file: MediaStoreVideoFile,
        onFinalized: (RecordingResult) -> Unit,
    ) {
        val videoFormat = videoEncoder.outputFormat
        if (videoFormat == null) {
            Log.e(TAG, "Video encoder has not produced any frame yet")
            file.delete()
            notify(onFinalized, RecordingResult.Failure(ERROR_NO_VIDEO))
            return
        }
        val sink =
            try {
                MuxerSink(file.descriptor.fileDescriptor, videoFormat, audioEncoder.outputFormat, surfaceProvider.rotationDegrees)
            } catch (e: Exception) {
                // MediaMuxer はファイルを開けないと IOException、トラックを追加できないと IllegalStateException などを投げる
                Log.e(TAG, "Failed to start writing the video file", e)
                file.delete()
                notify(onFinalized, RecordingResult.Failure(ERROR_OUTPUT))
                return
            }
        // プリロールはまとめて書き出すため、書き出しを待たずにエンコーダの出力の取り出しに戻る
        prerollRecorder.start(AsyncSampleSink(sink) { writerHandler.post(it) })
        activeRecording = ActiveRecording(file, sink, onFinalized)
    }

    private fun finishWriting() {
        val recording = activeRecording ?: return
        activeRecording = null
        prerollRecorder.stop()
        // 書き出し先に積んだサンプルを書き終えてから、ファイルを閉じる
        writerHandler.post { finishFile(recording) }
    }

    private fun finishFile(recording: ActiveRecording) {
        val hasSamples = recording.sink.firstPresentationTimeUs != null
        val result =
            if (recording.sink.finish() && hasSamples) {
                recording.file.publish()
                Log.d(TAG, "Video capture succeeded: ${recording.file.uri}")
                RecordingResult.Success(recording.file.uri.toString())
            } else {
                recording.file.delete()
                RecordingResult.Failure(ERROR_NO_VIDEO)
            }
        notify(recording.onFinalized, result)
    }

    private fun notify(
        onFinalized: (RecordingResult) -> Unit,
        result: RecordingResult,
    ) {
        mainHandler.post { onFinalized(result) }
    }

    companion object {
        private const val TAG = "PrerollVideoRecorder"

        /** HD（720p） */
        val VIDEO_SIZE = Size(1280, 720)

        const val FRAME_RATE = 30

        const val ERROR_OUTPUT = 1
        const val ERROR_NO_VIDEO = 2
    }
}
