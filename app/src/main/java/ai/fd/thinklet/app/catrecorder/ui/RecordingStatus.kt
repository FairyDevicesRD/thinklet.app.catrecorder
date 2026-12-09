package ai.fd.thinklet.app.catrecorder.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay

/**
 * 録画中の経過時間と、録画を止めるボタン。止めている間（保存中）は経過時間とボタンの代わりに「保存中」と出す。
 *
 * @param startedAtMillis 録画を始めた時刻（[clock] で測ったミリ秒）。決まるまでは null で、経過時間を 0 と出す
 * @param clock [startedAtMillis] と同じ時計。テストでは偽の時計を渡す
 */
@Composable
internal fun RecordingStatus(
    recordingState: RecordingState,
    startedAtMillis: Long?,
    maxDurationMillis: Long,
    onStopRecording: () -> Unit,
    modifier: Modifier = Modifier,
    clock: () -> Long = SystemClock::elapsedRealtime,
) {
    when (recordingState) {
        RecordingState.Idle -> Unit
        RecordingState.Recording ->
            Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                // 開始時刻が決まる前から同じ配置で出しておく。録画の開始直後に配置が変わって描き直すと、
                // 実機（THINKLET）で録画のフレームが数コマ落ちたため
                val elapsedMillis =
                    if (startedAtMillis == null) {
                        0L
                    } else {
                        rememberElapsedMillis(startedAtMillis, clock).value
                    }
                Text(
                    text = "● REC ${formatMinutesSeconds(elapsedMillis)} / ${formatMinutesSeconds(maxDurationMillis)}",
                    color = Color.Red,
                )
                Button(onClick = onStopRecording) {
                    Text("Stop")
                }
            }
        RecordingState.Stopping -> Text(text = "Saving...", color = Color.Red, modifier = modifier)
    }
}

/** 録画開始からの経過時間。表示が秒の変わり目で進むよう、次の秒の変わり目まで待って測り直す */
@Composable
private fun rememberElapsedMillis(
    startedAtMillis: Long,
    clock: () -> Long,
) = produceState(initialValue = clock() - startedAtMillis, startedAtMillis) {
    while (true) {
        value = clock() - startedAtMillis
        delay(MILLIS_PER_SECOND - value.coerceAtLeast(0L) % MILLIS_PER_SECOND)
    }
}

private const val MILLIS_PER_SECOND = 1_000L
