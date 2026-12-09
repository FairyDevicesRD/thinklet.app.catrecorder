package ai.fd.thinklet.app.catrecorder.data.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.TimeZone

class VideoOutputLocationTest {
    private val tokyo = TimeZone.getTimeZone("Asia/Tokyo")

    // 2026-10-13T01:08:30.123+09:00
    private val recordedAt = 1_791_821_310_123L

    @Test
    fun displayName_isCatVideoWithTimestampAndMp4Extension() {
        val location = VideoOutputLocation.create(recordedAt, tokyo, sdkInt = 29, externalStorageDir = "/storage/emulated/0")

        assertEquals("cat-video-2026-10-13-01-08-30-123.mp4", location.displayName)
    }

    @Test
    fun relativePath_isCatRecorderFolderUnderMovies() {
        val location = VideoOutputLocation.create(recordedAt, tokyo, sdkInt = 29, externalStorageDir = "/storage/emulated/0")

        assertEquals("Movies/CatRecorder", location.relativePath)
    }

    @Test
    fun absolutePath_isNull_onAndroid10AndLater() {
        val location = VideoOutputLocation.create(recordedAt, tokyo, sdkInt = 29, externalStorageDir = "/storage/emulated/0")

        assertNull(location.absolutePath)
    }

    @Test
    fun absolutePath_pointsToMp4UnderMoviesCatRecorder_onAndroid9AndEarlier() {
        val location = VideoOutputLocation.create(recordedAt, tokyo, sdkInt = 28, externalStorageDir = "/storage/emulated/0")

        assertEquals(
            "/storage/emulated/0/Movies/CatRecorder/cat-video-2026-10-13-01-08-30-123.mp4",
            location.absolutePath,
        )
    }

    @Test
    fun absolutePath_hasNoDuplicateSeparator_whenExternalStorageDirEndsWithSlash() {
        val location = VideoOutputLocation.create(recordedAt, tokyo, sdkInt = 28, externalStorageDir = "/storage/emulated/0/")

        assertEquals(
            "/storage/emulated/0/Movies/CatRecorder/cat-video-2026-10-13-01-08-30-123.mp4",
            location.absolutePath,
        )
    }
}
