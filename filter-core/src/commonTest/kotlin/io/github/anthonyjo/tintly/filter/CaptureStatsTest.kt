package io.github.anthonyjo.tintly.filter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CaptureStatsTest {
    private val ms = 1_000_000L

    @Test
    fun `reports the longest gap and the summed render thread time once`() {
        val stats = CaptureStats(windowNs = 100 * ms)
        stats.onCapture(0)
        stats.addRenderThreadTime(12 * ms)
        assertNull(stats.onFrame(60 * ms))
        stats.addRenderThreadTime(3 * ms)
        assertNull(stats.onFrame(93 * ms))
        assertEquals(CaptureStats.Summary(renderThreadMs = 15.0, longestFrameMs = 60.0), stats.onFrame(126 * ms))
        assertNull(stats.onFrame(300 * ms))
    }

    @Test
    fun `without a photo there is nothing to report`() {
        val stats = CaptureStats(windowNs = 100 * ms)
        stats.addRenderThreadTime(5 * ms)
        assertNull(stats.onFrame(0))
        assertNull(stats.onFrame(500 * ms))
    }

    @Test
    fun `a new photo starts over`() {
        val stats = CaptureStats(windowNs = 100 * ms)
        stats.onCapture(0)
        stats.addRenderThreadTime(50 * ms)
        stats.onFrame(80 * ms)
        stats.onCapture(80 * ms)
        stats.addRenderThreadTime(2 * ms)
        assertEquals(CaptureStats.Summary(renderThreadMs = 2.0, longestFrameMs = 100.0), stats.onFrame(180 * ms))
    }
}
