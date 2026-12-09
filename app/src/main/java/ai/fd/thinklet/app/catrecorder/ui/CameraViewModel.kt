package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.data.RecordingResult
import ai.fd.thinklet.app.catrecorder.data.RecordingSound
import ai.fd.thinklet.app.catrecorder.data.SoundPlayer
import ai.fd.thinklet.app.catrecorder.data.VideoRecorder
import ai.fd.thinklet.app.catrecorder.domain.CatDetectionPolicy
import ai.fd.thinklet.app.catrecorder.domain.ConsecutiveCatDetections
import ai.fd.thinklet.app.catrecorder.domain.DarknessMonitor
import ai.fd.thinklet.app.catrecorder.domain.DarknessPolicy
import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import ai.fd.thinklet.app.catrecorder.domain.RecordingCooldown
import ai.fd.thinklet.app.catrecorder.domain.RecordingPolicy
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 猫を検出したら録画を始め、猫が映っている間は延長する。
 * 猫が映らないまま猶予時間が過ぎるか、最大録画時間に達したら録画を止める。
 */
class CameraViewModel(
    private val videoRecorder: VideoRecorder,
    private val soundPlayer: SoundPlayer,
    private val recordingPolicy: RecordingPolicy = RecordingPolicy(),
    private val catDetectionPolicy: CatDetectionPolicy = CatDetectionPolicy(),
    darknessPolicy: DarknessPolicy = DarknessPolicy(),
    /** 単調に増える時計（ミリ秒）。テストでは偽の時計を渡す */
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    /**
     * 録画の開始・見送り・終了の判断を 1 行ずつ出す（実機の logcat で確かめるため）。
     * 毎フレーム出る行は無い。`android.util.Log` はユニットテストでモックされないため、出力先を差し替えられるようにしてある
     */
    private val log: (String) -> Unit = { Log.d(TAG, it) },
) : ViewModel() {
    private val _uiState = MutableStateFlow(CameraUiState(maxRecordingDurationMillis = recordingPolicy.maxDurationMillis))
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private var gracePeriodTimerJob: Job? = null
    private var maxDurationTimerJob: Job? = null
    private val darknessMonitor = DarknessMonitor(darknessPolicy)
    private val cooldown = RecordingCooldown()
    private val consecutiveDetections = ConsecutiveCatDetections()

    /** 録画器が録画を始め終えるまでの間。録画器はこの間の停止を無視するため、始め終えてから止める */
    private var isRecorderStarting = false

    /**
     * カメラの解析スレッドから呼ばれるため、メインスレッドに切り替えて処理する。
     */
    fun onObjectsDetected(
        detections: List<DetectionResult>,
        image: ImageBitmap,
    ) {
        viewModelScope.launch {
            val state = _uiState.value
            if (state.isDormant) return@launch
            _uiState.update {
                it.copy(
                    detectedObjects = detections,
                    analyzedImage = image,
                )
            }
            val catScore = catDetectionPolicy.catScore(detections)
            if (catScore == null) {
                consecutiveDetections.onNoCat()
                return@launch
            }
            when (state.recordingState) {
                RecordingState.Idle -> {
                    // 1 フレームだけの誤検出で録画しないよう、続けて検出してから始める
                    val enough = consecutiveDetections.onCatDetected(catDetectionPolicy.detectionsToStart)
                    val count = consecutiveDetections.count
                    val cooldownRemainingMillis = cooldown.remainingMillis(clock())
                    if (!enough) {
                        val needed = catDetectionPolicy.detectionsToStart
                        log("Cat detected (score $catScore): $count of $needed consecutive detections, not starting yet")
                    } else if (cooldownRemainingMillis > 0L) {
                        log("Cat detected (score $catScore) during cooldown ($cooldownRemainingMillis ms left), not starting")
                    } else {
                        startRecording("$count consecutive cat detections, score $catScore, threshold ${catDetectionPolicy.scoreThreshold}")
                    }
                }
                RecordingState.Recording -> restartGracePeriodTimer()
                // 止め始めた後の映像は録画に含まれないので、延長しない
                RecordingState.Stopping -> Unit
            }
        }
    }

    /**
     * 映像の明るさを測るたびに、カメラの解析スレッドから呼ばれる。
     * 暗い状態が続いたら休止し（[CameraUiState.isDormant]）、明るくなったら復帰する。
     */
    fun onSceneBrightnessMeasured(
        luma: Double,
        timestampMillis: Long,
    ) {
        viewModelScope.launch {
            val isDormant = darknessMonitor.update(luma, timestampMillis, isRecording = _uiState.value.isRecording)
            if (isDormant == _uiState.value.isDormant) return@launch
            // 休止の前後の検出を「連続」にしない
            discardConsecutiveDetections(if (isDormant) "going dormant in the dark" else "resuming from dormancy")
            _uiState.update {
                if (isDormant) it.copy(isDormant = true, detectedObjects = emptyList()) else it.copy(isDormant = false)
            }
        }
    }

    /**
     * 画面のボタンで録画を止める。録画中でなければ何もしない。
     * 止めた後、まだ映っている猫ですぐ録画が始まらないよう、しばらくは自動で録画を始めない。
     */
    fun onStopRecordingRequested() {
        if (_uiState.value.recordingState != RecordingState.Recording) return
        val cooldownMillis = recordingPolicy.manualStopCooldownMillis
        val now = clock()
        cooldown.start(now, cooldownMillis)
        // 録画後の長いクールダウンの途中なら、そちらの残りが出る
        stopRecording(
            "requested by user, manual stop cooldown $cooldownMillis ms, " +
                "no automatic recording for ${cooldown.remainingMillis(now)} ms",
        )
    }

    fun onUserMessageShown() {
        _uiState.update { it.copy(userMessage = null) }
    }

    /** [trigger] は始めるきっかけ（ログ用。連続の回数とスコア） */
    private suspend fun startRecording(trigger: String) {
        consecutiveDetections.reset()
        val policy = recordingPolicy
        log(
            "Starting recording ($trigger): grace period ${policy.gracePeriodMillis} ms, " +
                "max duration ${policy.maxDurationMillis} ms, preroll ${policy.prerollMillis} ms, " +
                "cooldown after recording ${policy.cooldownAfterRecordingMillis} ms",
        )
        _uiState.update { it.copy(recordingState = RecordingState.Recording) }
        soundPlayer.play(RecordingSound.Start)
        isRecorderStarting = true
        try {
            videoRecorder.start(::onRecordingFinalized)
        } finally {
            isRecorderStarting = false
        }

        when (_uiState.value.recordingState) {
            RecordingState.Recording -> startRecordingTimers()
            // 始めている間に止められた
            RecordingState.Stopping -> videoRecorder.stop()
            // 始められなかった
            RecordingState.Idle -> Unit
        }
    }

    /** 経過時間が最大録画時間に達したときに録画が止まるよう、開始時刻は最大録画時間のタイマーと同時に測る */
    private fun startRecordingTimers() {
        val startedAtMillis = clock()
        _uiState.update { it.copy(recordingStartedAtMillis = startedAtMillis) }
        restartGracePeriodTimer()
        maxDurationTimerJob?.cancel()
        val maxDurationMillis = recordingPolicy.maxDurationMillis
        maxDurationTimerJob = stopRecordingAfter(maxDurationMillis, reason = "max duration $maxDurationMillis ms reached")
    }

    /** 猫が映るたびに呼び、猫が映らないまま猶予時間が過ぎたら録画を止める */
    private fun restartGracePeriodTimer() {
        gracePeriodTimerJob?.cancel()
        val gracePeriodMillis = recordingPolicy.gracePeriodMillis
        gracePeriodTimerJob = stopRecordingAfter(gracePeriodMillis, reason = "no cat for $gracePeriodMillis ms (grace period)")
    }

    private fun stopRecordingAfter(
        delayMillis: Long,
        reason: String,
    ): Job =
        viewModelScope.launch {
            delay(delayMillis)
            stopRecording(reason)
        }

    /** [reason] は止める理由（ログ用。猶予時間・最大録画時間・使用者の求め） */
    private fun stopRecording(reason: String) {
        if (_uiState.value.recordingState != RecordingState.Recording) return
        log("Stopping recording: $reason")
        _uiState.update { it.copy(recordingState = RecordingState.Stopping) }
        if (!isRecorderStarting) videoRecorder.stop()
    }

    private fun cancelRecordingTimers() {
        gracePeriodTimerJob?.cancel()
        gracePeriodTimerJob = null
        maxDurationTimerJob?.cancel()
        maxDurationTimerJob = null
    }

    /** 数えていた連続の検出を捨てる。捨てるものがあればその理由を [reason] としてログに出す */
    private fun discardConsecutiveDetections(reason: String) {
        val count = consecutiveDetections.count
        if (count > 0) log("Discarding $count consecutive cat detection(s): $reason")
        consecutiveDetections.reset()
    }

    private fun onRecordingFinalized(result: RecordingResult) {
        cancelRecordingTimers()
        // 録画の直後に、まだ映っている猫で続けて録画しない
        val cooldownMillis = recordingPolicy.cooldownAfterRecordingMillis
        val now = clock()
        cooldown.start(now, cooldownMillis)
        // 手で止めた直後は、そちらの長いクールダウンが残る
        log(
            "Recording finished, cooldown after recording $cooldownMillis ms, " +
                "no automatic recording for ${cooldown.remainingMillis(now)} ms",
        )
        consecutiveDetections.reset()
        soundPlayer.play(RecordingSound.Stop)
        val message =
            when (result) {
                is RecordingResult.Success -> "Video capture succeeded: ${result.outputUri}"
                is RecordingResult.Failure -> "Video capture failed (error ${result.errorCode})"
            }
        _uiState.update {
            it.copy(
                recordingState = RecordingState.Idle,
                recordingStartedAtMillis = null,
                userMessage = message,
            )
        }
    }

    private companion object {
        const val TAG = "CameraViewModel"
    }
}
