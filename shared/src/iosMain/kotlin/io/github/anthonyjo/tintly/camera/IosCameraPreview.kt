package io.github.anthonyjo.tintly.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.data.toByteArray
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.FrameStats
import platform.Foundation.NSData

/** The Swift camera view inside Compose. The camera runs only while the app is in the foreground. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun IosCameraPreview(
    graphics: IosGraphics,
    facing: CameraFacing,
    filterId: String,
    controller: PreviewController,
    callbacks: PreviewCallbacks,
    modifier: Modifier,
) {
    val engine = remember(graphics, callbacks) {
        graphics.createCamera(object : IosCameraListener {
            override fun onFrameStats(summary: FrameStats.Summary) = callbacks.onFrameStats(summary)

            override fun onPhoto(bgraTopDown: NSData, width: Int, height: Int) =
                callbacks.onFrameCaptured(CapturedFrame(width, height, bgraTopDown.toByteArray(), CapturedFrame.PixelOrder.BGRA))

            override fun onPhotoFailed(reason: String) = callbacks.onCaptureFailed(IllegalStateException(reason))
        })
    }

    DisposableEffect(controller, engine) {
        controller.attach(engine::capture)
        onDispose { controller.detach() }
    }

    LaunchedEffect(engine, filterId) { engine.setFilter(filterId) }

    LifecycleResumeEffect(engine, facing) {
        engine.start(front = facing == CameraFacing.FRONT)
        onPauseOrDispose { engine.stop() }
    }

    UIKitView(
        factory = { engine.view },
        modifier = modifier,
        // Touches belong to the Compose controls on top of the picture.
        properties = UIKitInteropProperties(interactionMode = null),
    )
}
