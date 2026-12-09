package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchableEngineTest {
    private class FakeEngine(
        override val name: String,
        private val output: Float,
    ) : InferenceEngine {
        var runCount = 0
        var closed = false

        override fun run(input: FloatArray): FloatArray {
            check(!closed) { "$name is closed" }
            runCount++
            return floatArrayOf(output)
        }

        override fun close() {
            closed = true
        }
    }

    @Test
    fun run_usesInitialEngine_untilAnotherEngineIsOffered() {
        val cpu = FakeEngine("CPU", 1f)
        val engine = SwitchableEngine(cpu)

        assertArrayEquals(floatArrayOf(1f), engine.run(FloatArray(0)), 0f)
        assertEquals("CPU", engine.name)
        assertEquals(1, cpu.runCount)
    }

    @Test
    fun run_switchesToOfferedEngine_andClosesPreviousOne() {
        val cpu = FakeEngine("CPU", 1f)
        val gpu = FakeEngine("GPU", 2f)
        val engine = SwitchableEngine(cpu)

        engine.offer(gpu)
        // 切り替えは推論を呼ぶスレッドで、次の推論の直前に行う
        assertFalse(cpu.closed)
        assertEquals("CPU", engine.name)

        assertArrayEquals(floatArrayOf(2f), engine.run(FloatArray(0)), 0f)
        assertEquals("GPU", engine.name)
        assertTrue(cpu.closed)
        assertEquals(0, cpu.runCount)
    }

    @Test
    fun close_closesCurrentAndPendingEngines() {
        val cpu = FakeEngine("CPU", 1f)
        val gpu = FakeEngine("GPU", 2f)
        val engine = SwitchableEngine(cpu)
        engine.offer(gpu)

        engine.close()

        assertTrue(cpu.closed)
        assertTrue(gpu.closed)
    }

    @Test
    fun offer_closesEngineImmediately_whenAlreadyClosed() {
        // GPU の初期化が終わる前に画面を閉じた場合
        val engine = SwitchableEngine(FakeEngine("CPU", 1f))
        engine.close()
        val gpu = FakeEngine("GPU", 2f)

        engine.offer(gpu)

        assertTrue(gpu.closed)
    }

    @Test
    fun close_isIdempotent() {
        val cpu = FakeEngine("CPU", 1f)
        val engine = SwitchableEngine(cpu)

        engine.close()
        engine.close()

        assertTrue(cpu.closed)
    }
}
