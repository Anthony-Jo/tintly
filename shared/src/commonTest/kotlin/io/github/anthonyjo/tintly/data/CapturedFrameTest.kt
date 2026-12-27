package io.github.anthonyjo.tintly.data

import io.github.anthonyjo.tintly.data.CapturedFrame.PixelOrder
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CapturedFrameTest {

    @Test
    fun `size must match the pixel count`() {
        CapturedFrame(2, 2, ByteArray(16), PixelOrder.RGBA)
        assertFailsWith<IllegalArgumentException> { CapturedFrame(2, 2, ByteArray(15), PixelOrder.RGBA) }
    }

    @Test
    fun `an empty picture is refused`() {
        assertFailsWith<IllegalArgumentException> { CapturedFrame(0, 2, ByteArray(0), PixelOrder.BGRA) }
    }
}
