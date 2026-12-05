package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ThumbnailAtlasTest {

    @Test
    fun `one square cell per filter`() {
        val atlas = ThumbnailAtlas(Filters.all.size)
        assertEquals(6, atlas.count)
        assertEquals(6 * atlas.sizePx, atlas.widthPx)
        assertEquals(atlas.sizePx, atlas.heightPx)
        assertEquals(atlas.widthPx * atlas.heightPx * 4, atlas.byteCount)
        assertEquals(listOf(0, 192, 384, 576, 768, 960), (0 until 6).map(atlas::cellX))
    }

    @Test
    fun `default size is sharp for 56 dp buttons at xxhdpi`() {
        assertEquals(true, ThumbnailAtlas.DEFAULT_SIZE_PX >= 56 * 3)
    }

    @Test
    fun `split returns each cell's own pixels, row by row`() {
        val atlas = ThumbnailAtlas(count = 3, sizePx = 16)
        // Pixel bytes encode (cell, row, column) so any mix-up shows.
        val rgba = ByteArray(atlas.byteCount)
        for (row in 0 until 16) {
            for (x in 0 until atlas.widthPx) {
                val offset = (row * atlas.widthPx + x) * 4
                rgba[offset] = (x / 16).toByte()
                rgba[offset + 1] = row.toByte()
                rgba[offset + 2] = (x % 16).toByte()
                rgba[offset + 3] = -1
            }
        }
        val cells = atlas.split(rgba)
        assertEquals(3, cells.size)
        cells.forEachIndexed { cell, pixels ->
            assertEquals(16 * 16 * 4, pixels.size)
            val expected = ByteArray(pixels.size)
            for (row in 0 until 16) {
                for (column in 0 until 16) {
                    val offset = (row * 16 + column) * 4
                    expected[offset] = cell.toByte()
                    expected[offset + 1] = row.toByte()
                    expected[offset + 2] = column.toByte()
                    expected[offset + 3] = -1
                }
            }
            assertArrayEquals("cell $cell", expected, pixels)
        }
    }

    @Test
    fun `invalid layouts and buffers are rejected`() {
        assertThrows(IllegalArgumentException::class.java) { ThumbnailAtlas(count = 0) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailAtlas(count = 6, sizePx = 8) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailAtlas(count = 6, sizePx = 1_024) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailAtlas(count = 2, sizePx = 16).split(ByteArray(10)) }
        assertThrows(IllegalArgumentException::class.java) { ThumbnailAtlas(count = 2, sizePx = 16).cellX(2) }
    }
}
