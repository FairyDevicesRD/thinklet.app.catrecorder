package ai.fd.thinklet.app.catrecorder.data.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTimestamp
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import java.nio.ByteBuffer
import kotlin.concurrent.thread

/**
 * マイクの音声を AAC に常時エンコードする。録音・エンコードは専用のスレッドで行い、結果を [onSample] に渡す。
 * マイクの権限が無ければ何もしない（音声なしで録画する）。
 */
class AudioEncoder(
    context: Context,
    private val onSample: (EncodedSample) -> Unit,
) {
    private val appContext = context.applicationContext

    /** エンコードが始まると決まる。録画ファイルのトラックを作るのに使う */
    @Volatile
    var outputFormat: MediaFormat? = null
        private set

    @Volatile
    private var running = false
    private var worker: Thread? = null

    /** 画面が表示されている間だけマイクを使うため、画面の開始・停止に合わせて呼ぶ */
    fun start() {
        // 止まりきらなかった前のスレッドがマイクを使っている間は、新しく録音を始めない
        if (worker?.isAlive == true) return
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        running = true
        worker =
            thread(name = "AudioEncoder") {
                // 推論など重い処理と並行しても音が途切れないよう、録音用の優先度にする
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                runCatching { record() }.onFailure { Log.e(TAG, "Audio encoding failed", it) }
            }
    }

    /** 呼び出し元（録画のスレッド）を止め続けないよう、待つ時間に上限を設ける */
    fun stop() {
        running = false
        worker?.join(STOP_TIMEOUT_MILLIS)
        if (worker?.isAlive == true) Log.w(TAG, "Audio encoder did not stop in time")
    }

    private fun record() {
        val bufferSize = maxOf(AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, ENCODING) * 2, CHUNK_BYTES * 4)
        val audioRecord =
            try {
                AudioRecord(MediaRecorder.AudioSource.CAMCORDER, SAMPLE_RATE, CHANNEL_CONFIG, ENCODING, bufferSize)
            } catch (e: SecurityException) {
                Log.w(TAG, "Microphone is not permitted", e)
                return
            }
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            return
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            codec.configure(aacFormat(), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            audioRecord.startRecording()
            encodeWhileRunning(audioRecord, codec)
        } finally {
            runCatching { audioRecord.stop() }
            audioRecord.release()
            runCatching { codec.stop() }
            codec.release()
        }
    }

    private fun encodeWhileRunning(
        audioRecord: AudioRecord,
        codec: MediaCodec,
    ) {
        val pcm = ByteBuffer.allocateDirect(CHUNK_BYTES)
        val clock = AudioClock(audioRecord)
        val info = MediaCodec.BufferInfo()
        while (running) {
            pcm.clear()
            val read = audioRecord.read(pcm, CHUNK_BYTES)
            if (read < 0) {
                // エラーはすぐに返るため、続けると待たずに回り続けて CPU を使い切る
                Log.e(TAG, "Failed to read audio: $read")
                return
            }
            if (read == 0) continue
            val ptsUs = clock.presentationTimeUs(frames = read / BYTES_PER_FRAME)
            queueInput(codec, pcm, read, ptsUs)
            drainOutput(codec, info)
        }
    }

    private fun queueInput(
        codec: MediaCodec,
        pcm: ByteBuffer,
        size: Int,
        ptsUs: Long,
    ) {
        while (running) {
            val index = codec.dequeueInputBuffer(TIMEOUT_US)
            if (index < 0) continue
            val input = codec.getInputBuffer(index) ?: return
            input.clear()
            pcm.position(0)
            pcm.limit(size)
            input.put(pcm)
            codec.queueInputBuffer(index, 0, size, ptsUs, 0)
            return
        }
    }

    private fun drainOutput(
        codec: MediaCodec,
        info: MediaCodec.BufferInfo,
    ) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                index >= 0 -> {
                    val isCodecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                    if (!isCodecConfig && info.size > 0) {
                        codec.getOutputBuffer(index)?.let { onSample(it.toEncodedSample(Track.AUDIO, info)) }
                    }
                    codec.releaseOutputBuffer(index, false)
                }
                else -> return
            }
        }
    }

    /** 録音した音声の時刻を、映像と同じ `System.nanoTime` 基準で求める */
    private class AudioClock(
        private val audioRecord: AudioRecord,
    ) {
        private val timestamp = AudioTimestamp()
        private var framesRead = 0L
        private var lastPtsUs = Long.MIN_VALUE

        /** 読み込んだばかりの [frames] フレームの先頭の時刻 */
        fun presentationTimeUs(frames: Int): Long {
            val firstFrame = framesRead
            framesRead += frames
            val nanos =
                if (audioRecord.getTimestamp(timestamp, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS) {
                    timestamp.nanoTime + (firstFrame - timestamp.framePosition) * NANOS_PER_SECOND / SAMPLE_RATE
                } else {
                    // 時刻が取れない端末では、読み終えた今の時刻から読み込んだ長さを引いて求める
                    System.nanoTime() - frames * NANOS_PER_SECOND / SAMPLE_RATE
                }
            // 録画ファイルには時刻が増えていく順でしか書けないため、時刻の揺れで戻らないようにする
            return maxOf(nanos / 1_000, lastPtsUs + 1).also { lastPtsUs = it }
        }
    }

    private companion object {
        const val TAG = "AudioEncoder"
        const val SAMPLE_RATE = 44_100
        const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val BYTES_PER_FRAME = 2

        /** AAC の 1 フレーム（1024 サンプル）ぶん */
        const val CHUNK_BYTES = 1024 * BYTES_PER_FRAME
        const val BIT_RATE = 96_000
        const val TIMEOUT_US = 10_000L
        const val STOP_TIMEOUT_MILLIS = 1_000L
        const val NANOS_PER_SECOND = 1_000_000_000L

        fun aacFormat(): MediaFormat =
            MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, CHUNK_BYTES)
            }
    }
}
