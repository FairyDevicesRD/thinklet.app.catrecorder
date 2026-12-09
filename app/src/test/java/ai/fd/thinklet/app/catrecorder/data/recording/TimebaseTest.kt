package ai.fd.thinklet.app.catrecorder.data.recording

import android.hardware.camera2.CameraMetadata
import org.junit.Assert.assertEquals
import org.junit.Test

class TimebaseTest {
    @Test
    fun uptimeTimestamp_isKeptAsIs() {
        val converted =
            Timebase.toUptimeNanos(
                timestampNanos = 1_000_000_000L,
                clock = FrameClock.UPTIME,
                nowUptimeNanos = 1_010_000_000L,
                nowRealtimeNanos = 9_010_000_000L,
            )

        assertEquals(1_000_000_000L, converted)
    }

    @Test
    fun realtimeTimestamp_isConvertedToUptime() {
        val converted =
            Timebase.toUptimeNanos(
                timestampNanos = 9_000_000_000L,
                clock = FrameClock.REALTIME,
                nowUptimeNanos = 1_010_000_000L,
                nowRealtimeNanos = 9_010_000_000L,
            )

        assertEquals(1_000_000_000L, converted)
    }

    @Test
    fun realtimeTimestamp_followsTheGapAfterSleep_evenIfClocksWereEqualAtFirst() {
        // 起動後まだスリープしていないと 2 つの時計は同じ値になり、時刻を比べても基準を見分けられない
        val beforeSleep =
            Timebase.toUptimeNanos(
                timestampNanos = 1_000_000_000L,
                clock = FrameClock.REALTIME,
                nowUptimeNanos = 1_050_000_000L,
                nowRealtimeNanos = 1_050_000_000L,
            )
        // 10 秒スリープすると、elapsedRealtime だけが 10 秒進む
        val afterSleep =
            Timebase.toUptimeNanos(
                timestampNanos = 12_000_000_000L,
                clock = FrameClock.REALTIME,
                nowUptimeNanos = 2_050_000_000L,
                nowRealtimeNanos = 12_050_000_000L,
            )

        assertEquals(1_000_000_000L, beforeSleep)
        assertEquals(2_000_000_000L, afterSleep)
    }

    @Test
    fun cameraDeclaringRealtime_usesRealtimeClock() {
        assertEquals(FrameClock.REALTIME, FrameClock.fromTimestampSource(CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME))
    }

    @Test
    fun cameraDeclaringUnknown_usesUptimeClock() {
        // UNKNOWN のカメラの時刻は、スリープ中に止まる System.nanoTime と同じ基準で刻まれる
        assertEquals(FrameClock.UPTIME, FrameClock.fromTimestampSource(CameraMetadata.SENSOR_INFO_TIMESTAMP_SOURCE_UNKNOWN))
    }

    @Test
    fun cameraWithoutDeclaration_usesUptimeClock() {
        assertEquals(FrameClock.UPTIME, FrameClock.fromTimestampSource(null))
    }
}
