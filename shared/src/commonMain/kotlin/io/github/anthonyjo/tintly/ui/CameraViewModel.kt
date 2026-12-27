package io.github.anthonyjo.tintly.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.data.FilterThumbnailSource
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
import kotlin.time.TimeSource

class CameraViewModel(
    private val settings: SettingsRepository,
    private val photoSaver: PhotoSaver,
    private val thumbnailSource: FilterThumbnailSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    /** When the shutter was pressed, for the performance log. */
    private var shutterAt: TimeSource.Monotonic.ValueTimeMark? = null

    init {
        viewModelScope.launch {
            val saved = settings.settings.first()
            _uiState.update {
                it.copy(isLoaded = true, filterId = Filters.byIdOrDefault(saved.filterId).id, facing = saved.facing)
            }
        }
        // Once per ViewModel: the buttons keep their placeholder colours if rendering fails.
        viewModelScope.launch {
            val startedAt = TimeSource.Monotonic.markNow()
            val thumbnails = try {
                thumbnailSource.load().also {
                    println("TintlyPerf thumbnailsMs=${startedAt.elapsedNow().inWholeMilliseconds}")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                return@launch
            }
            _uiState.update { it.copy(thumbnails = thumbnails) }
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

    // 렌더링 스레드와 메인 스레드가 같은 상태를 바꾸므로, value = 대신 원자적으로 바꾸는 update를 쓴다.
    /** Called from the render thread. */
    fun onFrameStats(fps: Double, frameMs: Double) {
        _uiState.update { it.copy(fps = fps, frameMs = frameMs) }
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
        if (started) shutterAt = TimeSource.Monotonic.markNow()
        return started
    }

    /** Called from the render thread with the frame read back after the shutter. */
    fun onFrameCaptured(frame: CapturedFrame) {
        viewModelScope.launch {
            val status = try {
                CaptureStatus.Saved(photoSaver.save(frame)).also {
                    shutterAt?.let { println("TintlyPerf shutterToSavedMs=${it.elapsedNow().inWholeMilliseconds}") }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                CaptureStatus.Failed(error.reason())
            }
            _uiState.update { it.copy(capture = status) }
        }
    }

    fun onCaptureFailed(error: Throwable) {
        _uiState.update { it.copy(capture = CaptureStatus.Failed(error.reason())) }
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

private fun Throwable.reason(): String = message ?: this::class.simpleName ?: "Unknown error"
