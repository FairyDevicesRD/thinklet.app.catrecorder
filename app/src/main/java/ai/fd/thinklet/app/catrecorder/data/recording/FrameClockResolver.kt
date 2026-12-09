package ai.fd.thinklet.app.catrecorder.data.recording

import kotlin.math.abs

/**
 * エンコーダの入力サーフェスに届くフレーム時刻の基準を、カメラにつなぐたびに最初のフレームで決める。
 *
 * センサーが宣言する基準（[declared]）と、エンコーダのサーフェスに届く時刻の基準は一致するとは限らない
 * （Android 13 以降は MediaCodec のサーフェスには既定で `System.nanoTime` 基準で届く）。
 * そこで 2 つの時計の差が十分あるときはフレームの時刻がどちらに近いかで決め、差が小さく見分けられないときだけ宣言を使う。
 * 差が小さいときに宣言が外れても、ずれは差（[AMBIGUOUS_GAP_NANOS] 未満）にとどまる。
 * スレッド安全ではないので、同じスレッドから呼び出すこと。
 */
class FrameClockResolver(
    @Volatile var declared: FrameClock,
) {
    private var resolved: FrameClock? = null

    /** 接続中は最初に決めた基準を返し続ける。途中で入れ替わると時刻が前後するため */
    fun resolve(
        timestampNanos: Long,
        nowUptimeNanos: Long,
        nowRealtimeNanos: Long,
    ): FrameClock = resolved ?: detect(timestampNanos, nowUptimeNanos, nowRealtimeNanos).also { resolved = it }

    /** カメラにつなぎ直した。カメラが外れている間にスリープすると時計の差が変わるため、次のフレームで決め直す */
    fun reset() {
        resolved = null
    }

    private fun detect(
        timestampNanos: Long,
        nowUptimeNanos: Long,
        nowRealtimeNanos: Long,
    ): FrameClock {
        if (nowRealtimeNanos - nowUptimeNanos < AMBIGUOUS_GAP_NANOS) return declared
        return if (abs(timestampNanos - nowRealtimeNanos) < abs(timestampNanos - nowUptimeNanos)) {
            FrameClock.REALTIME
        } else {
            FrameClock.UPTIME
        }
    }

    private companion object {
        /** フレームが届くまでの遅れ（数百ミリ秒）より十分大きくとる */
        const val AMBIGUOUS_GAP_NANOS = 1_000_000_000L
    }
}
