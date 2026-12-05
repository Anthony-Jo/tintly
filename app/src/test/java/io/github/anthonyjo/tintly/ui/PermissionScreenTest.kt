package io.github.anthonyjo.tintly.ui

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class PermissionScreenTest {

    @get:Rule
    val host = ComposeHostRule.create()
    private val compose get() = host.compose

    @Test
    fun deniedPermissionShowsExplanationAndActions() {
        var settingsOpened = 0
        var closed = 0
        compose.setContent {
            PermissionGate(
                status = PermissionStatus.Denied,
                onOpenSettings = { settingsOpened++ },
                onClose = { closed++ },
            ) { Text("camera") }
        }
        compose.onNodeWithTag("permissionDenied").assertIsDisplayed()
        compose.onNodeWithText("Camera permission needed").assertIsDisplayed()
        compose.onNodeWithText("camera").assertDoesNotExist()

        compose.onNodeWithText("Open Settings").performClick()
        compose.onNodeWithText("Close").performClick()
        assertEquals(1, settingsOpened)
        assertEquals(1, closed)
    }

    @Test
    fun grantedPermissionShowsTheCamera() {
        compose.setContent {
            PermissionGate(status = PermissionStatus.Granted, onOpenSettings = {}, onClose = {}) { Text("camera") }
        }
        compose.onNodeWithText("camera").assertIsDisplayed()
        compose.onNodeWithTag("permissionDenied").assertDoesNotExist()
    }
}
