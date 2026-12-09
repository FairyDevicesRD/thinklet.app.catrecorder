package ai.fd.thinklet.app.catrecorder.data.camera

import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraXConfig

/**
 * 背面カメラだけを使う CameraX の設定。
 *
 * THINKLET は前面カメラがあると申告する（android.hardware.camera.front）が、実際には背面の 1 台しか無い。
 * 既定の設定では CameraX が前面カメラを探し、見つかるまで約 6 秒リトライしてから初期化を終えるので、
 * 使うカメラを背面に絞って、前面カメラを探させない。
 */
fun backCameraOnlyConfig(): CameraXConfig =
    CameraXConfig.Builder
        .fromConfig(Camera2Config.defaultConfig())
        .setAvailableCamerasLimiter(CameraSelector.DEFAULT_BACK_CAMERA)
        .build()
