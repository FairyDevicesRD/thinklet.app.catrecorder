package ai.fd.thinklet.app.catrecorder.data.recording

import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import java.util.concurrent.Executor

/**
 * エンコーダの入力サーフェス（[encoderSurface]）を、CameraX のプレビューの出力先としてカメラに直接つなぐ。
 *
 * CameraX の `Recorder` は録画中しか映像を流さないため、録画前の映像（プリロール）を得るためにプレビューのユースケースを使う。
 * OpenGL を通さないので、GPU で推論している間も描画を待たされない。中央の切り抜きと縮小はカメラ側で行うため、
 * プレビューの出力の大きさを [encoderSize] に指定すること。
 * サーフェスのプロデューサーは 1 つだけなので、ほかに [encoderSurface] へ描くもの（OpenGL など）をつないではいけない。
 */
class EncoderSurfaceProvider(
    private val encoderSurface: Surface,
    private val encoderSize: Size,
    private val executor: Executor,
    /** カメラにサーフェスを渡すたびに [executor] のスレッドで呼ぶ */
    private val onConnected: () -> Unit = {},
) : Preview.SurfaceProvider {
    /** 映像を正しい向きで再生するための回転角。録画ファイルの向きの指定に使う */
    @Volatile
    var rotationDegrees: Int = 0
        private set

    /** [executor] のスレッドだけで触る */
    private val usage = SurfaceUsage()

    override fun onSurfaceRequested(request: SurfaceRequest) {
        // SurfaceRequest は要求された大きさのサーフェスで応える必要があるため、エンコーダと違う大きさなら断る
        if (request.resolution != encoderSize) {
            Log.e(TAG, "Camera output ${request.resolution} differs from the encoder size $encoderSize")
            request.willNotProvideSurface()
            return
        }
        request.setTransformationInfoListener(executor) { rotationDegrees = it.rotationDegrees }
        // 使用終了の通知より先に数えるため、同じ executor に順に積む
        executor.execute {
            usage.onProvided()
            onConnected()
        }
        // サーフェスはエンコーダのものなので、カメラが使い終わっても解放しない。使い終えたことだけ記録する
        request.provideSurface(encoderSurface, executor) { usage.onReleased() }
    }

    /** カメラがサーフェスを使い終えてから、[executor] のスレッドで [release] を呼ぶ。エンコーダの解放に使う */
    fun releaseWhenUnused(release: () -> Unit) {
        executor.execute { usage.releaseWhenUnused(release) }
    }

    private companion object {
        const val TAG = "EncoderSurfaceProvider"
    }
}
