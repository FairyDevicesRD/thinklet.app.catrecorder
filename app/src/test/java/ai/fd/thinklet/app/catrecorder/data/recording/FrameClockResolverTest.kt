package ai.fd.thinklet.app.catrecorder.data.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameClockResolverTest {
    @Test
    fun uptimeFrames_areDetected_evenIfCameraDeclaresRealtime() {
        // Android 13 以降などでは、センサーが REALTIME でもエンコーダのサーフェスには System.nanoTime 基準で届く
        val resolver = FrameClockResolver(declared = FrameClock.REALTIME)

        val clock = resolver.resolve(timestampNanos = 1_000_000_000L, nowUptimeNanos = 1_100_000_000L, nowRealtimeNanos = SLEPT_10S)

        assertEquals(FrameClock.UPTIME, clock)
    }

    @Test
    fun realtimeFrames_areDetected_evenIfCameraDeclaresUptime() {
        val resolver = FrameClockResolver(declared = FrameClock.UPTIME)

        val clock = resolver.resolve(timestampNanos = 11_000_000_000L, nowUptimeNanos = 1_100_000_000L, nowRealtimeNanos = SLEPT_10S)

        assertEquals(FrameClock.REALTIME, clock)
    }

    @Test
    fun declaredClock_isUsed_whileClocksAreTooCloseToTell() {
        // 起動後ほとんどスリープしていないと 2 つの時計の差が小さく、フレームの時刻からは見分けられない
        val resolver = FrameClockResolver(declared = FrameClock.REALTIME)

        val clock = resolver.resolve(timestampNanos = 1_000_000_000L, nowUptimeNanos = 1_100_000_000L, nowRealtimeNanos = 1_400_000_000L)

        assertEquals(FrameClock.REALTIME, clock)
    }

    @Test
    fun clock_isKept_forTheRestOfTheConnection() {
        val resolver = FrameClockResolver(declared = FrameClock.REALTIME)
        resolver.resolve(timestampNanos = 1_000_000_000L, nowUptimeNanos = 1_100_000_000L, nowRealtimeNanos = SLEPT_10S)

        // 出力が遅れて届いても、接続の途中で基準は変えない
        val clock = resolver.resolve(timestampNanos = 10_900_000_000L, nowUptimeNanos = 1_200_000_000L, nowRealtimeNanos = 11_200_000_000L)

        assertEquals(FrameClock.UPTIME, clock)
    }

    @Test
    fun clock_isDecidedAgain_afterReconnecting() {
        // 画面を離れている間はカメラが外れて端末がスリープでき、時計の差が変わる
        val resolver = FrameClockResolver(declared = FrameClock.REALTIME)
        resolver.resolve(timestampNanos = 1_000_000_000L, nowUptimeNanos = 1_100_000_000L, nowRealtimeNanos = 1_100_000_000L)

        resolver.reset()
        val clock = resolver.resolve(timestampNanos = 2_000_000_000L, nowUptimeNanos = 2_100_000_000L, nowRealtimeNanos = 12_100_000_000L)

        assertEquals(FrameClock.UPTIME, clock)
    }

    private companion object {
        /** 10 秒スリープした後の elapsedRealtime（uptime の 1.1 秒に対して 10 秒進んでいる） */
        const val SLEPT_10S = 11_100_000_000L
    }
}
