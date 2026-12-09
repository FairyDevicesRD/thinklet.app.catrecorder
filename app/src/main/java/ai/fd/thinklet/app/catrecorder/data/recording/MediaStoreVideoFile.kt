package ai.fd.thinklet.app.catrecorder.data.recording

import ai.fd.thinklet.app.catrecorder.data.camera.VideoOutputLocation
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.TimeZone

/**
 * 共有ストレージ（`Movies/CatRecorder`）に作る録画ファイル。ディスク I/O を伴うため、メインスレッド以外で扱うこと。
 *
 * Android 10 以降は書き終えるまで `IS_PENDING` で他のアプリから隠し、Android 9 以前は書き終えた後にメディアスキャンして
 * 長さなどの情報を MediaStore に反映する。
 */
class MediaStoreVideoFile private constructor(
    private val context: Context,
    val uri: Uri,
    private val absolutePath: String?,
    val descriptor: ParcelFileDescriptor,
) {
    /** 書き終えたファイルを他のアプリ（ギャラリーなど）から見えるようにする */
    fun publish() {
        descriptor.close()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            context.contentResolver.update(uri, values, null, null)
        } else {
            absolutePath?.let { MediaScannerConnection.scanFile(context, arrayOf(it), null, null) }
        }
    }

    /** 再生できるファイルにならなかったときに消す */
    fun delete() {
        descriptor.close()
        context.contentResolver.delete(uri, null, null)
    }

    companion object {
        private const val TAG = "MediaStoreVideoFile"

        @Throws(IOException::class)
        fun create(
            context: Context,
            timeMillis: Long,
        ): MediaStoreVideoFile {
            val location =
                VideoOutputLocation.create(
                    timeMillis = timeMillis,
                    timeZone = TimeZone.getDefault(),
                    sdkInt = Build.VERSION.SDK_INT,
                    externalStorageDir = externalStorageDir(),
                )
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, location.displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, location.relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    location.absolutePath?.let { path ->
                        ensureParentDirectory(File(path))
                        put(MediaStore.MediaColumns.DATA, path)
                    }
                }
            val resolver = context.contentResolver
            val uri =
                resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IOException("Failed to create a MediaStore entry")
            val descriptor =
                try {
                    resolver.openFileDescriptor(uri, "rw") ?: throw IOException("Failed to open $uri")
                } catch (e: IOException) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            return MediaStoreVideoFile(context, uri, location.absolutePath, descriptor)
        }

        /** Android 9 以前は MediaStore がフォルダを作らないため、保存先のフォルダを先に作っておく */
        private fun ensureParentDirectory(file: File) {
            val dir = file.parentFile ?: return
            if (!dir.isDirectory && !dir.mkdirs()) {
                Log.w(TAG, "Failed to create directory: $dir")
            }
        }

        /** Android 9 以前で保存先の絶対パスを組み立てるためにだけ使う */
        @Suppress("DEPRECATION")
        private fun externalStorageDir(): String = Environment.getExternalStorageDirectory().absolutePath
    }
}
