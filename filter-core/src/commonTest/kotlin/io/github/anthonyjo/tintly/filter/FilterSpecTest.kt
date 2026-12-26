package io.github.anthonyjo.tintly.filter

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.Test

class FilterSpecTest {

    @Test
    fun `param range is validated`() {
        val levels = Filters.POSTERIZE.params.single()
        assertEquals(2f, levels.validate(2f))
        assertEquals(32f, levels.validate(32f))
        assertFailsWith<IllegalArgumentException> { levels.validate(1.9f) }
        assertFailsWith<IllegalArgumentException> { levels.validate(33f) }
        assertFailsWith<IllegalArgumentException> { levels.validate(Float.NaN) }
    }

    @Test
    fun `param definition must be consistent`() {
        assertFailsWith<IllegalArgumentException> { FilterParam("x", 5f, min = 6f, max = 10f) }
        assertFailsWith<IllegalArgumentException> { FilterParam("x", 5f, min = 10f, max = 1f) }
        assertFailsWith<IllegalArgumentException> { FilterParam(" ", 1f, 0f, 2f) }
    }

    @Test
    fun `placeholder colour must be plain RGB`() {
        assertFailsWith<IllegalArgumentException> {
            FilterSpec("x", "x", "gl_FragColor = color;", placeholderRgb = 0x1000000)
        }
        assertFailsWith<IllegalArgumentException> {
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
        assertFailsWith<IllegalArgumentException> {
            Filters.POSTERIZE.resolveBody(mapOf("level" to 4f))
        }
        assertFailsWith<IllegalArgumentException> {
            Filters.POSTERIZE.resolveBody(mapOf("levels" to 64f))
        }
        assertFailsWith<IllegalArgumentException> {
            Filters.GRAYSCALE.resolveBody(mapOf("levels" to 4f))
        }
    }

    @Test
    fun `placeholders and params must match`() {
        assertFailsWith<IllegalArgumentException> {
            FilterSpec("a", "k", "gl_FragColor = vec4({{x}});")
        }
        assertFailsWith<IllegalArgumentException> {
            FilterSpec("a", "k", "gl_FragColor = color;", listOf(FilterParam("x", 1f, 0f, 2f)))
        }
        assertFailsWith<IllegalArgumentException> {
            FilterSpec("Bad-Id", "k", "gl_FragColor = color;")
        }
    }

    @Test
    fun `glsl float literal always has a decimal point`() {
        assertEquals("8.0", FilterSpec.glslFloat(8f))
        assertEquals("0.8", FilterSpec.glslFloat(0.8f))
    }
}
