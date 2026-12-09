package ai.fd.thinklet.app.catrecorder.data.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.Surface

/**
 * 入力サーフェスに書き込まれた映像を H.264 に常時エンコードする。
 * エンコード結果は [handler] のスレッドで [onSample] に渡す。時刻は音声とそろえるため `System.nanoTime` 基準に直す。
 */
class VideoEncoder(
    width: Int,
    height: Int,
    frameRate: Int,
    handler: Handler,
    private val onSample: (EncodedSample) -> Unit,
) {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)

    /** エンコードが始まると決まる。録画ファイルのトラックを作るのに使う */
    @Volatile
    var outputFormat: MediaFormat? = null
        private set

    val inputSurface: Surface

    /** 入力サーフェスに届くフレーム時刻の基準。[handler] のスレッドだけで触る */
    private val frameClockResolver = FrameClockResolver(declared = FrameClock.UPTIME)

    /** カメラが宣言する時刻の基準。届いた時刻から基準を見分けられないときに使う */
    var declaredFrameClock: FrameClock
        get() = frameClockResolver.declared
        set(value) {
            frameClockResolver.declared = value
        }

    /**
     * 一時停止中は入力のフレームを捨てる。映像が暗いときにエンコードの負荷を抑えるため。
     * プリロールはキーフレームから始める必要があるため、再開するときはすぐキーフレームを作らせる。
     */
    @Volatile
    var isSuspended: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            codec.setParameters(
                Bundle().apply {
                    putInt(MediaCodec.PARAMETER_KEY_SUSPEND, if (value) 1 else 0)
                    if (!value) putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0)
                },
            )
        }

    init {
        val format =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
                setInteger(MediaFormat.KEY_FRAME_RATE, frameRate)
                // プリロールはキーフレームから始める必要があるため、間隔を短くしてプリロールの長さのぶれを抑える
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, I_FRAME_INTERVAL_SECONDS)
            }
        codec.setCallback(Callback(), handler)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = codec.createInputSurface()
        codec.start()
    }

    /** カメラにつなぎ直した。[handler] のスレッドで呼ぶこと。フレーム時刻の基準を次のフレームで決め直す */
    fun onCameraConnected() {
        frameClockResolver.reset()
    }

    fun release() {
        runCatching { codec.stop() }
        codec.release()
        inputSurface.release()
    }

    private inner class Callback : MediaCodec.Callback() {
        override fun onInputBufferAvailable(
            codec: MediaCodec,
            index: Int,
        ) = Unit

        override fun onOutputBufferAvailable(
            codec: MediaCodec,
            index: Int,
            info: MediaCodec.BufferInfo,
        ) {
            // コーデック設定（SPS/PPS）は outputFormat に含まれるため、サンプルとしては扱わない
            val isCodecConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
            if (!isCodecConfig && info.size > 0) {
                // カメラが書き込んだフレームの時刻は、端末によっては `SystemClock.elapsedRealtimeNanos` 基準になっている
                val timestampNanos = info.presentationTimeUs * 1_000
                val nowUptimeNanos = System.nanoTime()
                val nowRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                info.presentationTimeUs =
                    Timebase.toUptimeNanos(
                        timestampNanos = timestampNanos,
                        clock = frameClockResolver.resolve(timestampNanos, nowUptimeNanos, nowRealtimeNanos),
                        nowUptimeNanos = nowUptimeNanos,
                        nowRealtimeNanos = nowRealtimeNanos,
                    ) / 1_000
                codec.getOutputBuffer(index)?.let { buffer ->
                    onSample(buffer.toEncodedSample(Track.VIDEO, info))
                }
            }
            codec.releaseOutputBuffer(index, false)
        }

        override fun onError(
            codec: MediaCodec,
            e: MediaCodec.CodecException,
        ) {
            Log.e(TAG, "Video encoder error", e)
        }

        override fun onOutputFormatChanged(
            codec: MediaCodec,
            format: MediaFormat,
        ) {
            outputFormat = format
        }
    }

    private companion object {
        const val TAG = "VideoEncoder"
        const val BIT_RATE = 10_000_000
        const val I_FRAME_INTERVAL_SECONDS = 1
    }
}
