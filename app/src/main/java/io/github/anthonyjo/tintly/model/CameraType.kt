package io.github.anthonyjo.tintly.model

import androidx.camera.core.CameraSelector

enum class CameraType(val value: Int) {
    Front(CameraSelector.LENS_FACING_FRONT),
    Back(CameraSelector.LENS_FACING_BACK);
    companion object {
        fun toLensFacing(value: Int): CameraType {
            return CameraType.entries.find { it.value == value } ?: Back
        }
    }
}