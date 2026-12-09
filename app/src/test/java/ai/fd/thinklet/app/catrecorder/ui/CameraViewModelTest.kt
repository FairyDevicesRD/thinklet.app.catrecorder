package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.data.RecordingResult
import ai.fd.thinklet.app.catrecorder.data.RecordingSound
import ai.fd.thinklet.app.catrecorder.data.SoundPlayer
import ai.fd.thinklet.app.catrecorder.data.VideoRecorder
import ai.fd.thinklet.app.catrecorder.domain.BoundingBox
import ai.fd.thinklet.app.catrecorder.domain.CatDetectionPolicy
import ai.fd.thinklet.app.catrecorder.domain.DarknessPolicy
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import ai.fd.thinklet.app.catrecorder.domain.RecordingPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeVideoRecorder : VideoRecorder {
        var startCount = 0
        var stopCount = 0
        private var onFinalized: ((RecordingResult) -> Unit)? = null

        /** 設定すると、完了するまで start() が終わらない（保存先の準備に時間がかかる場合） */
        var startGate: CompletableDeferred<Unit>? = null

        override suspend fun start(onFinalized: (RecordingResult) -> Unit) {
            startCount++
            this.onFinalized = onFinalized
            startGate?.await()
        }

        override fun stop() {
            stopCount++
        }

        fun finalizeWith(result: RecordingResult) {
            onFinalized?.invoke(result)
        }
    }

    private class FakeSoundPlayer : SoundPlayer {
        val played = mutableListOf<RecordingSound>()

        override fun play(sound: RecordingSound) {
            played += sound
        }
    }

    private val videoRecorder = FakeVideoRecorder()
    private val soundPlayer = FakeSoundPlayer()

    /** ViewModel が logcat に出す行（判断を実機で確かめるためのもの） */
    private val logLines = mutableListOf<String>()

    private fun createViewModel(
        recordingPolicy: RecordingPolicy = RECORDING_POLICY,
        catDetectionPolicy: CatDetectionPolicy = ONE_DETECTION,
    ) = CameraViewModel(
        videoRecorder = videoRecorder,
        soundPlayer = soundPlayer,
        recordingPolicy = recordingPolicy,
        catDetectionPolicy = catDetectionPolicy,
        darknessPolicy = DARKNESS_POLICY,
        clock = { mainDispatcherRule.testDispatcher.scheduler.currentTime },
        log = logLines::add,
    )

    private fun detection(
        label: String,
        score: Float = 0.9f,
    ) = DetectionResult(
        boundingBox = BoundingBox(0.1f, 0.1f, 0.5f, 0.5f),
        label = label,
        score = score,
    )

    @Test
    fun initialState_isIdleLivePreviewWithoutDetections() {
        val state = createViewModel().uiState.value

        assertEquals(RecordingState.Idle, state.recordingState)
        assertTrue(state.detectedObjects.isEmpty())
        assertNull(state.userMessage)
    }

    @Test
    fun onObjectsDetected_showsAnalyzedImageWithDetections() {
        val viewModel = createViewModel()
        val dog = detection("dog")
        val image = FakeImageBitmap(480, 640)

        viewModel.onObjectsDetected(listOf(dog), image)

        val state = viewModel.uiState.value
        assertEquals(listOf(dog), state.detectedObjects)
        assertSame(image, state.analyzedImage)
    }

    @Test
    fun onObjectsDetected_doesNotStartRecording_whenNoCatIsDetected() {
        val viewModel = createViewModel()

        viewModel.onObjectsDetected(listOf(detection("dog")), IMAGE)

        assertEquals(RecordingState.Idle, viewModel.uiState.value.recordingState)
        assertEquals(0, videoRecorder.startCount)
        assertEquals(emptyList<RecordingSound>(), soundPlayer.played)
    }

    @Test
    fun onObjectsDetected_startsRecordingWithSound_whenCatIsDetected() {
        val viewModel = createViewModel()

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        val state = viewModel.uiState.value
        assertEquals(RecordingState.Recording, state.recordingState)
        assertTrue(state.isRecording)
        assertEquals(1, videoRecorder.startCount)
        assertEquals(listOf(RecordingSound.Start), soundPlayer.played)
    }

    @Test
    fun initialState_hasNoRecordingStartTimeAndMaxDurationFromPolicy() {
        val state = createViewModel().uiState.value

        assertNull(state.recordingStartedAtMillis)
        assertEquals(MAX_DURATION_MILLIS, state.maxRecordingDurationMillis)
    }

    @Test
    fun recordingStartTime_isSetWhenRecordingStarts() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            advanceTimeBy(1_234)

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(1_234L, viewModel.uiState.value.recordingStartedAtMillis)
        }

    @Test
    fun recordingStartTime_isSetWhenRecorderHasStarted_alongsideMaxDurationTimer() =
        runTest(mainDispatcherRule.testDispatcher) {
            // 経過時間が最大録画時間に達したときに録画が止まるよう、最大録画時間のタイマーと同じ時点から数える
            val startGate = CompletableDeferred<Unit>()
            videoRecorder.startGate = startGate
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(500)
            assertNull(viewModel.uiState.value.recordingStartedAtMillis)

            startGate.complete(Unit)

            assertEquals(500L, viewModel.uiState.value.recordingStartedAtMillis)
        }

    @Test
    fun recordingStartTime_isNotUpdated_whenRecordingIsExtended() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(1_000)

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(0L, viewModel.uiState.value.recordingStartedAtMillis)
        }

    @Test
    fun recordingStartTime_isKept_whileStopping() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onStopRecordingRequested()

        assertEquals(0L, viewModel.uiState.value.recordingStartedAtMillis)
    }

    @Test
    fun recordingStartTime_isCleared_whenRecordingIsFinalized() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

        assertNull(viewModel.uiState.value.recordingStartedAtMillis)
    }

    @Test
    fun onObjectsDetected_doesNotStartAnotherRecording_whileRecording() {
        val viewModel = createViewModel()

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        assertEquals(1, videoRecorder.startCount)
    }

    @Test
    fun onObjectsDetected_updatesDetections_whileRecording() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        val catAndDog = listOf(detection("cat"), detection("dog"))

        viewModel.onObjectsDetected(catAndDog, IMAGE)

        assertEquals(catAndDog, viewModel.uiState.value.detectedObjects)
    }

    @Test
    fun recording_isNotStopped_beforeGracePeriodElapses() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)

            assertEquals(0, videoRecorder.stopCount)
            assertEquals(RecordingState.Recording, viewModel.uiState.value.recordingState)
        }

    @Test
    fun recording_isStopped_whenNoCatIsDetectedForGracePeriod() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)

            assertEquals(1, videoRecorder.stopCount)
            assertEquals(RecordingState.Stopping, viewModel.uiState.value.recordingState)
        }

    @Test
    fun recording_isExtended_whenCatIsDetectedAgainWithinGracePeriod() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)

            assertEquals(0, videoRecorder.stopCount)
            assertEquals(RecordingState.Recording, viewModel.uiState.value.recordingState)
        }

    @Test
    fun extendedRecording_isStopped_whenNoCatIsDetectedForGracePeriodAfterLastCat() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)

            assertEquals(1, videoRecorder.stopCount)
        }

    @Test
    fun recording_isNotExtended_byDetectionsWithoutCat() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)

            viewModel.onObjectsDetected(listOf(detection("dog")), IMAGE)
            advanceTimeBy(2)

            assertEquals(1, videoRecorder.stopCount)
        }

    @Test
    fun recording_isStoppedAtMaxDuration_evenIfCatKeepsBeingDetected() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            keepDetectingCat(viewModel, untilMillis = MAX_DURATION_MILLIS - 1)
            assertEquals(0, videoRecorder.stopCount)

            keepDetectingCat(viewModel, untilMillis = 2)
            assertEquals(1, videoRecorder.stopCount)
            assertEquals(RecordingState.Stopping, viewModel.uiState.value.recordingState)
        }

    @Test
    fun catDetectedWhileStopping_neitherStopsAgainNorStartsNewRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(MAX_DURATION_MILLIS)

            assertEquals(1, videoRecorder.stopCount)
            assertEquals(1, videoRecorder.startCount)
            assertEquals(RecordingState.Stopping, viewModel.uiState.value.recordingState)
        }

    @Test
    fun recordingFinalizedSuccessfully_returnsToIdleWithSoundAndMessage() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)

            videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

            val state = viewModel.uiState.value
            assertEquals(RecordingState.Idle, state.recordingState)
            assertFalse(state.isRecording)
            assertEquals("Video capture succeeded: content://media/video/1", state.userMessage)
            assertEquals(listOf(RecordingSound.Start, RecordingSound.Stop), soundPlayer.played)
        }

    @Test
    fun recordingFinalizedWithError_returnsToIdleWithSoundAndFailureMessage() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

        val state = viewModel.uiState.value
        assertEquals(RecordingState.Idle, state.recordingState)
        assertEquals("Video capture failed (error 1)", state.userMessage)
        assertEquals(listOf(RecordingSound.Start, RecordingSound.Stop), soundPlayer.played)
    }

    @Test
    fun recording_isNotStoppedByTimers_whenAlreadyFinalized() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

            advanceTimeBy(MAX_DURATION_MILLIS + 1)

            assertEquals(0, videoRecorder.stopCount)
            assertEquals(RecordingState.Idle, viewModel.uiState.value.recordingState)
        }

    @Test
    fun nextRecording_isNotStoppedByPreviousRecordingsTimers() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(1_000)
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))
            advanceTimeBy(1_000)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            keepDetectingCat(viewModel, untilMillis = MAX_DURATION_MILLIS - 1)

            assertEquals(0, videoRecorder.stopCount)
            assertEquals(RecordingState.Recording, viewModel.uiState.value.recordingState)
        }

    @Test
    fun nextRecording_isStoppedAfterItsOwnGracePeriod() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(1_000)
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)

            assertEquals(1, videoRecorder.stopCount)
        }

    @Test
    fun catDetectedAfterRecordingFinalized_startsNewRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS + 1)
            videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(2, videoRecorder.startCount)
            assertEquals(RecordingState.Recording, viewModel.uiState.value.recordingState)
        }

    @Test
    fun onStopRecordingRequested_stopsRecording_whileRecording() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onStopRecordingRequested()

        assertEquals(1, videoRecorder.stopCount)
        assertEquals(RecordingState.Stopping, viewModel.uiState.value.recordingState)
    }

    @Test
    fun recordingStoppedOnRequest_isSaved() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onStopRecordingRequested()

        videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

        assertEquals(RecordingState.Idle, viewModel.uiState.value.recordingState)
        assertEquals(listOf(RecordingSound.Start, RecordingSound.Stop), soundPlayer.played)
    }

    @Test
    fun onStopRecordingRequested_doesNothing_whenNotRecording() {
        val viewModel = createViewModel()

        viewModel.onStopRecordingRequested()

        assertEquals(0, videoRecorder.stopCount)
        assertEquals(RecordingState.Idle, viewModel.uiState.value.recordingState)
    }

    @Test
    fun onStopRecordingRequested_doesNotStopAgain_whileStopping() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onStopRecordingRequested()

        viewModel.onStopRecordingRequested()

        assertEquals(1, videoRecorder.stopCount)
    }

    @Test
    fun stopRequestedWhileRecorderIsStarting_stopsRecorderOnceItHasStarted() {
        // 録画を始める前に止めても、録画器は止める指示を無視してしまうため、始まってから止める
        val startGate = CompletableDeferred<Unit>()
        videoRecorder.startGate = startGate
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onStopRecordingRequested()
        assertEquals(0, videoRecorder.stopCount)

        startGate.complete(Unit)
        assertEquals(1, videoRecorder.stopCount)
        assertEquals(RecordingState.Stopping, viewModel.uiState.value.recordingState)
    }

    @Test
    fun recordingStoppedWhileRecorderWasStarting_isNotStoppedAgainByTimers() =
        runTest(mainDispatcherRule.testDispatcher) {
            val startGate = CompletableDeferred<Unit>()
            videoRecorder.startGate = startGate
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            viewModel.onStopRecordingRequested()
            startGate.complete(Unit)

            advanceTimeBy(MAX_DURATION_MILLIS + 1)

            assertEquals(1, videoRecorder.stopCount)
        }

    @Test
    fun catDetectedWithinCooldownAfterStopRequested_doesNotStartRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            viewModel.onStopRecordingRequested()
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

            advanceTimeBy(MANUAL_STOP_COOLDOWN_MILLIS - 1)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(1, videoRecorder.startCount)
            assertEquals(RecordingState.Idle, viewModel.uiState.value.recordingState)
        }

    @Test
    fun catDetectedAfterCooldownAfterStopRequested_startsRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            viewModel.onStopRecordingRequested()
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

            advanceTimeBy(MANUAL_STOP_COOLDOWN_MILLIS)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(2, videoRecorder.startCount)
            assertEquals(RecordingState.Recording, viewModel.uiState.value.recordingState)
        }

    @Test
    fun detections_areStillShown_withinCooldownAfterStopRequested() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onStopRecordingRequested()
        videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))
        val catAndDog = listOf(detection("cat"), detection("dog"))

        viewModel.onObjectsDetected(catAndDog, IMAGE)

        assertEquals(catAndDog, viewModel.uiState.value.detectedObjects)
    }

    @Test
    fun onUserMessageShown_clearsMessage() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

        viewModel.onUserMessageShown()

        assertNull(viewModel.uiState.value.userMessage)
    }

    @Test
    fun isNotDormant_initially() {
        assertFalse(createViewModel().uiState.value.isDormant)
    }

    @Test
    fun becomesDormant_whenSceneStaysDarkLongEnough() {
        val viewModel = createViewModel()

        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        assertTrue(viewModel.uiState.value.isDormant)
    }

    @Test
    fun clearsDetections_whenBecomingDormant_becauseTheyAreNoLongerUpdated() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("dog")), IMAGE)

        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        assertTrue(
            viewModel.uiState.value.detectedObjects
                .isEmpty(),
        )
    }

    @Test
    fun doesNotBecomeDormant_whileRecording() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        assertFalse(viewModel.uiState.value.isDormant)
    }

    @Test
    fun onObjectsDetected_isIgnored_whileDormant() {
        // 休止する直前に始まった推論の結果が、休止後に届くことがある
        val viewModel = createViewModel()
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        assertTrue(
            viewModel.uiState.value.detectedObjects
                .isEmpty(),
        )
        assertEquals(0, videoRecorder.startCount)
    }

    @Test
    fun wakesUp_whenSceneBecomesBright() {
        val viewModel = createViewModel()
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        viewModel.onSceneBrightnessMeasured(BRIGHT_LUMA, timestampMillis = DORMANT_AFTER_MILLIS + 1)

        assertFalse(viewModel.uiState.value.isDormant)
    }

    @Test
    fun recording_startsOnlyAfterConsecutiveCatDetections() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        assertEquals(0, videoRecorder.startCount)

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        assertEquals(1, videoRecorder.startCount)
    }

    @Test
    fun frameWithoutCat_restartsCountingConsecutiveDetections() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onObjectsDetected(listOf(detection("dog")), IMAGE)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        assertEquals(0, videoRecorder.startCount)
    }

    @Test
    fun detectionsBeforeAndAfterDormancy_areNotConsecutive() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)
        viewModel.onSceneBrightnessMeasured(BRIGHT_LUMA, timestampMillis = DORMANT_AFTER_MILLIS + 1)

        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        assertEquals(0, videoRecorder.startCount)
    }

    @Test
    fun catsBelowScoreThreshold_doNotStartRecording_butAreShown() {
        val viewModel =
            createViewModel(catDetectionPolicy = CatDetectionPolicy(scoreThreshold = 0.6f, detectionsToStart = 1))
        val weakCat = listOf(detection("cat", score = 0.5f))

        viewModel.onObjectsDetected(weakCat, IMAGE)

        assertEquals(0, videoRecorder.startCount)
        assertEquals(weakCat, viewModel.uiState.value.detectedObjects)
    }

    @Test
    fun catDetectedWithinCooldownAfterRecordingFinalized_doesNotStartRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel(recordingPolicy = COOLDOWN_POLICY)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

            advanceTimeBy(COOLDOWN_AFTER_RECORDING_MILLIS - 1)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            assertEquals(1, videoRecorder.startCount)

            advanceTimeBy(1)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            assertEquals(2, videoRecorder.startCount)
        }

    @Test
    fun manualStopCooldown_isNotShortenedByCooldownAfterRecording() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel(recordingPolicy = COOLDOWN_POLICY)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            viewModel.onStopRecordingRequested()
            videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

            advanceTimeBy(MANUAL_STOP_COOLDOWN_MILLIS - 1)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            assertEquals(1, videoRecorder.startCount)
        }

    // 以下、判断を logcat から確かめるためのログ。毎フレーム出る行は無い

    @Test
    fun frameWithoutCat_logsNothing() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)

        viewModel.onObjectsDetected(listOf(detection("dog")), IMAGE)
        viewModel.onObjectsDetected(emptyList(), IMAGE)

        assertEquals(emptyList<String>(), logLines)
    }

    @Test
    fun catDetectedWithoutEnoughConsecutiveDetections_logsTheCountAndScore() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)

        viewModel.onObjectsDetected(listOf(detection("cat", score = 0.7f)), IMAGE)

        assertEquals(listOf("Cat detected (score 0.7): 1 of 2 consecutive detections, not starting yet"), logLines)
    }

    @Test
    fun recordingStartedByConsecutiveDetections_logsTheCountAndPolicies() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)
        viewModel.onObjectsDetected(listOf(detection("cat", score = 0.7f)), IMAGE)

        viewModel.onObjectsDetected(listOf(detection("cat", score = 0.8f)), IMAGE)

        assertEquals(
            "Starting recording (2 consecutive cat detections, score 0.8, threshold 0.25): " +
                "grace period 3000 ms, max duration 10000 ms, preroll 5000 ms, cooldown after recording 0 ms",
            logLines.last(),
        )
    }

    @Test
    fun recordingFinished_logsTheCooldown() {
        val viewModel = createViewModel(recordingPolicy = COOLDOWN_POLICY)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))

        assertEquals(
            "Recording finished, cooldown after recording 5000 ms, no automatic recording for 5000 ms",
            logLines.last(),
        )
    }

    @Test
    fun recordingFinishedAfterManualStop_logsTheLongerRemainingCooldown() {
        val viewModel = createViewModel(recordingPolicy = COOLDOWN_POLICY)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onStopRecordingRequested()

        videoRecorder.finalizeWith(RecordingResult.Failure(errorCode = 1))

        assertEquals(
            "Recording finished, cooldown after recording 5000 ms, no automatic recording for 20000 ms",
            logLines.last(),
        )
    }

    @Test
    fun catDetectedDuringCooldown_logsTheRemainingTime() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel(recordingPolicy = COOLDOWN_POLICY)
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            videoRecorder.finalizeWith(RecordingResult.Success("content://media/video/1"))
            advanceTimeBy(COOLDOWN_AFTER_RECORDING_MILLIS - 2_000L)
            logLines.clear()

            viewModel.onObjectsDetected(listOf(detection("cat", score = 0.6f)), IMAGE)

            assertEquals(listOf("Cat detected (score 0.6) during cooldown (2000 ms left), not starting"), logLines)
        }

    @Test
    fun recordingStoppedByUser_logsTheCooldown() {
        val viewModel = createViewModel()
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

        viewModel.onStopRecordingRequested()

        assertEquals(
            "Stopping recording: requested by user, manual stop cooldown 20000 ms, no automatic recording for 20000 ms",
            logLines.last(),
        )
    }

    @Test
    fun recordingStoppedByGracePeriod_isLogged() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
            advanceTimeBy(GRACE_PERIOD_MILLIS - 1)
            assertFalse(logLines.last().startsWith("Stopping recording"))

            advanceTimeBy(2)

            assertEquals("Stopping recording: no cat for 3000 ms (grace period)", logLines.last())
        }

    @Test
    fun recordingStoppedByMaxDuration_isLogged() =
        runTest(mainDispatcherRule.testDispatcher) {
            val viewModel = createViewModel()
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)

            keepDetectingCat(viewModel, untilMillis = MAX_DURATION_MILLIS + 1)

            assertEquals("Stopping recording: max duration 10000 ms reached", logLines.last())
        }

    @Test
    fun consecutiveDetectionsDiscardedByDormancy_isLogged() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)
        viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)

        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        assertEquals("Discarding 1 consecutive cat detection(s): going dormant in the dark", logLines.last())
    }

    @Test
    fun resetWithoutConsecutiveDetections_logsNothing() {
        val viewModel = createViewModel(catDetectionPolicy = TWO_DETECTIONS)

        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = 0L)
        viewModel.onSceneBrightnessMeasured(DARK_LUMA, timestampMillis = DORMANT_AFTER_MILLIS)

        assertEquals(emptyList<String>(), logLines)
    }

    /** 録画を延長し続けるため、猶予時間より短い間隔で猫を検出させながら時間を進める */
    private fun TestScope.keepDetectingCat(
        viewModel: CameraViewModel,
        untilMillis: Long,
    ) {
        var remaining = untilMillis
        while (remaining > 0) {
            val step = minOf(DETECTION_INTERVAL_MILLIS, remaining)
            advanceTimeBy(step)
            remaining -= step
            viewModel.onObjectsDetected(listOf(detection("cat")), IMAGE)
        }
    }

    private companion object {
        const val GRACE_PERIOD_MILLIS = 3_000L
        const val MAX_DURATION_MILLIS = 10_000L
        const val DETECTION_INTERVAL_MILLIS = 500L
        val IMAGE = FakeImageBitmap(480, 640)
        const val MANUAL_STOP_COOLDOWN_MILLIS = 20_000L
        const val COOLDOWN_AFTER_RECORDING_MILLIS = 5_000L
        val RECORDING_POLICY =
            RecordingPolicy(
                gracePeriodMillis = GRACE_PERIOD_MILLIS,
                maxDurationMillis = MAX_DURATION_MILLIS,
                manualStopCooldownMillis = MANUAL_STOP_COOLDOWN_MILLIS,
                // 多くのテストは 1 回の検出で録画を始め、録画の直後にも始められる前提で書いてある
                cooldownAfterRecordingMillis = 0L,
            )

        /** 既定の 2 回連続ではなく、1 回の検出で始める（連続回数のテストは別に書く） */
        val ONE_DETECTION = CatDetectionPolicy(scoreThreshold = 0.25f, detectionsToStart = 1)
        val TWO_DETECTIONS = CatDetectionPolicy(scoreThreshold = 0.25f, detectionsToStart = 2)
        val COOLDOWN_POLICY = RECORDING_POLICY.copy(cooldownAfterRecordingMillis = COOLDOWN_AFTER_RECORDING_MILLIS)
        const val DORMANT_AFTER_MILLIS = 30_000L
        val DARKNESS_POLICY = DarknessPolicy(darkLuma = 30.0, brightLuma = 50.0, dormantAfterMillis = DORMANT_AFTER_MILLIS)
        const val DARK_LUMA = 10.0
        const val BRIGHT_LUMA = 100.0
    }
}
