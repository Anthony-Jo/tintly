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
 * Rebinds the camera when [facing] changes and on every resume (the GL context is recreated
 * after a pause, so the camera needs a fresh surface).
 *
 * 프레임이 지나가는 길: CameraX → [Surface] → SurfaceTexture → OES 텍스처 → 필터 셰이더 → 화면.
 * CameraX의 PreviewView를 쓰지 않는 것은 중간에 셰이더를 끼워 넣어야 하기 때문이다.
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
    val renderer = remember {
        FilterRenderer(glView, callbacks).also {
            // 셰이더는 ES 2.0 문법이지만, 촬영에 쓰는 PBO와 펜스(FrameReadback)가 ES 3.0부터 있다.
            glView.setEGLContextClientVersion(3)
            glView.setRenderer(it)
            glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    var resumeCount by remember { mutableIntStateOf(0) }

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
                    resumeCount++
                }
                // 순서가 중요하다. 복사 중인 GPU 메모리를 먼저 놓고, GL 스레드를 멈춘 뒤(onPause는 멈출 때까지 기다린다),
                // 사라진 컨텍스트의 핸들을 잊는다.
                Lifecycle.Event.ON_PAUSE -> {
                    renderer.onContextLosing()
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

    // resumeCount가 키에 있어 복귀할 때마다 다시 연결한다. 0은 아직 ON_RESUME이 오지 않았다는 뜻이다.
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
