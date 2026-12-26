package io.github.anthonyjo.tintly.data

/**
 * One rendered frame read back from GL: tightly packed RGBA rows, bottom row first
 * (GL's origin is the lower-left corner).
 */
class CapturedFrame(
    val width: Int,
    val height: Int,
    val rgbaBottomUp: ByteArray,
) {
    init {
        require(width > 0 && height > 0)
        require(rgbaBottomUp.size == width * height * BYTES_PER_PIXEL)
    }

    /** RGBA rows top row first, as Bitmap expects. */
    fun rgbaTopDown(): ByteArray {
        val rowBytes = width * BYTES_PER_PIXEL
        val out = ByteArray(rgbaBottomUp.size)
        for (row in 0 until height) {
            rgbaBottomUp.copyInto(out, (height - 1 - row) * rowBytes, row * rowBytes, (row + 1) * rowBytes)
        }
        return out
    }

    companion object {
        const val BYTES_PER_PIXEL = 4
    }
}
