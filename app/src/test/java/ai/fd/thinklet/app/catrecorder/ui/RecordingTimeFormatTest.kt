package ai.fd.thinklet.app.catrecorder.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingTimeFormatTest {
    @Test
    fun formatsZeroAsZeroMinutesZeroSeconds() {
        assertEquals("00:00", formatMinutesSeconds(0L))
    }

    @Test
    fun truncatesToWholeSeconds() {
        assertEquals("00:12", formatMinutesSeconds(12_999L))
    }

    @Test
    fun carriesSecondsIntoMinutes() {
        assertEquals("01:00", formatMinutesSeconds(60_000L))
        assertEquals("02:05", formatMinutesSeconds(125_000L))
    }

    @Test
    fun keepsMinutesBeyondTwoDigits() {
        assertEquals("100:00", formatMinutesSeconds(6_000_000L))
    }

    @Test
    fun clampsNegativeToZero() {
        assertEquals("00:00", formatMinutesSeconds(-1_000L))
    }
}
