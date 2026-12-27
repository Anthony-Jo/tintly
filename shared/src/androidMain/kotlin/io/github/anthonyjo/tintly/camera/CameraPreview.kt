package io.github.anthonyjo.tintly.camera

import android.content.Context
import android.opengl.GLSurfaceView
import android.util.Log
import android.util.Rational
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.anthonyjo.tintly.filter.CameraFacing

/**
 * CameraX preview drawn through [FilterRenderer] in a [GLSurfaceView], hosted in Compose.
 * The GL context is kept across a pause where the device allows it; CameraX then reopens the camera
 * on the same surface by itself. The camera is bound again when [facing] changes, or when the
 * context was lost after all and the old surface with it.
 */
@Composable
fun CameraPreview(
    facing: CameraFacing,
    filterId: String,
    controller: PreviewController,
    callbacks: PreviewCallbacks,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glView = remember { GLSurfaceView(context) }
    var contextLosses by remember { mutableIntStateOf(0) }
    val renderer = remember {
        FilterRenderer(glView, callbacks, onSurfaceLost = { glView.post { contextLosses++ } }).also {
            glView.preserveEGLContextOnPause = true
            glView.setEGLContextClientVersion(3)
            glView.setRenderer(it)
            glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }

    DisposableEffect(controller, renderer) {
        controller.attach(renderer::requestCapture)
        onDispose { controller.detach() }
    }

    LaunchedEffect(renderer, filterId) { renderer.setFilter(filterId) }

    DisposableEffect(lifecycleOwner, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    renderer.onResumed()
                    glView.onResume()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    renderer.onPausing()
                    glView.onPause()
                    renderer.onPaused()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            renderer.release()
        }
    }

    LaunchedEffect(facing, contextLosses) {
        val provider = ProcessCameraProvider.awaitInstance(context)
        bindPreview(context, provider, lifecycleOwner, facing, renderer, glView)
    }

    AndroidView(factory = { glView }, modifier = modifier)
}

private fun bindPreview(
    context: Context,
    provider: ProcessCameraProvider,
    owner: LifecycleOwner,
    facing: CameraFacing,
    renderer: FilterRenderer,
    view: GLSurfaceView,
) {
    val preview = Preview.Builder().build().also { it.setSurfaceProvider(renderer.surfaceProvider) }
    val selector = when (facing) {
        CameraFacing.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
        CameraFacing.BACK -> CameraSelector.DEFAULT_BACK_CAMERA
    }
    // Same crop as stage 1: the 3:4 preview area, in the current display rotation.
    val viewPort = ViewPort.Builder(
        Rational(PREVIEW_ASPECT_WIDTH, PREVIEW_ASPECT_HEIGHT),
        view.display?.rotation ?: Surface.ROTATION_0,
    ).build()
    val group = UseCaseGroup.Builder().addUseCase(preview).setViewPort(viewPort).build()
    try {
        provider.unbindAll()
        provider.bindToLifecycle(owner, selector, group)
    } catch (error: Exception) {
        Log.e("CameraPreview", "Binding ${facing.name} camera failed on ${context.packageName}", error)
    }
}
