package io.github.anthonyjo.tintly.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.graphics.ImageBitmap
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.filter.Filters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CameraViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val photoSaver: PhotoSaver,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = settings.settings.first()
            _uiState.update {
                it.copy(isLoaded = true, filterId = Filters.byIdOrDefault(saved.filterId).id, facing = saved.facing)
            }
        }
    }

    fun selectFilter(filterId: String) {
        if (Filters.byId(filterId) == null || filterId == _uiState.value.filterId) return
        _uiState.update { it.copy(filterId = filterId) }
        viewModelScope.launch { settings.setFilter(filterId) }
    }

    fun toggleCamera() {
        val facing = _uiState.value.facing.toggled()
        _uiState.update { it.copy(facing = facing, fps = null, frameMs = null) }
        viewModelScope.launch { settings.setFacing(facing) }
    }

    /** Called from the GL thread. */
    fun onFrameStats(fps: Double, frameMs: Double) {
        _uiState.update { it.copy(fps = fps, frameMs = frameMs) }
    }

    /** Called from the GL thread with a fresh thumbnail for every filter. */
    fun onThumbnails(thumbnails: Map<String, ImageBitmap>) {
        _uiState.update { it.copy(thumbnails = thumbnails) }
    }

    /** Returns false while a previous photo is still being saved. */
    fun onShutter(): Boolean {
        var started = false
        _uiState.update {
            if (it.capture == CaptureStatus.Saving) {
                it
            } else {
                started = true
                it.copy(capture = CaptureStatus.Saving)
            }
        }
        return started
    }

    /** Called from the GL thread with the frame read back after the shutter. */
    fun onFrameCaptured(frame: CapturedFrame) {
        viewModelScope.launch {
            val status = try {
                CaptureStatus.Saved(photoSaver.save(frame))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                CaptureStatus.Failed(error.message ?: error.javaClass.simpleName)
            }
            _uiState.update { it.copy(capture = status) }
        }
    }

    fun onCaptureFailed(error: Throwable) {
        _uiState.update { it.copy(capture = CaptureStatus.Failed(error.message ?: error.javaClass.simpleName)) }
    }

    /** The screen has shown the saved/failed message. */
    fun onCaptureStatusShown() {
        _uiState.update {
            if (it.capture is CaptureStatus.Saved || it.capture is CaptureStatus.Failed) {
                it.copy(capture = CaptureStatus.Idle)
            } else {
                it
            }
        }
    }
}
