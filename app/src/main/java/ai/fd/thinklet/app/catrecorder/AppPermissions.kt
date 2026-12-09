package ai.fd.thinklet.app.catrecorder

import android.Manifest
import android.os.Build

/**
 * アプリが要求するパーミッション。
 * マイクは任意とし、拒否された場合は音声なしで録画する。
 *
 * Android 9 以前は録画の保存に外部ストレージへの書き込みが必要。Android 8 では同じグループでも
 * 要求した権限しか付与されず、WRITE だけでは書き込み可能な状態でマウントされないため READ も要求する。
 */
object AppPermissions {
    private val optionalPermissions = listOf(Manifest.permission.RECORD_AUDIO)

    fun requiredPermissions(sdkInt: Int): List<String> =
        if (sdkInt >= Build.VERSION_CODES.Q) {
            listOf(Manifest.permission.CAMERA)
        } else {
            listOf(
                Manifest.permission.CAMERA,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.READ_EXTERNAL_STORAGE,
            )
        }

    fun permissionsToRequest(sdkInt: Int): List<String> = requiredPermissions(sdkInt) + optionalPermissions

    fun canStart(
        sdkInt: Int,
        isGranted: (String) -> Boolean,
    ): Boolean = requiredPermissions(sdkInt).all(isGranted)
}
