package io.github.anthonyjo.tintly.filter

/**
 * Settings for the live filter thumbnails: how often they are redrawn from the camera frame and
 * how big each square thumbnail is, in pixels.
 */
data class ThumbnailConfig(
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    val sizePx: Int = DEFAULT_SIZE_PX,
) {
    init {
        require(intervalMs in MIN_INTERVAL_MS..MAX_INTERVAL_MS) {
            "Thumbnail interval $intervalMs ms outside $MIN_INTERVAL_MS..$MAX_INTERVAL_MS"
        }
        require(sizePx in MIN_SIZE_PX..MAX_SIZE_PX) { "Thumbnail size $sizePx outside $MIN_SIZE_PX..$MAX_SIZE_PX" }
    }

    val intervalNs: Long get() = intervalMs * NANOS_PER_MS

    companion object {
        const val DEFAULT_INTERVAL_MS = 750L
        const val DEFAULT_SIZE_PX = 160
        const val MIN_INTERVAL_MS = 100L
        const val MAX_INTERVAL_MS = 10_000L
        const val MIN_SIZE_PX = 16
        const val MAX_SIZE_PX = 512
        private const val NANOS_PER_MS = 1_000_000L
    }
}

/**
 * Decides on which frames the renderer redraws the thumbnails: never while inactive (app in the
 * background, picker off screen), at most once per [ThumbnailConfig.intervalMs] while active, and on
 * the first frame after becoming active again so the row does not show stale pictures for long.
 *
 * Not thread-safe: the renderer calls it from the GL thread only.
 */
class ThumbnailScheduler(val config: ThumbnailConfig = ThumbnailConfig()) {
    private var lastRenderNs = NEVER

    var isActive: Boolean = true
        private set

    /** Returns true when the state changed. Becoming active makes the next frame due. */
    fun setActive(active: Boolean): Boolean {
        if (active == isActive) return false
        isActive = active
        if (active) lastRenderNs = NEVER
        return true
    }

    fun isDue(nowNs: Long): Boolean {
        if (!isActive) return false
        val last = lastRenderNs
        return last == NEVER || nowNs - last >= config.intervalNs || nowNs < last
    }

    fun onRendered(nowNs: Long) {
        lastRenderNs = nowNs
    }

    /** Forget the last render, e.g. after the GL context was recreated. */
    fun reset() {
        lastRenderNs = NEVER
    }

    private companion object {
        const val NEVER = Long.MIN_VALUE
    }
}
