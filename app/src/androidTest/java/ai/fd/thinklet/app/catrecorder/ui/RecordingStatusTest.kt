package ai.fd.thinklet.app.catrecorder.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordingStatusTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /** 偽の時計。録画開始から [elapsedMillis] 経ったことにする */
    private var elapsedMillis = 0L

    private fun setRecordingStatus(
        recordingState: RecordingState,
        onStopRecording: () -> Unit = {},
    ) {
        composeTestRule.setContent {
            RecordingStatus(
                recordingState = recordingState,
                startedAtMillis = if (recordingState == RecordingState.Idle) null else STARTED_AT_MILLIS,
                maxDurationMillis = MAX_DURATION_MILLIS,
                onStopRecording = onStopRecording,
                clock = { STARTED_AT_MILLIS + elapsedMillis },
            )
        }
    }

    @Test
    fun showsNothing_whenIdle() {
        setRecordingStatus(RecordingState.Idle)

        composeTestRule.onNodeWithText("REC", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Stop").assertDoesNotExist()
    }

    @Test
    fun showsStopButton_whileRecording() {
        setRecordingStatus(RecordingState.Recording)

        composeTestRule.onNodeWithText("Stop").assertIsDisplayed()
    }

    @Test
    fun clickingStopButton_requestsToStopRecording() {
        var stopRequests = 0
        setRecordingStatus(RecordingState.Recording, onStopRecording = { stopRequests++ })

        composeTestRule.onNodeWithText("Stop").performClick()

        assertEquals(1, stopRequests)
    }

    @Test
    fun showsElapsedAndMaxDuration_whileRecording() {
        elapsedMillis = 12_000L

        setRecordingStatus(RecordingState.Recording)

        composeTestRule.onNodeWithText("● REC 00:12 / 01:00").assertIsDisplayed()
    }

    @Test
    fun elapsedTime_advancesEverySecond() {
        setRecordingStatus(RecordingState.Recording)
        composeTestRule.onNodeWithText("● REC 00:00 / 01:00").assertIsDisplayed()

        elapsedMillis = 1_000L
        composeTestRule.mainClock.advanceTimeBy(1_000L)

        composeTestRule.onNodeWithText("● REC 00:01 / 01:00").assertIsDisplayed()
    }

    @Test
    fun showsZeroElapsed_untilStartTimeIsKnown() {
        composeTestRule.setContent {
            RecordingStatus(
                recordingState = RecordingState.Recording,
                startedAtMillis = null,
                maxDurationMillis = MAX_DURATION_MILLIS,
                onStopRecording = {},
            )
        }

        composeTestRule.onNodeWithText("● REC 00:00 / 01:00").assertIsDisplayed()
    }

    /** 録画の開始直後に配置が変わって描き直すと、実機で録画のフレームが落ちたため、配置を変えない */
    @Test
    fun layoutDoesNotChange_whenStartTimeBecomesKnown() {
        var startedAtMillis by mutableStateOf<Long?>(null)
        composeTestRule.setContent {
            RecordingStatus(
                recordingState = RecordingState.Recording,
                startedAtMillis = startedAtMillis,
                maxDurationMillis = MAX_DURATION_MILLIS,
                onStopRecording = {},
                clock = { STARTED_AT_MILLIS },
            )
        }
        val boundsBefore = composeTestRule.onNodeWithText("Stop").getUnclippedBoundsInRoot()

        startedAtMillis = STARTED_AT_MILLIS
        composeTestRule.waitForIdle()

        assertEquals(boundsBefore, composeTestRule.onNodeWithText("Stop").getUnclippedBoundsInRoot())
    }

    @Test
    fun showsSavingWithoutStopButton_whileStopping() {
        setRecordingStatus(RecordingState.Stopping)

        composeTestRule.onNodeWithText("Saving...").assertIsDisplayed()
        composeTestRule.onNodeWithText("REC", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Stop").assertDoesNotExist()
    }

    private companion object {
        const val STARTED_AT_MILLIS = 100_000L
        const val MAX_DURATION_MILLIS = 60_000L
    }
}
