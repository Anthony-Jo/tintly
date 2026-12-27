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

// iOS 쪽 AndroidTintlyApp.kt. platform.* 패키지는 애플의 프레임워크를 Kotlin에서 부르는 것으로,
// Kotlin/Native가 Objective-C 헤더를 읽어 자동으로 만들어 준다. 함수 이름도 애플 문서와 같다.

// BaseApplication의 startKoin에 해당한다. Swift의 TintlyApp.init()이 부른다.
/** Call once at launch, before [MainViewController]. */
fun initTintly(graphics: IosGraphics) {
    startKoin { modules(sharedModule, iosModule(graphics)) }
}

// UIViewController는 Activity나 Fragment처럼 화면 하나를 맡는 객체다. ComposeUIViewController { }가
// Activity의 setContent { }에 해당한다. Swift의 ComposeView가 이 함수를 불러 화면에 넣는다.
fun MainViewController(): UIViewController = ComposeUIViewController {
    TintlyTheme { IosTintlyApp() }
}

/** [TintlyApp] with the iOS camera permission and the Swift camera preview. */
@Composable
private fun IosTintlyApp() {
    val graphics = remember { KoinPlatform.getKoin().get<IosGraphics>() }
    var permission by remember { mutableStateOf(cameraPermission()) }

    // iOS는 권한 창을 앱마다 한 번만 띄운다. 거부한 뒤에는 설정 앱에서만 바꿀 수 있다.
    // 결과는 임의의 스레드로 오므로 메인 스레드로 옮긴다. dispatch_async(main)은 Handler(mainLooper).post와 같다.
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
            // 설정 앱의 Tintly 화면을 연다. ACTION_APPLICATION_DETAILS_SETTINGS 인텐트와 같다.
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

// checkSelfPermission에 해당한다. iOS는 "아직 묻지 않음"과 "거부됨"을 구분해서 알려 준다.
private fun cameraPermission(): PermissionStatus =
    when (AVCaptureDevice.authorizationStatusForMediaType(AVMediaTypeVideo)) {
        AVAuthorizationStatusAuthorized -> PermissionStatus.Granted
        AVAuthorizationStatusNotDetermined -> PermissionStatus.Requesting
        else -> PermissionStatus.Denied
    }
