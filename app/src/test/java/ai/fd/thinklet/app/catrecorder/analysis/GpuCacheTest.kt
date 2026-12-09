package ai.fd.thinklet.app.catrecorder.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class GpuCacheTest {
    @Test
    fun staleGpuCacheFiles_areFilesOfOtherCacheKeys() {
        val names =
            listOf(
                "yolo26n_float16-100_mldrift_program_cache.bin",
                "yolo26n_float16-200_mldrift_program_cache.bin",
                "yolo26n_float16-2000_mldrift_program_cache.bin",
            )

        // アプリを更新する前のキャッシュは使わないので消す
        assertEquals(
            listOf(
                "yolo26n_float16-100_mldrift_program_cache.bin",
                "yolo26n_float16-2000_mldrift_program_cache.bin",
            ),
            staleGpuCacheFiles(names, cacheKey = "yolo26n_float16-200"),
        )
    }
}
