package io.github.anthonyjo.tintly.ui

import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.data.PhotoSaver
import io.github.anthonyjo.tintly.data.SettingsRepository
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.CameraSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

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

    private val frame = CapturedFrame(1, 1, ByteArray(4))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `restores the saved filter and camera before reporting loaded`() = runTest(dispatcher) {
        val vm = CameraViewModel(FakeSettings(CameraSettings("posterize", CameraFacing.FRONT)), FakeSaver())
        assertFalse(vm.uiState.value.isLoaded)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertTrue(state.isLoaded)
        assertEquals("posterize", state.filterId)
        assertEquals(CameraFacing.FRONT, state.facing)
    }

    @Test
    fun `unknown saved filter falls back to none`() = runTest(dispatcher) {
        val vm = CameraViewModel(FakeSettings(CameraSettings("removed_filter")), FakeSaver())
        advanceUntilIdle()
        assertEquals("none", vm.uiState.value.filterId)
    }

    @Test
    fun `selecting a filter updates state and persists it`() = runTest(dispatcher) {
        val settings = FakeSettings()
        val vm = CameraViewModel(settings, FakeSaver())
        advanceUntilIdle()
        vm.selectFilter("sepia")
        assertEquals("sepia", vm.uiState.value.filterId)
        advanceUntilIdle()
        assertEquals("sepia", settings.stored.value.filterId)
    }

    @Test
    fun `unknown filter id is ignored`() = runTest(dispatcher) {
        val settings = FakeSettings(CameraSettings("invert"))
        val vm = CameraViewModel(settings, FakeSaver())
        advanceUntilIdle()
        vm.selectFilter("nope")
        advanceUntilIdle()
        assertEquals("invert", vm.uiState.value.filterId)
        assertEquals("invert", settings.stored.value.filterId)
    }

    @Test
    fun `toggling the camera flips facing, persists it and clears stale fps`() = runTest(dispatcher) {
        val settings = FakeSettings()
        val vm = CameraViewModel(settings, FakeSaver())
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
        val vm = CameraViewModel(FakeSettings(), saver)
        advanceUntilIdle()
        assertTrue(vm.onShutter())
        assertEquals(CaptureStatus.Saving, vm.uiState.value.capture)
        assertFalse("second press while saving is ignored", vm.onShutter())
        vm.onFrameCaptured(frame)
        advanceUntilIdle()
        assertEquals(1, saver.saved.size)
        assertEquals(CaptureStatus.Saved("content://media/external/images/media/1"), vm.uiState.value.capture)
        vm.onCaptureStatusShown()
        assertEquals(CaptureStatus.Idle, vm.uiState.value.capture)
    }

    @Test
    fun `save failure is reported and shutter works again`() = runTest(dispatcher) {
        val vm = CameraViewModel(FakeSettings(), FakeSaver(failure = IOException("disk full")))
        advanceUntilIdle()
        vm.onShutter()
        vm.onFrameCaptured(frame)
        advanceUntilIdle()
        assertEquals(CaptureStatus.Failed("disk full"), vm.uiState.value.capture)
        assertTrue(vm.onShutter())
    }
}
