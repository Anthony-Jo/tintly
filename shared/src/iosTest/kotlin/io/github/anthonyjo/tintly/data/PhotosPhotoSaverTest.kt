package io.github.anthonyjo.tintly.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image

class PhotosPhotoSaverTest {

    @Test
    fun `jpeg keeps size and has the top of the picture at the top`() {
        val width = 32
        val height = 48
        // BGRA, top row first: the upper half red, then the lower half blue.
        val pixels = ByteArray(width * height * 4) { i ->
            val lower = i / 4 / width >= height / 2
            when (i % 4) {
                0 -> if (lower) -1 else 0
                2 -> if (lower) 0 else -1
                3 -> -1
                else -> 0
            }
        }
        val image = Image.makeFromEncoded(CapturedFrame(width, height, pixels, CapturedFrame.PixelOrder.BGRA).toJpeg())
        assertEquals(width to height, image.width to image.height)
        val bitmap = Bitmap.makeFromImage(image)
        val top = bitmap.getColor(width / 2, 4)
        val bottom = bitmap.getColor(width / 2, height - 5)
        assertTrue(top shr 16 and 0xFF > 200 && top and 0xFF < 50, "top is red")
        assertTrue(bottom and 0xFF > 200 && bottom shr 16 and 0xFF < 50, "bottom is blue")
    }

    @Test
    fun `bytes survive the trip through NSData`() {
        val bytes = ByteArray(1000) { it.toByte() }
        assertTrue(bytes.contentEquals(bytes.toNSData().toByteArray()))
        assertEquals(0, ByteArray(0).toNSData().toByteArray().size)
    }
}
