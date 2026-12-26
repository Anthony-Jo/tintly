package io.github.anthonyjo.tintly.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.anthonyjo.tintly.ui.theme.TintlyTheme
import org.koin.androidx.viewmodel.ext.android.viewModel

/** The only Activity: splash (SplashScreen API) then the Compose camera screen. */
class MainActivity : ComponentActivity() {

    private val viewModel: CameraViewModel by viewModel()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !viewModel.uiState.value.isLoaded }
        enableEdgeToEdge()
        setContent {
            TintlyTheme {
                AndroidTintlyApp(viewModel = viewModel, onClose = ::finish)
            }
        }
    }
}
