package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailSchedulerTest {

    private val ms = 1_000_000L

    /** Drives [scheduler] with one frame every [frameMs] for [durationMs]; returns the render times in ms. */
    private fun run(scheduler: ThumbnailScheduler, durationMs: Long, frameMs: Long = 33, startMs: Long = 0): List<Long> {
        val rendered = mutableListOf<Long>()
        var t = startMs
        while (t < startMs + durationMs) {
            if (scheduler.isDue(t * ms)) {
                scheduler.onRendered(t * ms)
                rendered += t
            }
            t += frameMs
        }
        return rendered
    }

    @Test
    fun `first frame is due, then once per interval`() {
        val scheduler = ThumbnailScheduler(ThumbnailConfig(intervalMs = 500))
        val rendered = run(scheduler, durationMs = 2_000)
        assertEquals(0L, rendered.first())
        assertEquals(4, rendered.size) // 0, ~528, ~1056, ~1584
        rendered.zipWithNext().forEach { (a, b) -> assertTrue("gap ${b - a}", b - a in 500..532) }
    }

    @Test
    fun `default config is between half a second and a second`() {
        val config = ThumbnailConfig()
        assertTrue(config.intervalMs in 500..1_000)
        assertEquals(config.intervalMs * ms, config.intervalNs)
        val rendered = run(ThumbnailScheduler(config), durationMs = 30_000)
        // 30 s at 750 ms (rounded up to 33 ms frames): 39 or 40 renders out of ~900 frames.
        assertTrue("renders ${rendered.size}", rendered.size in 35..41)
    }

    @Test
    fun `nothing is due while inactive`() {
        val scheduler = ThumbnailScheduler(ThumbnailConfig(intervalMs = 500))
        assertTrue(scheduler.setActive(false))
        assertFalse(scheduler.setActive(false))
        assertEquals(emptyList<Long>(), run(scheduler, durationMs = 5_000))
    }

    @Test
    fun `becoming active again renders on the next frame`() {
        val scheduler = ThumbnailScheduler(ThumbnailConfig(intervalMs = 1_000))
        scheduler.onRendered(0)
        assertFalse(scheduler.isDue(100 * ms))
        scheduler.setActive(false)
        assertTrue(scheduler.setActive(true))
        assertTrue(scheduler.isActive)
        assertTrue(scheduler.isDue(100 * ms))
    }

    @Test
    fun `reset makes the next frame due`() {
        val scheduler = ThumbnailScheduler(ThumbnailConfig(intervalMs = 1_000))
        scheduler.onRendered(0)
        assertFalse(scheduler.isDue(10 * ms))
        scheduler.reset()
        assertTrue(scheduler.isDue(10 * ms))
    }

    @Test
    fun `clock going backwards does not stall the thumbnails`() {
        val scheduler = ThumbnailScheduler(ThumbnailConfig(intervalMs = 1_000))
        scheduler.onRendered(5_000 * ms)
        assertTrue(scheduler.isDue(10 * ms))
    }

    @Test
    fun `config rejects values outside the allowed range`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbnailConfig(intervalMs = 0) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailConfig(intervalMs = 60_000) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailConfig(sizePx = 4) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailConfig(sizePx = 4_096) }
    }
}
