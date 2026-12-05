package io.github.anthonyjo.tintly.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import dagger.hilt.android.AndroidEntryPoint
import io.github.anthonyjo.tintly.ui.theme.TintlyTheme

/** The only Activity: splash (SplashScreen API) then the Compose camera screen. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: CameraViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !viewModel.uiState.value.isLoaded }
        enableEdgeToEdge()
        setContent {
            TintlyTheme {
                TintlyApp(viewModel = viewModel, onClose = ::finish)
            }
        }
    }
}
