package ai.fd.thinklet.app.catrecorder.data.camera

import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * 録画ファイルの保存先（`Movies/CatRecorder/cat-video-<日時>.mp4`）。
 *
 * Android 9 以前の MediaStore は [displayName] から保存先を決めず `/video/<数字>.3gp` を割り当てるため、
 * [absolutePath] で保存先を明示する。Android 10 以降は [relativePath] と [displayName] で決まる。
 */
data class VideoOutputLocation(
    val displayName: String,
    val relativePath: String,
    val absolutePath: String?,
) {
    companion object {
        private const val FILENAME_FORMAT = "yyyy-MM-dd-HH-mm-ss-SSS"
        private const val RELATIVE_PATH = "Movies/CatRecorder"

        /** `MediaStore.MediaColumns.RELATIVE_PATH` が使えるようになる Android 10（API 29） */
        private const val SDK_WITH_RELATIVE_PATH = 29

        fun create(
            timeMillis: Long,
            timeZone: TimeZone,
            sdkInt: Int,
            externalStorageDir: String,
        ): VideoOutputLocation {
            val format = SimpleDateFormat(FILENAME_FORMAT, Locale.US).apply { this.timeZone = timeZone }
            val displayName = "cat-video-${format.format(timeMillis)}.mp4"
            return VideoOutputLocation(
                displayName = displayName,
                relativePath = RELATIVE_PATH,
                absolutePath =
                    if (sdkInt < SDK_WITH_RELATIVE_PATH) {
                        File(File(externalStorageDir, RELATIVE_PATH), displayName).path
                    } else {
                        null
                    },
            )
        }
    }
}
