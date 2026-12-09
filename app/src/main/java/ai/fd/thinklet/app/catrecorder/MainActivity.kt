package ai.fd.thinklet.app.catrecorder

import ai.fd.thinklet.app.catrecorder.ui.CameraScreen
import ai.fd.thinklet.app.catrecorder.ui.theme.CatRecorderTheme
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var hasPermissions by remember { mutableStateOf(checkPermissions()) }

            val requestPermissionsLauncher =
                rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    hasPermissions = checkPermissions()
                }

            LaunchedEffect(Unit) {
                if (!hasPermissions) {
                    requestPermissionsLauncher.launch(AppPermissions.permissionsToRequest(Build.VERSION.SDK_INT).toTypedArray())
                }
            }

            CatRecorderTheme {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasPermissions) {
                        CameraScreen(modifier = Modifier.fillMaxSize())
                    } else {
                        Text("Camera permission is required")
                    }
                }
            }
        }
    }

    private fun checkPermissions(): Boolean =
        AppPermissions.canStart(Build.VERSION.SDK_INT) {
            ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
        }
}
