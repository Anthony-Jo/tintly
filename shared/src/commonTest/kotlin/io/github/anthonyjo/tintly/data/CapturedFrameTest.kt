package io.github.anthonyjo.tintly.data

import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.Test

class CapturedFrameTest {

    @Test
    fun `rows are flipped from GL bottom-up to top-down`() {
        // 2x3 image; each pixel's bytes are its row number.
        val bottomUp = ByteArray(2 * 3 * 4) { i -> (i / (2 * 4)).toByte() }
        val topDown = CapturedFrame(2, 3, bottomUp).rgbaTopDown()
        val expected = ByteArray(2 * 3 * 4) { i -> (2 - i / (2 * 4)).toByte() }
        assertContentEquals(expected, topDown)
    }

    @Test
    fun `size must match the pixel count`() {
        assertFailsWith<IllegalArgumentException> { CapturedFrame(2, 2, ByteArray(15)) }
    }
}
