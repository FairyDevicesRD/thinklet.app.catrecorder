package ai.fd.thinklet.app.catrecorder.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingCooldownTest {
    private val cooldown = RecordingCooldown()

    @Test
    fun isNotActive_initially() {
        assertFalse(cooldown.isActive(nowMillis = 0L))
    }

    @Test
    fun isActive_untilDurationElapses() {
        cooldown.start(nowMillis = 1_000L, durationMillis = 30_000L)

        assertTrue(cooldown.isActive(nowMillis = 1_000L))
        assertTrue(cooldown.isActive(nowMillis = 30_999L))
    }

    @Test
    fun isNotActive_afterDurationElapses() {
        cooldown.start(nowMillis = 1_000L, durationMillis = 30_000L)

        assertFalse(cooldown.isActive(nowMillis = 31_000L))
    }

    @Test
    fun restarting_extendsCooldownFromTheLaterStart() {
        cooldown.start(nowMillis = 0L, durationMillis = 30_000L)

        cooldown.start(nowMillis = 20_000L, durationMillis = 30_000L)

        assertTrue(cooldown.isActive(nowMillis = 49_999L))
    }

    @Test
    fun shorterCooldown_doesNotCutLongerOneShort() {
        // 手で止めた直後（30 秒）に録画の完了（10 秒）が重なっても、長いほうが残る
        cooldown.start(nowMillis = 0L, durationMillis = 30_000L)

        cooldown.start(nowMillis = 1_000L, durationMillis = 10_000L)

        assertTrue(cooldown.isActive(nowMillis = 29_999L))
        assertFalse(cooldown.isActive(nowMillis = 30_000L))
    }

    @Test
    fun zeroDuration_isNotActive() {
        cooldown.start(nowMillis = 1_000L, durationMillis = 0L)

        assertFalse(cooldown.isActive(nowMillis = 1_000L))
    }

    @Test
    fun remainingMillis_isZero_whenNotActive() {
        assertEquals(0L, cooldown.remainingMillis(nowMillis = 0L))
    }

    @Test
    fun remainingMillis_countsDownToTheEnd() {
        cooldown.start(nowMillis = 1_000L, durationMillis = 30_000L)

        assertEquals(30_000L, cooldown.remainingMillis(nowMillis = 1_000L))
        assertEquals(1L, cooldown.remainingMillis(nowMillis = 30_999L))
        assertEquals(0L, cooldown.remainingMillis(nowMillis = 31_000L))
    }
}
