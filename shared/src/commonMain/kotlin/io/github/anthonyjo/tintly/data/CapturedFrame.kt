package io.github.anthonyjo.tintly.data

/** One rendered frame read back from the GPU: tightly packed rows, top row first, 4 bytes per pixel. */
class CapturedFrame(
    val width: Int,
    val height: Int,
    val pixels: ByteArray,
    val order: PixelOrder,
) {
    /** The byte order the platform's GPU delivers. Its JPEG encoder takes the same order as is. */
    enum class PixelOrder { RGBA, BGRA }

    init {
        require(width > 0 && height > 0)
        require(pixels.size == width * height * BYTES_PER_PIXEL)
    }

    companion object {
        const val BYTES_PER_PIXEL = 4
    }
}
