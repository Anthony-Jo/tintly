package io.github.anthonyjo.tintly

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.anthonyjo.tintly.camera.CameraPreviewSlot
import io.github.anthonyjo.tintly.camera.IosCameraPreview
import io.github.anthonyjo.tintly.camera.IosGraphics
import io.github.anthonyjo.tintly.di.iosModule
import io.github.anthonyjo.tintly.di.sharedModule
import io.github.anthonyjo.tintly.resources.Res
import io.github.anthonyjo.tintly.resources.capture_saved_ios
import io.github.anthonyjo.tintly.ui.PermissionStatus
import io.github.anthonyjo.tintly.ui.TintlyApp
import io.github.anthonyjo.tintly.ui.theme.TintlyTheme
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.context.startKoin
import org.koin.mp.KoinPlatform
import platform.AVFoundation.AVAuthorizationStatusAuthorized
import platform.AVFoundation.AVAuthorizationStatusNotDetermined
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.authorizationStatusForMediaType
import platform.AVFoundation.requestAccessForMediaType
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** Call once at launch, before [MainViewController]. */
fun initTintly(graphics: IosGraphics) {
    startKoin { modules(sharedModule, iosModule(graphics)) }
}

fun MainViewController(): UIViewController = ComposeUIViewController {
    TintlyTheme { IosTintlyApp() }
}

/** [TintlyApp] with the iOS camera permission and the Swift camera preview. */
@Composable
private fun IosTintlyApp() {
    val graphics = remember { KoinPlatform.getKoin().get<IosGraphics>() }
    var permission by remember { mutableStateOf(cameraPermission()) }

    LaunchedEffect(Unit) {
        if (permission == PermissionStatus.Requesting) {
            AVCaptureDevice.requestAccessForMediaType(AVMediaTypeVideo) { _ ->
                dispatch_async(dispatch_get_main_queue()) { permission = cameraPermission() }
            }
        }
    }
    // Coming back from the Settings app.
    LifecycleResumeEffect(Unit) {
        permission = cameraPermission()
        onPauseOrDispose { }
    }

    TintlyApp(
        viewModel = koinViewModel(),
        permission = permission,
        onOpenSettings = {
            NSURL.URLWithString(UIApplicationOpenSettingsURLString)?.let {
                UIApplication.sharedApplication.openURL(it, options = emptyMap<Any?, Any>(), completionHandler = null)
            }
        },
        savedMessage = Res.string.capture_saved_ios,
        onClose = null, // iOS apps do not close themselves.
        preview = remember(graphics) {
            CameraPreviewSlot { facing, filterId, controller, callbacks, modifier ->
                IosCameraPreview(graphics, facing, filterId, controller, callbacks, modifier)
            }
        },
    )
}

private fun cameraPermission(): PermissionStatus =
    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> PermissionStatus.Granted
        AVAuthorizationStatusNotDetermined -> PermissionStatus.Requesting
        else -> PermissionStatus.Denied
    }
