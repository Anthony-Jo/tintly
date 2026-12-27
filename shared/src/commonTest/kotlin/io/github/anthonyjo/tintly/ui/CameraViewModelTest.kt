package io.github.anthonyjo.tintly.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpace
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.data.FilterThumbnailSource
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.CameraSettings
import io.github.anthonyjo.tintly.filter.Filters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.BeforeTest
import kotlin.test.Test
import androidx.datastore.core.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeSettings(initial: CameraSettings = CameraSettings()) : SettingsRepository {
        val stored = MutableStateFlow(initial)
        override val settings = stored
        override suspend fun setFilter(filterId: String) = stored.update { it.copy(filterId = filterId) }
        override suspend fun setFacing(facing: CameraFacing) = stored.update { it.copy(facing = facing) }
    }

    private class FakeSaver(var failure: Exception? = null) : PhotoSaver {
        val saved = mutableListOf<CapturedFrame>()
        override suspend fun save(frame: CapturedFrame): String {
            failure?.let { throw it }
            saved += frame
            return "content://media/external/images/media/${saved.size}"
        }
    }

    /** Counts loads; returns [result] or throws [failure]. Map values are never drawn, so they can be stand-ins. */
    private class FakeThumbnails(
        val result: Map<String, ImageBitmap> = emptyMap(),
        val failure: Exception? = null,
    ) : FilterThumbnailSource {
        var loads = 0
        override suspend fun load(): Map<String, ImageBitmap> {
            loads++
            failure?.let { throw it }
            return result
        }
    }

    private val frame = CapturedFrame(1, 1, ByteArray(4), CapturedFrame.PixelOrder.RGBA)

    private fun viewModel(
        settings: SettingsRepository = FakeSettings(),
        saver: PhotoSaver = FakeSaver(),
        thumbnails: FilterThumbnailSource = FakeThumbnails(),
    ) = CameraViewModel(settings, saver, thumbnails)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `restores the saved filter and camera before reporting loaded`() = runTest(dispatcher) {
        val vm = viewModel(FakeSettings(CameraSettings("posterize", CameraFacing.FRONT)))
        assertFalse(vm.uiState.value.isLoaded)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state.isLoaded)
        assertEquals("posterize", state.filterId)
        assertEquals(CameraFacing.FRONT, state.facing)
    }

    @Test
    fun `unknown saved filter falls back to none`() = runTest(dispatcher) {
        val vm = viewModel(FakeSettings(CameraSettings("removed_filter")))
        advanceUntilIdle()
        assertEquals("none", vm.uiState.value.filterId)
    }

    @Test
    fun `selecting a filter updates state and persists it`() = runTest(dispatcher) {
        val settings = FakeSettings()
        val vm = viewModel(settings)
        advanceUntilIdle()
        vm.selectFilter("sepia")
        assertEquals("sepia", vm.uiState.value.filterId)
        advanceUntilIdle()
        assertEquals("sepia", settings.stored.value.filterId)
    }

    @Test
    fun `unknown filter id is ignored`() = runTest(dispatcher) {
        val settings = FakeSettings(CameraSettings("invert"))
        val vm = viewModel(settings)
        advanceUntilIdle()
        vm.selectFilter("nope")
        advanceUntilIdle()
        assertEquals("invert", vm.uiState.value.filterId)
        assertEquals("invert", settings.stored.value.filterId)
    }

    @Test
    fun `toggling the camera flips and persists facing and clears stale fps`() = runTest(dispatcher) {
        val settings = FakeSettings()
        val vm = viewModel(settings)
        advanceUntilIdle()
        vm.onFrameStats(30.0, 33.3)
        vm.toggleCamera()
        advanceUntilIdle()
        assertEquals(CameraFacing.FRONT, vm.uiState.value.facing)
        assertEquals(CameraFacing.FRONT, settings.stored.value.facing)
        assertEquals(null, vm.uiState.value.fps)
        vm.toggleCamera()
        advanceUntilIdle()
        assertEquals(CameraFacing.BACK, settings.stored.value.facing)
    }

    @Test
    fun `capture saves the frame and reports where`() = runTest(dispatcher) {
        val saver = FakeSaver()
        val vm = viewModel(saver = saver)
        advanceUntilIdle()
        assertTrue(vm.onShutter())
        assertEquals(CaptureStatus.Saving, vm.uiState.value.capture)
        assertFalse(vm.onShutter(), "second press while saving is ignored")
        vm.onFrameCaptured(frame)
        advanceUntilIdle()
        assertEquals(1, saver.saved.size)
        assertEquals(CaptureStatus.Saved("content://media/external/images/media/1"), vm.uiState.value.capture)
        vm.onCaptureStatusShown()
        assertEquals(CaptureStatus.Idle, vm.uiState.value.capture)
    }

    @Test
    fun `save failure is reported and shutter works again`() = runTest(dispatcher) {
        val vm = viewModel(saver = FakeSaver(failure = IOException("disk full")))
        advanceUntilIdle()
        vm.onShutter()
        vm.onFrameCaptured(frame)
        advanceUntilIdle()
        assertEquals(CaptureStatus.Failed("disk full"), vm.uiState.value.capture)
        assertTrue(vm.onShutter())
    }

    @Test
    fun `button pictures are rendered once and put in the state`() = runTest(dispatcher) {
        val pictures = Filters.all.associate { it.id to stubBitmap() }
        val source = FakeThumbnails(result = pictures)
        val vm = viewModel(thumbnails = source)
        assertTrue(vm.uiState.value.thumbnails.isEmpty())
        advanceUntilIdle()
        assertEquals(1, source.loads)
        assertEquals(Filters.all.map { it.id }.toSet(), vm.uiState.value.thumbnails.keys)
        vm.selectFilter("sepia")
        vm.toggleCamera()
        vm.onFrameStats(30.0, 33.3)
        advanceUntilIdle()
        assertEquals(1, source.loads, "no re-render on later events")
        assertEquals(6, vm.uiState.value.thumbnails.size)
    }

    @Test
    fun `failed rendering keeps the placeholders and the rest of the screen`() = runTest(dispatcher) {
        val vm = viewModel(thumbnails = FakeThumbnails(failure = IllegalStateException("no EGL")))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isLoaded)
        assertTrue(vm.uiState.value.thumbnails.isEmpty())
    }

    /** The ViewModel only stores the pictures; it never reads them. */
    private fun stubBitmap(): ImageBitmap = object : ImageBitmap {
        override val width = 1
        override val height = 1
        override val colorSpace: ColorSpace get() = ColorSpaces.Srgb
        override val hasAlpha = true
        override val config = ImageBitmapConfig.Argb8888
        override fun prepareToDraw() = Unit
        override fun readPixels(
            buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int,
        ) = throw UnsupportedOperationException()
    }
}
