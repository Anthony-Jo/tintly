package io.github.anthonyjo.tintly.filter

import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * What each filter must output, computed on the CPU from the same formulas. The GPU tests on both
 * platforms compare their shaders against this, which is how the two apps are held to one look.
 * The apps never draw with it.
 */
object FilterReference {
    /** Filters one 0..255 RGB pixel at texture coordinate ([u], [v]); returns 0xRRGGBB. */
    fun rgb(filterId: String, red: Int, green: Int, blue: Int, u: Double, v: Double): Int {
        val r = red / 255.0
        val g = green / 255.0
        val b = blue / 255.0
        return when (filterId) {
            Filters.NONE.id -> pack(r, g, b)
            Filters.GRAYSCALE.id -> (0.299 * r + 0.587 * g + 0.114 * b).let { pack(it, it, it) }
            Filters.SEPIA.id -> pack(
                0.393 * r + 0.769 * g + 0.189 * b,
                0.349 * r + 0.686 * g + 0.168 * b,
                0.272 * r + 0.534 * g + 0.131 * b,
            )
            Filters.INVERT.id -> pack(1 - r, 1 - g, 1 - b)
            Filters.VIGNETTE.id -> {
                val distance = sqrt((u - 0.5) * (u - 0.5) + (v - 0.5) * (v - 0.5))
                // 아래 두 줄은 GLSL의 smoothstep(0.8, 0.4, distance)을 풀어 쓴 식이다.
                val t = ((distance - 0.8) / (0.4 - 0.8)).coerceIn(0.0, 1.0)
                val shade = t * t * (3 - 2 * t)
                pack(r * shade, g * shade, b * shade)
            }
            Filters.POSTERIZE.id -> pack(floor(r * 8) / 8, floor(g * 8) / 8, floor(b * 8) / 8)
            else -> throw IllegalArgumentException("No reference for filter '$filterId'")
        }
    }

    private fun pack(r: Double, g: Double, b: Double): Int = (byte(r) shl 16) or (byte(g) shl 8) or byte(b)

    private fun byte(value: Double): Int = (value.coerceIn(0.0, 1.0) * 255).roundToInt()
}
