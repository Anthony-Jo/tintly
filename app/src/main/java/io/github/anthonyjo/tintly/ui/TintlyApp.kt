package io.github.anthonyjo.tintly.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.anthonyjo.tintly.camera.CameraPreview
import io.github.anthonyjo.tintly.camera.FilterRenderer
import io.github.anthonyjo.tintly.camera.PreviewController
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.filter.FrameStats

private val requiredPermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        arrayOf(Manifest.permission.CAMERA)
    } else {
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

private fun hasPermissions(context: Context) = requiredPermissions.all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/** Permission gate + camera screen wired to the ViewModel and the GL preview. */
@Composable
fun TintlyApp(viewModel: CameraViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var permission by rememberSaveable {
        mutableStateOf(if (hasPermissions(context)) PermissionStatus.Granted else PermissionStatus.Requesting)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permission = if (result.values.all { it }) PermissionStatus.Granted else PermissionStatus.Denied
    }
    LaunchedEffect(Unit) {
        if (permission == PermissionStatus.Requesting) launcher.launch(requiredPermissions)
    }
    // Coming back from the app's settings page.
    LifecycleResumeEffect(Unit) {
        if (permission == PermissionStatus.Denied && hasPermissions(context)) permission = PermissionStatus.Granted
        onPauseOrDispose { }
    }

    PermissionGate(
        status = permission,
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        },
        onClose = onClose,
    ) {
        if (!state.isLoaded) return@PermissionGate
        val controller = remember { PreviewController() }
        val callbacks = remember(viewModel) {
            object : FilterRenderer.Callbacks {
                override fun onFrameStats(summary: FrameStats.Summary) =
                    viewModel.onFrameStats(summary.fps, summary.avgFrameMs)

                override fun onFrameCaptured(frame: CapturedFrame) = viewModel.onFrameCaptured(frame)
                override fun onCaptureFailed(error: Throwable) = viewModel.onCaptureFailed(error)
                override fun onThumbnails(thumbnails: Map<String, Bitmap>) =
                    viewModel.onThumbnails(thumbnails.mapValues { (_, bitmap) -> bitmap.asImageBitmap() })
            }
        }
        CameraScreen(
            state = state,
            onSelectFilter = viewModel::selectFilter,
            onToggleCamera = viewModel::toggleCamera,
            onShutter = {
                if (viewModel.onShutter() && !controller.capture()) {
                    viewModel.onCaptureFailed(IllegalStateException("Preview not ready"))
                }
            },
            onCaptureStatusShown = viewModel::onCaptureStatusShown,
            onFilterPickerVisible = controller::setPickerVisible,
        ) { modifier ->
            CameraPreview(
                facing = state.facing,
                filterId = state.filterId,
                controller = controller,
                callbacks = callbacks,
                modifier = modifier,
            )
        }
    }
}
