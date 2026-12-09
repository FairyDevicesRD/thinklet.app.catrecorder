package ai.fd.thinklet.app.catrecorder.data

import ai.fd.thinklet.app.catrecorder.R
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/** アプリに同梱した効果音を鳴らす。端末の通知音の設定には左右されない */
class SoundPoolSoundPlayer(
    context: Context,
) : SoundPlayer,
    AutoCloseable {
    private val soundPool =
        SoundPool
            .Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()

    private val playback =
        LoadAwarePlayback { sampleId -> soundPool.play(sampleId, 1f, 1f, 1, 0, 1f) }

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            playback.onLoadComplete(sampleId, succeeded = status == 0)
        }
    }

    private val soundIds =
        mapOf(
            RecordingSound.Start to soundPool.load(context, R.raw.cat_record_start, 1),
            RecordingSound.Stop to soundPool.load(context, R.raw.cat_record_end, 1),
        )

    override fun play(sound: RecordingSound) {
        playback.request(soundIds.getValue(sound))
    }

    override fun close() {
        playback.close()
        soundPool.release()
    }

    private companion object {
        /** 終了音の直後に開始音を鳴らしても、終了音が途切れないようにする */
        const val MAX_STREAMS = 2
    }
}
