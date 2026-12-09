package ai.fd.thinklet.app.catrecorder.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraContentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var stopRequests = 0

    private fun setContent(uiState: CameraUiState) {
        composeTestRule.setContent {
            CameraContent(
                uiState = uiState,
                onStopRecording = { stopRequests++ },
            )
        }
    }

    @Test
    fun detectionPreview_isShown() {
        setContent(CameraUiState())

        composeTestRule.onNodeWithTag(DETECTION_PREVIEW_TAG).assertIsDisplayed()
    }

    @Test
    fun stopButton_isNotShown_whileIdle() {
        setContent(CameraUiState())

        composeTestRule.onNodeWithText("Stop").assertDoesNotExist()
    }

    @Test
    fun stopButton_isShownAndWorks_whileRecording() {
        setContent(CameraUiState(recordingState = RecordingState.Recording))

        composeTestRule.onNodeWithText("Stop").performClick()

        assertEquals(1, stopRequests)
    }

    @Test
    fun pausedMessage_isShown_whileDormant() {
        setContent(CameraUiState(isDormant = true))

        composeTestRule.onNodeWithText("Paused: too dark").assertIsDisplayed()
    }
}
