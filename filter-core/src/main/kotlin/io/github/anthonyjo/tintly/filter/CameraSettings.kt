package io.github.anthonyjo.tintly.filter

enum class CameraFacing {
    FRONT,
    BACK;

    fun toggled(): CameraFacing = if (this == FRONT) BACK else FRONT
}

/** What the app restores on the next launch. */
data class CameraSettings(
    val filterId: String = Filters.default.id,
    val facing: CameraFacing = CameraFacing.BACK,
)
