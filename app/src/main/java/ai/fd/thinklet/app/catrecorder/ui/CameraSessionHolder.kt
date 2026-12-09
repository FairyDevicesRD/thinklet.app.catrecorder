package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.data.camera.CameraSession
import android.app.Application
import androidx.lifecycle.AndroidViewModel

/**
 * [CameraSession] を画面回転をまたいで保持するためのホルダー。
 * CameraXに依存する資源をここに閉じ込め、[CameraViewModel] をAndroid非依存に保つ。
 */
class CameraSessionHolder(
    application: Application,
) : AndroidViewModel(application) {
    val session = CameraSession(application).also { addCloseable(it) }
}
