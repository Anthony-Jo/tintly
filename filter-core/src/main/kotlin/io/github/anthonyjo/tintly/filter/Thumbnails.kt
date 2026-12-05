package io.github.anthonyjo.tintly.filter

/**
 * Layout of the filter-button thumbnails: [count] squares of [sizePx] side by side in one RGBA
 * image, so every filter can be drawn into one framebuffer and read back with one call.
 */
data class ThumbnailAtlas(val count: Int, val sizePx: Int = DEFAULT_SIZE_PX) {
    init {
        require(count > 0) { "Thumbnail atlas needs at least one cell" }
        require(sizePx in MIN_SIZE_PX..MAX_SIZE_PX) { "Thumbnail size $sizePx outside $MIN_SIZE_PX..$MAX_SIZE_PX" }
    }

    val widthPx: Int get() = count * sizePx
    val heightPx: Int get() = sizePx
    val byteCount: Int get() = widthPx * heightPx * BYTES_PER_PIXEL

    /** Left edge of cell [index], in pixels. */
    fun cellX(index: Int): Int {
        require(index in 0 until count) { "Cell $index outside 0 until $count" }
        return index * sizePx
    }

    /**
     * Splits the atlas pixels ([widthPx] x [heightPx], RGBA, rows in the order they were read) into
     * one [sizePx] square per cell, rows kept in the same order.
     */
    fun split(rgba: ByteArray): List<ByteArray> {
        require(rgba.size == byteCount) { "Atlas has ${rgba.size} bytes, expected $byteCount" }
        val rowBytes = sizePx * BYTES_PER_PIXEL
        val atlasRowBytes = widthPx * BYTES_PER_PIXEL
        return List(count) { index ->
            ByteArray(sizePx * rowBytes).also { cell ->
                for (row in 0 until sizePx) {
                    rgba.copyInto(cell, row * rowBytes, row * atlasRowBytes + index * rowBytes, row * atlasRowBytes + (index + 1) * rowBytes)
                }
            }
        }
    }

    companion object {
        /** 56 dp buttons are 168 px at xxhdpi; 192 keeps them sharp up to ~3.4x. */
        const val DEFAULT_SIZE_PX = 192
        const val MIN_SIZE_PX = 16
        const val MAX_SIZE_PX = 512
        const val BYTES_PER_PIXEL = 4
    }
}
