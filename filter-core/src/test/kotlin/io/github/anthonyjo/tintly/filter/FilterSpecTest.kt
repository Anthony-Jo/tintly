package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FilterSpecTest {

    @Test
    fun `param range is validated`() {
        val levels = Filters.POSTERIZE.params.single()
        assertEquals(2f, levels.validate(2f))
        assertEquals(32f, levels.validate(32f))
        assertThrows(IllegalArgumentException::class.java) { levels.validate(1.9f) }
        assertThrows(IllegalArgumentException::class.java) { levels.validate(33f) }
        assertThrows(IllegalArgumentException::class.java) { levels.validate(Float.NaN) }
    }

    @Test
    fun `param definition must be consistent`() {
        assertThrows(IllegalArgumentException::class.java) { FilterParam("x", 5f, min = 6f, max = 10f) }
        assertThrows(IllegalArgumentException::class.java) { FilterParam("x", 5f, min = 10f, max = 1f) }
        assertThrows(IllegalArgumentException::class.java) { FilterParam(" ", 1f, 0f, 2f) }
    }

    @Test
    fun `placeholder colour must be plain RGB`() {
        assertThrows(IllegalArgumentException::class.java) {
            FilterSpec("x", "x", "gl_FragColor = color;", placeholderRgb = 0x1000000)
        }
        assertThrows(IllegalArgumentException::class.java) {
            FilterSpec("x", "x", "gl_FragColor = color;", placeholderRgb = -1)
        }
    }

    @Test
    fun `custom values are substituted as GLSL floats`() {
        val body = Filters.POSTERIZE.resolveBody(mapOf("levels" to 4f))
        assertEquals(true, body.startsWith("float numColors = 4.0;"))
        val vignette = Filters.VIGNETTE.resolveBody(mapOf("outer" to 1f, "inner" to 0.25f))
        assertEquals(true, "smoothstep(1.0, 0.25, d)" in vignette)
    }

    @Test
    fun `unknown or out of range values are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            Filters.POSTERIZE.resolveBody(mapOf("level" to 4f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Filters.POSTERIZE.resolveBody(mapOf("levels" to 64f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            Filters.GRAYSCALE.resolveBody(mapOf("levels" to 4f))
        }
    }

    @Test
    fun `placeholders and params must match`() {
        assertThrows(IllegalArgumentException::class.java) {
            FilterSpec("a", "k", "gl_FragColor = vec4({{x}});")
        }
        assertThrows(IllegalArgumentException::class.java) {
            FilterSpec("a", "k", "gl_FragColor = color;", listOf(FilterParam("x", 1f, 0f, 2f)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            FilterSpec("Bad-Id", "k", "gl_FragColor = color;")
        }
    }

    @Test
    fun `glsl float literal always has a decimal point`() {
        assertEquals("8.0", FilterSpec.glslFloat(8f))
        assertEquals("0.8", FilterSpec.glslFloat(0.8f))
    }
}
