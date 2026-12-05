package io.github.anthonyjo.tintly.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CapturedFrameTest {

    @Test
    fun `rows are flipped from GL bottom-up to top-down`() {
        // 2x3 image; each pixel's bytes are its row number.
        val bottomUp = ByteArray(2 * 3 * 4) { i -> (i / (2 * 4)).toByte() }
        val topDown = CapturedFrame(2, 3, bottomUp).rgbaTopDown()
        val expected = ByteArray(2 * 3 * 4) { i -> (2 - i / (2 * 4)).toByte() }
        assertArrayEquals(expected, topDown)
    }

    @Test
    fun `size must match the pixel count`() {
        assertThrows(IllegalArgumentException::class.java) { CapturedFrame(2, 2, ByteArray(15)) }
    }
}
