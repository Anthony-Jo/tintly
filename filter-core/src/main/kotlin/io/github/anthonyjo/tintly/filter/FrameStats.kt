package io.github.anthonyjo.tintly.filter

/**
 * Frame timing over the last [capacity] frames: interval between frames (gives FPS) and the time
 * the renderer spent issuing one frame.
 */
class FrameStats(private val capacity: Int) {
    init {
        require(capacity > 0)
    }

    data class Summary(
        val frames: Int,
        val fps: Double,
        val avgFrameMs: Double,
        val p95FrameMs: Double,
        val avgDrawMs: Double,
    )

    private val intervalsMs = DoubleArray(capacity)
    private val drawMs = DoubleArray(capacity)
    private var count = 0
    private var next = 0
    private var lastTimestampNs = NO_TIMESTAMP

    /** Records a frame that started at [timestampNs] and took [drawDurationNs] to issue. */
    fun onFrame(timestampNs: Long, drawDurationNs: Long) {
        val last = lastTimestampNs
        lastTimestampNs = timestampNs
        if (last == NO_TIMESTAMP || timestampNs <= last) return
        intervalsMs[next] = (timestampNs - last) / NANOS_PER_MS
        drawMs[next] = drawDurationNs / NANOS_PER_MS
        next = (next + 1) % capacity
        if (count < capacity) count++
    }

    /** Null until at least one interval is known. */
    fun summary(): Summary? {
        if (count == 0) return null
        val intervals = intervalsMs.copyOf(count)
        val avgFrame = intervals.average()
        val sorted = intervals.sortedArray()
        val p95 = sorted[((count - 1) * 0.95).toInt()]
        return Summary(
            frames = count,
            fps = 1000.0 / avgFrame,
            avgFrameMs = avgFrame,
            p95FrameMs = p95,
            avgDrawMs = drawMs.copyOf(count).average(),
        )
    }

    fun reset() {
        count = 0
        next = 0
        lastTimestampNs = NO_TIMESTAMP
    }

    private companion object {
        const val NO_TIMESTAMP = Long.MIN_VALUE
        const val NANOS_PER_MS = 1_000_000.0
    }
}
