package ai.fd.thinklet.app.catrecorder.data.recording

import android.hardware.camera2.CameraMetadata

/** カメラのフレーム時刻の基準 */
enum class FrameClock {
    /** `SystemClock.elapsedRealtimeNanos`（スリープ中も進む） */
    REALTIME,

    /** `System.nanoTime`（スリープ中は止まる） */
    UPTIME,
    ;

    companion object {
        /**
         * カメラが宣言する時刻の基準（`CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE`）から決める。
         * UNKNOWN（と宣言がないとき）は `System.nanoTime` と同じ基準で刻まれる。
         * 出力先によっては宣言と違う基準で届くため、[FrameClockResolver] で届いた時刻から見分けられないときだけ使う。
         */
        fun fromTimestampSource(timestampSource: Int?): FrameClock =
            if (timestampSource == CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME) REALTIME else UPTIME
    }
}

/** 音声と時刻をそろえるため、カメラのフレーム時刻を `System.nanoTime` 基準に変換する */
object Timebase {
    fun toUptimeNanos(
        timestampNanos: Long,
        clock: FrameClock,
        nowUptimeNanos: Long,
        nowRealtimeNanos: Long,
    ): Long =
        when (clock) {
            FrameClock.REALTIME -> timestampNanos - (nowRealtimeNanos - nowUptimeNanos)
            FrameClock.UPTIME -> timestampNanos
        }
}
