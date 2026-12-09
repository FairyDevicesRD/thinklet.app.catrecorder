package ai.fd.thinklet.app.catrecorder.data.recording

import android.graphics.Color
import android.os.Handler
import android.os.HandlerThread
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** 入力サーフェスにはカメラの代わりに Canvas で描く */
@RunWith(AndroidJUnit4::class)
class VideoEncoderTest {
    private val thread = HandlerThread("VideoEncoderTest").apply { start() }
    private val samples = LinkedBlockingQueue<EncodedSample>()
    private val encoder = VideoEncoder(320, 240, 30, Handler(thread.looper)) { samples.add(it) }

    @After
    fun tearDown() {
        encoder.release()
        thread.quitSafely()
    }

    @Test
    fun encodesFramesDrawnOnTheInputSurface() {
        drawFrames(10)

        assertNotNull(samples.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }

    @Test
    fun suspended_dropsFrames() {
        drawFrames(10)
        drainSamples()

        encoder.isSuspended = true
        drawFrames(10)

        assertTrue(drainSamples().isEmpty())
    }

    @Test
    fun resumed_startsWithKeyFrame() {
        // キーフレームの間隔（1 秒）の途中で止めて再開する
        drawFrames(45)
        drainSamples()
        encoder.isSuspended = true
        drawFrames(5)
        drainSamples()

        encoder.isSuspended = false
        drawFrames(10)

        val first = samples.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        assertNotNull(first)
        assertTrue(first!!.isKeyFrame)
    }

    private fun drawFrames(count: Int) {
        repeat(count) { i ->
            val canvas = encoder.inputSurface.lockHardwareCanvas()
            canvas.drawColor(if (i % 2 == 0) Color.RED else Color.BLUE)
            encoder.inputSurface.unlockCanvasAndPost(canvas)
            Thread.sleep(FRAME_INTERVAL_MILLIS)
        }
    }

    /** エンコード中のフレームが出きるのを待ってから、たまったサンプルを取り出す */
    private fun drainSamples(): List<EncodedSample> {
        Thread.sleep(DRAIN_MILLIS)
        return mutableListOf<EncodedSample>().also { samples.drainTo(it) }
    }

    private companion object {
        const val FRAME_INTERVAL_MILLIS = 33L
        const val DRAIN_MILLIS = 500L
        const val TIMEOUT_SECONDS = 2L
    }
}
