package ai.fd.thinklet.app.catrecorder.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * ViewModelとCameraXを結び付けるエントリーポイント。
 */
@Composable
fun CameraScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val session = viewModel<CameraSessionHolder>().session
    val viewModel: CameraViewModel = viewModel(factory = cameraViewModelFactory(context.applicationContext, session))
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(session) {
        session.bind(lifecycleOwner)
    }
    // 画面から外れたら、マイクを使い続けないようにする
    DisposableEffect(session, lifecycleOwner) {
        onDispose { session.unbind(lifecycleOwner) }
    }

    // 猫が映っている間は録画を延長するため、録画中も解析を続ける
    LaunchedEffect(session, viewModel) {
        session.startAnalysis(
            onObjectsDetected = { detections, image -> viewModel.onObjectsDetected(detections, image.asImageBitmap()) },
            onSceneBrightnessMeasured = viewModel::onSceneBrightnessMeasured,
        )
    }

    LaunchedEffect(uiState.isDormant) {
        session.setDormant(uiState.isDormant)
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.onUserMessageShown()
        }
    }

    CameraContent(
        uiState = uiState,
        onStopRecording = viewModel::onStopRecordingRequested,
        modifier = modifier,
    )
}

@Composable
internal fun CameraContent(
    uiState: CameraUiState,
    onStopRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        DetectionPreview(uiState = uiState)
        RecordingStatus(
            recordingState = uiState.recordingState,
            startedAtMillis = uiState.recordingStartedAtMillis,
            maxDurationMillis = uiState.maxRecordingDurationMillis,
            onStopRecording = onStopRecording,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
        )
    }
}

/** 検出に使った画像を表示する領域。テストで画面を見分けるのに使う */
internal const val DETECTION_PREVIEW_TAG = "detection_preview"

/**
 * 検出に使った画像を検出枠つきで表示する。推論のたびに更新される。
 * カメラの映像は OpenGL を通さずエンコーダに直接書き込むため、ライブ映像のプレビューは出さない。
 */
@Composable
private fun DetectionPreview(uiState: CameraUiState) {
    Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag(DETECTION_PREVIEW_TAG)) {
        uiState.analyzedImage?.let { image ->
            Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            ObjectDetectionOverlay(
                detectedObjects = uiState.detectedObjects,
                imageWidth = image.width,
                imageHeight = image.height,
            )
        }
        // 録画中は休止しないため、録画の状態の表示とは重ならない
        if (uiState.isDormant) {
            Text(
                text = "Paused: too dark",
                color = Color.Yellow,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(16.dp),
            )
        }
    }
}
