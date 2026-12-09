package ai.fd.thinklet.app.catrecorder

import android.Manifest
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionsTest {
    private fun grantedOnly(vararg permissions: String): (String) -> Boolean = { it in permissions }

    @Test
    fun permissionsToRequest_includesMicrophoneAsOptional() {
        assertEquals(
            listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO),
            AppPermissions.permissionsToRequest(Build.VERSION_CODES.Q),
        )
    }

    @Test
    fun permissionsToRequest_includesStorage_onLegacyDevices() {
        assertEquals(
            listOf(
                Manifest.permission.CAMERA,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.RECORD_AUDIO,
            ),
            AppPermissions.permissionsToRequest(Build.VERSION_CODES.P),
        )
    }

    @Test
    fun canStart_withoutMicrophone_whenCameraIsGranted() {
        assertTrue(AppPermissions.canStart(Build.VERSION_CODES.Q, grantedOnly(Manifest.permission.CAMERA)))
    }

    @Test
    fun cannotStart_whenCameraIsDenied() {
        assertFalse(AppPermissions.canStart(Build.VERSION_CODES.Q, grantedOnly(Manifest.permission.RECORD_AUDIO)))
    }

    @Test
    fun cannotStart_onLegacyDevices_whenStorageIsDenied() {
        assertFalse(AppPermissions.canStart(Build.VERSION_CODES.P, grantedOnly(Manifest.permission.CAMERA)))
    }

    /** Android 8 では同じグループでも要求した権限しか付与されず、WRITE だけでは外部ストレージに書き込めない */
    @Test
    fun cannotStart_onLegacyDevices_whenOnlyWriteStorageIsGranted() {
        assertFalse(
            AppPermissions.canStart(
                Build.VERSION_CODES.P,
                grantedOnly(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE),
            ),
        )
    }

    @Test
    fun canStart_onLegacyDevices_whenCameraAndStorageAreGranted() {
        assertTrue(
            AppPermissions.canStart(
                Build.VERSION_CODES.P,
                grantedOnly(
                    Manifest.permission.CAMERA,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ),
            ),
        )
    }
}
