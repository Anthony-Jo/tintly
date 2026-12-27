package io.github.anthonyjo.tintly.filter

/**
 * What one photo costs the preview: the time the render thread spent on it, and the longest gap
 * between frames in the [windowNs] that follow. Render thread only.
 */
class CaptureStats(private val windowNs: Long = 1_000_000_000L) {

    data class Summary(val renderThreadMs: Double, val longestFrameMs: Double)

    private var active = false
    private var startNs = 0L
    private var lastFrameNs = 0L
    private var longestNs = 0L
    private var renderThreadNs = 0L

    /** The frame that started at [frameNs] takes a photo. */
    fun onCapture(frameNs: Long) {
        active = true
        startNs = frameNs
        lastFrameNs = frameNs
        longestNs = 0L
        renderThreadNs = 0L
    }

    /** Adds render thread time spent on the photo; a photo may take several steps. */
    fun addRenderThreadTime(durationNs: Long) {
        if (active) renderThreadNs += durationNs
    }

    /** Call at the start of every frame. Returns the result once, when the window has passed. */
    fun onFrame(frameNs: Long): Summary? {
        if (!active) return null
        longestNs = maxOf(longestNs, frameNs - lastFrameNs)
        lastFrameNs = frameNs
        if (frameNs - startNs < windowNs) return null
        active = false
        return Summary(renderThreadNs / NANOS_PER_MS, longestNs / NANOS_PER_MS)
    }

    private companion object {
        const val NANOS_PER_MS = 1_000_000.0
    }
}
