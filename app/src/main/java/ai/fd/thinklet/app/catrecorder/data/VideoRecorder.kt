package ai.fd.thinklet.app.catrecorder.data

sealed interface RecordingResult {
    data class Success(
        val outputUri: String,
    ) : RecordingResult

    data class Failure(
        val errorCode: Int,
    ) : RecordingResult
}

interface VideoRecorder {
    /** 保存先の準備などディスク I/O を伴うため suspend とする */
    suspend fun start(onFinalized: (RecordingResult) -> Unit)

    fun stop()
}
