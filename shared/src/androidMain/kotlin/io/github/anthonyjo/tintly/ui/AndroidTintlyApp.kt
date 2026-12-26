package io.github.anthonyjo.tintly.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.anthonyjo.tintly.camera.CameraPreview
import io.github.anthonyjo.tintly.camera.CameraPreviewSlot

private val requiredPermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        arrayOf(Manifest.permission.CAMERA)
    } else {
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

private fun hasPermissions(context: Context) = requiredPermissions.all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

/** [TintlyApp] with Android runtime permissions and the CameraX + OpenGL ES preview. */
@Composable
fun AndroidTintlyApp(viewModel: CameraViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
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

    TintlyApp(
        viewModel = viewModel,
        permission = permission,
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        },
        onClose = onClose,
        preview = GlCameraPreview,
    )
}

private val GlCameraPreview = CameraPreviewSlot { facing, filterId, controller, callbacks, modifier ->
    CameraPreview(facing, filterId, controller, callbacks, modifier)
}
