package ai.fd.thinklet.app.catrecorder.data

/** 録画の開始・終了を、画面を見なくても音で分かるようにする */
enum class RecordingSound {
    Start,
    Stop,
}

interface SoundPlayer {
    fun play(sound: RecordingSound)
}
