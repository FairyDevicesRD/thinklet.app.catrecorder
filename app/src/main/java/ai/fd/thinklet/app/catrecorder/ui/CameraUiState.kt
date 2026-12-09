package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.domain.DetectionResult
import ai.fd.thinklet.app.catrecorder.domain.RecordingPolicy
import androidx.compose.ui.graphics.ImageBitmap

enum class RecordingState {
    Idle,
    Recording,
    Stopping,
}

data class CameraUiState(
    val detectedObjects: List<DetectionResult> = emptyList(),
    /** [detectedObjects] を検出した画像（回転済み）。録画の経路から OpenGL を外すため、ライブ映像の代わりに表示する */
    val analyzedImage: ImageBitmap? = null,
    val recordingState: RecordingState = RecordingState.Idle,
    val userMessage: String? = null,
    /** 映像が暗いため、猫の検出とプリロールのエンコードを休止している */
    val isDormant: Boolean = false,
    /** 録画を始めた時刻（ViewModel の時計で測ったミリ秒）。録画していないときは null */
    val recordingStartedAtMillis: Long? = null,
    val maxRecordingDurationMillis: Long = RecordingPolicy.DEFAULT_MAX_DURATION_MILLIS,
) {
    val isRecording: Boolean
        get() = recordingState != RecordingState.Idle
}
