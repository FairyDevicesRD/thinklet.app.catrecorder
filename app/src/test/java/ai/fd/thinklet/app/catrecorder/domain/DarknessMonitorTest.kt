package ai.fd.thinklet.app.catrecorder.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DarknessMonitorTest {
    private val policy = DarknessPolicy(darkLuma = 30.0, brightLuma = 50.0, dormantAfterMillis = 30_000L)
    private val monitor = DarknessMonitor(policy)

    private val dark = 10.0
    private val dim = 40.0
    private val bright = 100.0

    @Test
    fun isActive_initially() {
        assertFalse(monitor.isDormant)
    }

    @Test
    fun staysActive_whileBright() {
        assertFalse(monitor.update(luma = bright, nowMillis = 0L, isRecording = false))
        assertFalse(monitor.update(luma = bright, nowMillis = 60_000L, isRecording = false))
    }

    @Test
    fun staysActive_untilDarkHasLastedLongEnough() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = false)

        assertFalse(monitor.update(luma = dark, nowMillis = 29_999L, isRecording = false))
    }

    @Test
    fun becomesDormant_whenDarkHasLastedLongEnough() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = false)

        assertTrue(monitor.update(luma = dark, nowMillis = 30_000L, isRecording = false))
        assertTrue(monitor.isDormant)
    }

    @Test
    fun darkPeriod_isReset_whenItGetsBrighterThanDarkLuma() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = false)
        monitor.update(luma = dim, nowMillis = 20_000L, isRecording = false)
        monitor.update(luma = dark, nowMillis = 25_000L, isRecording = false)

        assertFalse(monitor.update(luma = dark, nowMillis = 50_000L, isRecording = false))
        assertTrue(monitor.update(luma = dark, nowMillis = 55_000L, isRecording = false))
    }

    @Test
    fun staysActive_whileRecording_becauseRecordingShouldNotBeCutOff() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = true)

        assertFalse(monitor.update(luma = dark, nowMillis = 60_000L, isRecording = true))
    }

    @Test
    fun becomesDormant_rightAfterRecording_whenItHasBeenDarkLongEnough() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = true)
        monitor.update(luma = dark, nowMillis = 60_000L, isRecording = true)

        assertTrue(monitor.update(luma = dark, nowMillis = 61_000L, isRecording = false))
    }

    @Test
    fun staysDormant_whileNotBrighterThanBrightLuma() {
        becomeDormant()

        assertTrue(monitor.update(luma = dim, nowMillis = 40_000L, isRecording = false))
        assertTrue(monitor.update(luma = 50.0, nowMillis = 41_000L, isRecording = false))
    }

    @Test
    fun becomesActive_asSoonAsItGetsBrighterThanBrightLuma() {
        becomeDormant()

        assertFalse(monitor.update(luma = bright, nowMillis = 40_000L, isRecording = false))
        assertFalse(monitor.isDormant)
    }

    @Test
    fun needsDarkToLastAgain_afterBecomingActive() {
        becomeDormant()
        monitor.update(luma = bright, nowMillis = 40_000L, isRecording = false)
        monitor.update(luma = dark, nowMillis = 41_000L, isRecording = false)

        assertFalse(monitor.update(luma = dark, nowMillis = 70_999L, isRecording = false))
        assertTrue(monitor.update(luma = dark, nowMillis = 71_000L, isRecording = false))
    }

    private fun becomeDormant() {
        monitor.update(luma = dark, nowMillis = 0L, isRecording = false)
        monitor.update(luma = dark, nowMillis = 30_000L, isRecording = false)
    }
}
