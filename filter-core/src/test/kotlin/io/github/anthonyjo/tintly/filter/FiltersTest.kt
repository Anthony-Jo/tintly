package io.github.anthonyjo.tintly.filter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FiltersTest {

    @Test
    fun `list keeps stage 1 order and ids are unique`() {
        assertEquals(
            listOf("none", "grayscale", "sepia", "invert", "vignette", "posterize"),
            Filters.all.map { it.id },
        )
        assertEquals(Filters.all.size, Filters.all.map { it.id }.toSet().size)
    }

    @Test
    fun `lookup by id falls back to the default`() {
        assertSame(Filters.SEPIA, Filters.byId("sepia"))
        assertNull(Filters.byId("SEPIA"))
        assertSame(Filters.NONE, Filters.byIdOrDefault("unknown"))
        assertSame(Filters.NONE, Filters.byIdOrDefault(null))
        assertEquals(5, Filters.indexOf("posterize"))
        assertEquals(0, Filters.indexOf("unknown"))
    }

    @Test
    fun `every filter has its own placeholder colour`() {
        val colours = Filters.all.map { it.placeholderRgb }
        assertEquals(colours.size, colours.toSet().size)
        colours.forEach { assertTrue(Integer.toHexString(it), it in 0..0xFFFFFF) }
    }

    @Test
    fun `every filter resolves with its defaults`() {
        Filters.all.forEach { spec ->
            val body = spec.resolveBody()
            assertTrue(spec.id, "{{" !in body)
            assertTrue(spec.id, "gl_FragColor" in body)
        }
    }

    /** Stage 1 GLRenderer bodies, copied verbatim. Changing them changes the output colors. */
    @Test
    fun `default shader bodies are identical to stage 1`() {
        val stage1 = mapOf(
            "none" to "gl_FragColor = color;",
            "grayscale" to "float gray = dot(color.rgb, vec3(0.299, 0.587, 0.114));\n    gl_FragColor = vec4(gray, gray, gray, 1.0);",
            "sepia" to "vec3 sepiaColor = vec3(dot(color.rgb, vec3(0.393, 0.769, 0.189)), dot(color.rgb, vec3(0.349, 0.686, 0.168)), dot(color.rgb, vec3(0.272, 0.534, 0.131)));\n    gl_FragColor = vec4(sepiaColor, 1.0);",
            "invert" to "gl_FragColor = vec4(1.0 - color.r, 1.0 - color.g, 1.0 - color.b, 1.0);",
            "vignette" to "float d = distance(v_TexCoord, vec2(0.5, 0.5));\n    float vignette = smoothstep(0.8, 0.4, d);\n    gl_FragColor = vec4(color.rgb * vignette, 1.0);",
            "posterize" to "float numColors = 8.0;\n    gl_FragColor = vec4(floor(color.r * numColors) / numColors, floor(color.g * numColors) / numColors, floor(color.b * numColors) / numColors, 1.0);",
        )
        assertEquals(stage1.keys, Filters.all.map { it.id }.toSet())
        Filters.all.forEach { assertEquals(it.id, stage1.getValue(it.id), it.resolveBody()) }
    }

    @Test
    fun `full fragment shader matches stage 1 template`() {
        val expected = "#version 100\n" +
            "#extension GL_OES_EGL_image_external : require\n" +
            "precision mediump float;\n" +
            "varying vec2 v_TexCoord;\n" +
            "uniform samplerExternalOES u_Texture;\n" +
            "void main() {\n" +
            "  vec4 color = texture2D(u_Texture, v_TexCoord);\n" +
            "  gl_FragColor = vec4(1.0 - color.r, 1.0 - color.g, 1.0 - color.b, 1.0);\n" +
            "}"
        assertEquals(expected, ShaderSource.fragment(Filters.INVERT))
        assertTrue(ShaderSource.VERTEX.startsWith("#version 100\n"))
    }

    @Test
    fun `image shader has the same filter body on a plain 2D texture`() {
        Filters.all.forEach { spec ->
            val camera = ShaderSource.fragment(spec)
            val image = ShaderSource.fragment(spec, input = ShaderSource.Input.IMAGE)
            assertEquals(
                spec.id,
                camera.replace("#extension GL_OES_EGL_image_external : require\n", "").replace("samplerExternalOES", "sampler2D"),
                image,
            )
            assertTrue(spec.id, "samplerExternalOES" !in image && "GL_OES_EGL_image_external" !in image)
        }
    }
}
