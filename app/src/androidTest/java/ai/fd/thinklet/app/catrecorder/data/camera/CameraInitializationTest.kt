package ai.fd.thinklet.app.catrecorder.data.camera

import ai.fd.thinklet.app.catrecorder.AppPermissions
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CameraInitializationTest {
    @get:Rule
    val permissions: GrantPermissionRule =
        GrantPermissionRule.grant(*AppPermissions.permissionsToRequest(Build.VERSION.SDK_INT).toTypedArray())

    private val context: Context = ApplicationProvider.getApplicationContext()

    // ほかのテストが初期化した CameraX が残っていると初期化の時間を測れないので、止めてから始める
    @Before
    @After
    fun shutdownCameraX() {
        ProcessCameraProvider.shutdown().get(SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    @Test
    fun initialization_finishesWithoutRetrying() {
        val startedAt = SystemClock.elapsedRealtime()

        ProcessCameraProvider.getInstance(context).get(RETRY_PERIOD_MILLIS, TimeUnit.MILLISECONDS)

        // THINKLET は前面カメラがあると申告するが、実際には背面の 1 台しか無い。
        // CameraX が前面カメラを探すと、見つかるまで約 6 秒リトライしてから初期化を終える
        val elapsedMillis = SystemClock.elapsedRealtime() - startedAt
        assertTrue("CameraX took ${elapsedMillis}ms to initialize", elapsedMillis < MAX_INITIALIZATION_MILLIS)
    }

    @Test
    fun initialization_exposesOnlyBackCameras() {
        val cameraProvider = ProcessCameraProvider.getInstance(context).get(RETRY_PERIOD_MILLIS, TimeUnit.MILLISECONDS)

        val lensFacings = cameraProvider.availableCameraInfos.map { it.lensFacing }.toSet()

        assertEquals(setOf(CameraSelector.LENS_FACING_BACK), lensFacings)
    }

    private companion object {
        const val SHUTDOWN_TIMEOUT_SECONDS = 10L

        /** CameraX が初期化のリトライを諦めるまでの時間（約 6 秒）より長く待つ */
        const val RETRY_PERIOD_MILLIS = 15_000L

        /** リトライが無ければ 1 秒もかからない。リトライがあれば 6 秒かかる */
        const val MAX_INITIALIZATION_MILLIS = 3_000L
    }
}
