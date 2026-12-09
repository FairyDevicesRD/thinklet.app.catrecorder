package ai.fd.thinklet.app.catrecorder

import ai.fd.thinklet.app.catrecorder.data.camera.backCameraOnlyConfig
import android.app.Application
import androidx.camera.core.CameraXConfig

/** CameraX が初期化のときに設定を取りにくるので、Application で渡す */
class CatRecorderApplication :
    Application(),
    CameraXConfig.Provider {
    override fun getCameraXConfig(): CameraXConfig = backCameraOnlyConfig()
}
