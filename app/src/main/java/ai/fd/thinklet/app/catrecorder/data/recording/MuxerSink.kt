package ai.fd.thinklet.app.catrecorder.data.recording

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.FileDescriptor
import java.nio.ByteBuffer

/**
 * サンプルを MP4 に書き出す。[audioFormat] が無ければ音声なしで書き出す。
 */
class MuxerSink(
    fd: FileDescriptor,
    videoFormat: MediaFormat,
    audioFormat: MediaFormat?,
    orientationDegrees: Int,
) : SampleSink {
    private val muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val videoTrack: Int
    private val audioTrack: Int?
    private val increasingTimestamps = IncreasingTimestamps()
    private val info = MediaCodec.BufferInfo()

    /** 書き出した最初のサンプルの時刻。録画時刻（ファイル先頭の時刻）を求めるのに使う */
    var firstPresentationTimeUs: Long? = null
        private set

    init {
        muxer.setOrientationHint(orientationDegrees)
        videoTrack = muxer.addTrack(videoFormat)
        audioTrack = audioFormat?.let(muxer::addTrack)
        muxer.start()
    }

    override fun write(sample: EncodedSample) {
        val track =
            when (sample.track) {
                Track.VIDEO -> videoTrack
                Track.AUDIO -> audioTrack ?: return
            }
        if (!increasingTimestamps.accept(sample.track, sample.presentationTimeUs)) return
        if (firstPresentationTimeUs == null) firstPresentationTimeUs = sample.presentationTimeUs

        val flags = if (sample.isKeyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        info.set(0, sample.data.size, sample.presentationTimeUs, flags)
        try {
            muxer.writeSampleData(track, ByteBuffer.wrap(sample.data), info)
        } catch (e: IllegalStateException) {
            // 書き込みに失敗しても、録画のスレッドを止めずに残りの録画を続ける
            Log.w(TAG, "Failed to write a sample", e)
        }
    }

    /** 書き出しを終える。1 つもサンプルが無いなど、再生できるファイルにならなければ false */
    fun finish(): Boolean {
        val succeeded =
            try {
                muxer.stop()
                firstPresentationTimeUs != null
            } catch (e: IllegalStateException) {
                Log.e(TAG, "Failed to finish the video file", e)
                false
            }
        muxer.release()
        return succeeded
    }

    private companion object {
        const val TAG = "MuxerSink"
    }
}
