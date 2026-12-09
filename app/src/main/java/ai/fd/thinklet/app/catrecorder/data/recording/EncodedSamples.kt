package ai.fd.thinklet.app.catrecorder.data.recording

import android.media.MediaCodec
import java.nio.ByteBuffer

/** エンコーダの出力バッファはすぐ返す必要があるため、プリロールとして保持できるよう中身をコピーする */
internal fun ByteBuffer.toEncodedSample(
    track: Track,
    info: MediaCodec.BufferInfo,
): EncodedSample {
    val data = ByteArray(info.size)
    position(info.offset)
    limit(info.offset + info.size)
    get(data)
    return EncodedSample(
        track = track,
        data = data,
        presentationTimeUs = info.presentationTimeUs,
        isKeyFrame = info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0,
    )
}
