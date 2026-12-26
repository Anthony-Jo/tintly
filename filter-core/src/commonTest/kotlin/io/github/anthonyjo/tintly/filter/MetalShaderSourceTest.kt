package io.github.anthonyjo.tintly.filter

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MetalShaderSourceTest {

    @Test
    fun `every filter puts the same body into GLSL and Metal`() {
        Filters.all.forEach { spec ->
            val body = spec.resolveBody()
            assertTrue(body in ShaderSource.fragment(spec), spec.id)
            assertTrue(body in MetalShaderSource.library(spec), spec.id)
        }
    }

    @Test
    fun `metal source has no GLSL-only declarations or open placeholders`() {
        Filters.all.forEach { spec ->
            val source = MetalShaderSource.library(spec)
            listOf("#version", "precision ", "varying", "uniform", "texture2D(", "{{").forEach {
                assertTrue(it !in source, "${spec.id} contains $it")
            }
        }
    }

    @Test
    fun `param values reach the metal body`() {
        val source = MetalShaderSource.library(Filters.POSTERIZE, mapOf("levels" to 4f))
        assertTrue("float numColors = 4.0;" in source)
    }

    @Test
    fun `reference covers every filter`() {
        assertEquals(0x102030, FilterReference.rgb("none", 0x10, 0x20, 0x30, 0.5, 0.5))
        assertEquals(0xEFDFCF, FilterReference.rgb("invert", 0x10, 0x20, 0x30, 0.5, 0.5))
        assertEquals(0x000000, FilterReference.rgb("posterize", 0x10, 0x10, 0x10, 0.5, 0.5))
        assertEquals(0xFFFFFF, FilterReference.rgb("grayscale", 255, 255, 255, 0.0, 0.0))
        assertEquals(0x102030, FilterReference.rgb("vignette", 0x10, 0x20, 0x30, 0.5, 0.5))
        Filters.all.forEach { FilterReference.rgb(it.id, 1, 2, 3, 0.1, 0.9) }
    }
}
