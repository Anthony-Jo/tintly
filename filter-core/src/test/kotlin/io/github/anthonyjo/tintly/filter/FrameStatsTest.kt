package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameStatsTest {

    private val ms = 1_000_000L

    @Test
    fun `no summary before two frames`() {
        val stats = FrameStats(10)
        assertNull(stats.summary())
        stats.onFrame(0, ms)
        assertNull(stats.summary())
    }

    @Test
    fun `steady 30 fps`() {
        val stats = FrameStats(30)
        repeat(31) { i -> stats.onFrame(i * 33_333_333L, 2 * ms) }
        val summary = stats.summary()!!
        assertEquals(30, summary.frames)
        assertEquals(30.0, summary.fps, 0.01)
        assertEquals(33.33, summary.avgFrameMs, 0.01)
        assertEquals(2.0, summary.avgDrawMs, 0.001)
    }

    @Test
    fun `window keeps only the latest frames and p95 sees the slow ones`() {
        val stats = FrameStats(20)
        var t = 0L
        repeat(50) { stats.onFrame(t, ms); t += 100 * ms } // old, slow frames fall out
        repeat(19) { stats.onFrame(t, ms); t += 10 * ms } // 1 x 100 ms (dropped) + 18 x 10 ms
        stats.onFrame(t, ms); t += 50 * ms // 10 ms
        stats.onFrame(t, ms); t += 50 * ms // 50 ms
        stats.onFrame(t, ms) // 50 ms
        val summary = stats.summary()!!
        assertEquals(20, summary.frames)
        assertEquals(50.0, summary.p95FrameMs, 0.001) // 2 of 20 are slow
        assertEquals(14.0, summary.avgFrameMs, 0.001)
    }

    @Test
    fun `reset clears the window`() {
        val stats = FrameStats(5)
        stats.onFrame(0, ms)
        stats.onFrame(10 * ms, ms)
        stats.reset()
        assertNull(stats.summary())
        stats.onFrame(20 * ms, ms)
        assertNull(stats.summary())
    }
}
