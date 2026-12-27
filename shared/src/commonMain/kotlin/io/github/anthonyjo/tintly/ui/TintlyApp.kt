package io.github.anthonyjo.tintly.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.anthonyjo.tintly.camera.CameraPreviewSlot
import io.github.anthonyjo.tintly.camera.PreviewCallbacks
import io.github.anthonyjo.tintly.camera.PreviewController
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.filter.FrameStats
import io.github.anthonyjo.tintly.resources.Res
import io.github.anthonyjo.tintly.resources.capture_saved
import org.jetbrains.compose.resources.StringResource

/** Permission gate + camera screen wired to the ViewModel; the platform brings [permission] and [preview]. */
@Composable
fun TintlyApp(
    viewModel: CameraViewModel,
    permission: PermissionStatus,
    onOpenSettings: () -> Unit,
    onClose: (() -> Unit)?,
    savedMessage: StringResource = Res.string.capture_saved,
    preview: CameraPreviewSlot,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    PermissionGate(status = permission, onOpenSettings = onOpenSettings, onClose = onClose) {
        if (!state.isLoaded) return@PermissionGate
        val controller = remember { PreviewController() }
        val callbacks = remember(viewModel) {
            object : PreviewCallbacks {
                override fun onFrameStats(summary: FrameStats.Summary) =
                    viewModel.onFrameStats(summary.fps, summary.avgFrameMs)

                override fun onFrameCaptured(frame: CapturedFrame) = viewModel.onFrameCaptured(frame)
                override fun onCaptureFailed(error: Throwable) = viewModel.onCaptureFailed(error)
            }
        }
        CameraScreen(
            state = state,
            onSelectFilter = viewModel::selectFilter,
            onToggleCamera = viewModel::toggleCamera,
            // 상태를 먼저 Saving으로 바꾼 다음 촬영을 요청한다. 요청하지 못했으면 바로 실패로 끝내야 셔터가 다시 풀린다.
            onShutter = {
                if (viewModel.onShutter() && !controller.capture()) {
                    viewModel.onCaptureFailed(IllegalStateException("Preview not ready"))
                }
            },
            onCaptureStatusShown = viewModel::onCaptureStatusShown,
            savedMessage = savedMessage,
        ) { modifier ->
            preview.Content(state.facing, state.filterId, controller, callbacks, modifier)
        }
    }
}
