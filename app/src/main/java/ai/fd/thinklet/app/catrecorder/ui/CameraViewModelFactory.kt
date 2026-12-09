package ai.fd.thinklet.app.catrecorder.ui

import ai.fd.thinklet.app.catrecorder.data.SoundPoolSoundPlayer
import ai.fd.thinklet.app.catrecorder.data.camera.CameraSession
import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

fun cameraViewModelFactory(
    context: Context,
    session: CameraSession,
): ViewModelProvider.Factory =
    viewModelFactory {
        initializer {
            val soundPlayer = SoundPoolSoundPlayer(context)
            CameraViewModel(
                videoRecorder = session.videoRecorder,
                soundPlayer = soundPlayer,
            ).apply { addCloseable(soundPlayer) }
        }
    }
