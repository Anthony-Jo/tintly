package io.github.anthonyjo.tintly.ui

import androidx.compose.ui.graphics.ImageBitmap
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.Filters

/** Everything the camera screen shows, as one immutable value. */
data class CameraUiState(
    /** False until the saved filter and camera are read; the splash screen stays up until then. */
    val isLoaded: Boolean = false,
    val filterId: String = Filters.default.id,
    val facing: CameraFacing = CameraFacing.BACK,
    val fps: Double? = null,
    val frameMs: Double? = null,
    val capture: CaptureStatus = CaptureStatus.Idle,
    /** Button picture per filter id (the sample photo through that filter); until then a placeholder colour. */
    val thumbnails: Map<String, ImageBitmap> = emptyMap(),
)

sealed interface CaptureStatus {
    data object Idle : CaptureStatus
    data object Saving : CaptureStatus
    data class Saved(val location: String) : CaptureStatus
    data class Failed(val reason: String) : CaptureStatus
}
