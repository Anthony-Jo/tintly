package io.github.anthonyjo.tintly.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import io.github.anthonyjo.tintly.resources.Res
import io.github.anthonyjo.tintly.resources.capture_failed
import io.github.anthonyjo.tintly.resources.capture_saved
import io.github.anthonyjo.tintly.resources.current_filter
import io.github.anthonyjo.tintly.resources.fps_measuring
import io.github.anthonyjo.tintly.resources.ic_camera_change
import io.github.anthonyjo.tintly.resources.shutter
import io.github.anthonyjo.tintly.resources.switch_camera
import io.github.anthonyjo.tintly.camera.PREVIEW_ASPECT_HEIGHT
import io.github.anthonyjo.tintly.camera.PREVIEW_ASPECT_WIDTH
import io.github.anthonyjo.tintly.filter.FilterSpec
import io.github.anthonyjo.tintly.filter.Filters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val STATUS_VISIBLE_MS = 2_000L

/**
 * The camera screen, stateless: [state] in, events out. The preview is a slot so tests can
 * render the screen without a camera or GL.
 */
@Composable
fun CameraScreen(
    state: CameraUiState,
    onSelectFilter: (String) -> Unit,
    onToggleCamera: () -> Unit,
    onShutter: () -> Unit,
    onCaptureStatusShown: () -> Unit,
    modifier: Modifier = Modifier,
    filters: List<FilterSpec> = Filters.all,
    savedMessage: StringResource = Res.string.capture_saved,
    preview: @Composable (Modifier) -> Unit,
) {
    val currentSpec = filters.firstOrNull { it.id == state.filterId } ?: filters.first()
    val statusShown by rememberUpdatedState(onCaptureStatusShown)
    val flash = remember { Animatable(0f) }
    val flashScope = rememberCoroutineScope()

    LaunchedEffect(state.capture) {
        when (state.capture) {
            // In its own scope: a fast save changes the state, and would cancel a half-faded flash.
            CaptureStatus.Saving -> flashScope.launch {
                flash.snapTo(0.8f)
                flash.animateTo(0f, tween(durationMillis = 250))
            }
            is CaptureStatus.Saved, is CaptureStatus.Failed -> {
                delay(STATUS_VISIBLE_MS)
                statusShown()
            }
            CaptureStatus.Idle -> Unit
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .background(Color.Black)
            .systemBarsPadding(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .weight(7f),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(PREVIEW_ASPECT_WIDTH.toFloat() / PREVIEW_ASPECT_HEIGHT)
                    .align(Alignment.TopCenter),
            ) {
                preview(Modifier.matchParentSize())
                if (flash.value > 0f) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .alpha(flash.value)
                            .background(Color.White)
                            .testTag("flash"),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp),
                ) {
                    OverlayLabel(
                        text = state.fps?.let { fps ->
                            "${oneDecimal(fps)} FPS · ${oneDecimal(state.frameMs ?: 0.0)} ms"
                        } ?: stringResource(Res.string.fps_measuring),
                        modifier = Modifier.testTag("fps"),
                    )
                    OverlayLabel(
                        text = stringResource(Res.string.current_filter, stringResource(FilterNames.title(currentSpec))),
                        modifier = Modifier.testTag("currentFilter"),
                    )
                }
                CaptureBanner(
                    status = state.capture,
                    savedMessage = savedMessage,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .weight(3f),
        ) {
            Box(Modifier.fillMaxWidth()) {
                ShutterButton(
                    enabled = state.capture != CaptureStatus.Saving,
                    onClick = onShutter,
                    modifier = Modifier.align(Alignment.Center),
                )
                IconButton(
                    onClick = onToggleCamera,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 32.dp)
                        .size(56.dp)
                        .testTag("switchCamera"),
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_camera_change),
                        contentDescription = stringResource(Res.string.switch_camera),
                        tint = Color.White,
                    )
                }
            }
            FilterPicker(
                filters = filters,
                selectedId = currentSpec.id,
                thumbnails = state.thumbnails,
                onSelect = onSelectFilter,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun OverlayLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x80000000))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.shutter)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(76.dp)
            .border(4.dp, Color.White, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(if (enabled) Color.White else Color.Gray)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .testTag("shutter"),
    ) {}
}

@Composable
private fun CaptureBanner(status: CaptureStatus, savedMessage: StringResource, modifier: Modifier = Modifier) {
    val text = when (status) {
        is CaptureStatus.Saved -> stringResource(savedMessage)
        is CaptureStatus.Failed -> stringResource(Res.string.capture_failed)
        else -> null
    }
    AnimatedVisibility(visible = text != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        OverlayLabel(text = text.orEmpty(), modifier = Modifier.testTag("captureStatus"))
    }
}
