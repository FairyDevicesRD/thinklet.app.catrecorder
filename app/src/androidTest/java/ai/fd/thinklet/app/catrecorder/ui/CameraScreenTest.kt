package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.AppPermissions
import ai.fd.thinklet.app.catrecorder.MainActivity
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraScreenTest {
    private val composeTestRule = createAndroidComposeRule<MainActivity>()

    // 権限の確認ダイアログを出さずにカメラ画面を開くため、Activity を起動する前に権限を付与する
    @get:Rule
    val rules: TestRule =
        RuleChain
            .outerRule(GrantPermissionRule.grant(*AppPermissions.permissionsToRequest(Build.VERSION.SDK_INT).toTypedArray()))
            .around(composeTestRule)

    @Test
    fun cameraPreview_isDisplayed() {
        composeTestRule.onNodeWithTag(DETECTION_PREVIEW_TAG).assertIsDisplayed()
    }

    @Test
    fun rotation_keepsCameraSessionAndViewModel() {
        val activityBefore = composeTestRule.activity
        val holderBefore = ViewModelProvider(activityBefore)[CameraSessionHolder::class.java]
        val viewModelBefore = ViewModelProvider(activityBefore)[CameraViewModel::class.java]

        rotateTo(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, Configuration.ORIENTATION_LANDSCAPE)
        rotateTo(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, Configuration.ORIENTATION_PORTRAIT)

        val activityAfter = composeTestRule.activity
        assertNotSame(activityBefore, activityAfter)
        assertSame(holderBefore, ViewModelProvider(activityAfter)[CameraSessionHolder::class.java])
        assertSame(viewModelBefore, ViewModelProvider(activityAfter)[CameraViewModel::class.java])
        composeTestRule.onNodeWithTag(DETECTION_PREVIEW_TAG).assertIsDisplayed()
    }

    /**
     * 向きの変更は非同期に Activity を作り直すため、指定した向きの Activity が再開するまで待つ。
     * 既にその向きなら作り直されないので、そのときは同じ Activity のままでよい
     */
    private fun rotateTo(
        requestedOrientation: Int,
        expectedOrientation: Int,
    ) {
        val before = composeTestRule.activity
        val needsRecreation = before.resources.configuration.orientation != expectedOrientation
        composeTestRule.runOnUiThread { before.requestedOrientation = requestedOrientation }
        composeTestRule.waitUntil(ROTATION_TIMEOUT_MILLIS) {
            val resumed = resumedActivity() ?: return@waitUntil false
            resumed.resources.configuration.orientation == expectedOrientation && (!needsRecreation || resumed !== before)
        }
    }

    private fun resumedActivity(): Activity? {
        var activity: Activity? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).singleOrNull()
        }
        return activity
    }

    private companion object {
        const val ROTATION_TIMEOUT_MILLIS = 10_000L
    }
}
