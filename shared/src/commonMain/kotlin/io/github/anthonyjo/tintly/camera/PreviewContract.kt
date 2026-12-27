package io.github.anthonyjo.tintly.camera

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.filter.CameraFacing
import io.github.anthonyjo.tintly.filter.FrameStats

const val PREVIEW_ASPECT_WIDTH = 3
const val PREVIEW_ASPECT_HEIGHT = 4

// 공통 화면과 플랫폼 카메라 사이의 경계. 화면 → 카메라는 PreviewController와 CameraPreviewSlot, 카메라 → 화면은
// PreviewCallbacks로 오간다. expect/actual 대신 인터페이스를 쓰므로 테스트에서 가짜 미리보기를 넣을 수 있다.
/** What a platform's preview renderer reports back. Any thread. */
interface PreviewCallbacks {
    /** About twice a second. */
    fun onFrameStats(summary: FrameStats.Summary)
    fun onFrameCaptured(frame: CapturedFrame)
    fun onCaptureFailed(error: Throwable)
}

/** Lets the screen trigger a capture on whichever renderer the platform's preview attached. */
class PreviewController {
    private var captureAction: (() -> Unit)? = null

    fun attach(capture: () -> Unit) {
        captureAction = capture
    }

    fun detach() {
        captureAction = null
    }

    /** False when no preview is attached. */
    fun capture(): Boolean {
        val action = captureAction ?: return false
        action()
        return true
    }
}

/** The live, filtered camera picture. Each platform draws it with its own camera and GPU API. */
fun interface CameraPreviewSlot {
    @Composable
    fun Content(
        facing: CameraFacing,
        filterId: String,
        controller: PreviewController,
        callbacks: PreviewCallbacks,
        modifier: Modifier,
    )
}
