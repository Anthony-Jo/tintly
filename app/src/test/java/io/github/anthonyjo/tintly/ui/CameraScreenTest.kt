package io.github.anthonyjo.tintly.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.filter.CameraFacing
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
class CameraScreenTest {

    @get:Rule
    val host = ComposeHostRule.create()
    private val compose get() = host.compose

    private var state by mutableStateOf(CameraUiState(isLoaded = true))
    private var shutterPresses = 0

    private fun setScreen() {
        compose.setContent {
            CameraScreen(
                state = state,
                onSelectFilter = { state = state.copy(filterId = it) },
                onToggleCamera = { state = state.copy(facing = state.facing.toggled()) },
                onShutter = { shutterPresses++ },
                onCaptureStatusShown = { state = state.copy(capture = CaptureStatus.Idle) },
            ) { modifier -> Box(modifier.background(Color.DarkGray)) }
        }
    }

    @Test
    fun selectingAFilterChangesTheDisplayedName() {
        setScreen()
        compose.onNodeWithTag("currentFilter").assertTextEquals("Filter: None")

        compose.onAllNodesWithText("Sepia").onFirst().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("currentFilter").assertTextEquals("Filter: Sepia")
        assertEquals("sepia", state.filterId)
    }

    @Test
    fun restoredFilterIsShownAtStart() {
        state = CameraUiState(isLoaded = true, filterId = "posterize")
        setScreen()
        compose.onNodeWithTag("currentFilter").assertTextEquals("Filter: Posterize")
    }

    @Test
    fun fpsLabelShowsFrameRateAndFrameTime() {
        state = CameraUiState(isLoaded = true, fps = 29.94, frameMs = 33.4)
        setScreen()
        compose.onNodeWithTag("fps").assertTextEquals("29.9 FPS · 33.4 ms")
    }

    @Test
    fun switchCameraAndShutterSendEvents() {
        setScreen()
        compose.onNodeWithTag("switchCamera").performClick()
        compose.onNodeWithTag("shutter").performClick()
        compose.waitForIdle()
        assertEquals(CameraFacing.FRONT, state.facing)
        assertEquals(1, shutterPresses)
    }

    @Test
    fun savedPhotoShowsConfirmation() {
        state = CameraUiState(isLoaded = true, capture = CaptureStatus.Saved("content://x/1"))
        setScreen()
        compose.onNodeWithTag("captureStatus").assertIsDisplayed().assertTextEquals("Saved to Pictures/Tintly")
    }
}
