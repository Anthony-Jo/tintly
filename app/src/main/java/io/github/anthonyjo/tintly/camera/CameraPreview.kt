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

/** Lets the screen talk to the renderer that [CameraPreview] owns. */
class PreviewController {
    internal var renderer: FilterRenderer? = null
        set(value) {
            field = value
            value?.setPickerVisible(pickerVisible)
        }

    private var pickerVisible = true

    /** Thumbnails are only rendered while the filter picker is on screen. */
    fun setPickerVisible(visible: Boolean) {
        pickerVisible = visible
        renderer?.setPickerVisible(visible)
    }

    /** False when no preview is attached. */
    fun capture(): Boolean {
        val target = renderer ?: return false
        target.requestCapture()
        return true
    }
}

/**
 * CameraX preview drawn through [FilterRenderer] in a [GLSurfaceView], hosted in Compose.
 * Rebinds the camera when [facing] changes and on every resume (the GL context is recreated
 * after a pause, so the camera needs a fresh surface).
 */
@Composable
fun CameraPreview(
    facing: CameraFacing,
    filterId: String,
    controller: PreviewController,
    callbacks: FilterRenderer.Callbacks,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val glView = remember { GLSurfaceView(context) }
    val renderer = remember {
        FilterRenderer(glView, callbacks).also {
            glView.setEGLContextClientVersion(3)
            glView.setRenderer(it)
            glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    var resumeCount by remember { mutableIntStateOf(0) }

    DisposableEffect(controller, renderer) {
        controller.renderer = renderer
        onDispose { controller.renderer = null }
    }

    LaunchedEffect(renderer, filterId) { renderer.setFilter(filterId) }

    DisposableEffect(lifecycleOwner, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    renderer.setInForeground(true)
                    glView.onResume()
                    resumeCount++
                }
                Lifecycle.Event.ON_PAUSE -> {
                    renderer.setInForeground(false)
                    glView.onPause()
                    renderer.onContextLost()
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

    LaunchedEffect(facing, resumeCount) {
        if (resumeCount == 0) return@LaunchedEffect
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

const val PREVIEW_ASPECT_WIDTH = 3
const val PREVIEW_ASPECT_HEIGHT = 4
