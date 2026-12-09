package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpuOptionsTest {
    private val options = gpuOptions(serializationDir = "/cache/litert_gpu", cacheKey = "yolo26n_float16-200")

    @Test
    fun gpuOptions_keepsDefaultPriority_forFasterInference() {
        // 録画は OpenGL を通さないので GPU を取り合わない。優先度を下げると推論が約 0.5 秒から約 1.3 秒に遅くなる
        assertNull(options.priority)
    }

    @Test
    fun gpuOptions_serializesCompiledProgram_withCacheKey() {
        assertEquals("/cache/litert_gpu", options.serializationDir)
        assertEquals("yolo26n_float16-200", options.modelCacheKey)
        assertTrue(options.serializeProgramCache == true)
        assertTrue(options.serializeExternalTensors == true)
    }
}
