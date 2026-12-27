package io.github.anthonyjo.tintly.camera

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES30
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.anthonyjo.tintly.data.CapturedFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Reads a picture whose four corners differ, so a flip, a mirror or swapped colours all show. */
@RunWith(AndroidJUnit4::class)
class FrameReadbackTest {
    private val width = 6
    private val height = 8

    @Test
    fun picture_comes_back_upright_in_rgba() = withGl {
        fillQuarter(left = true, top = true, 1f, 0f, 0f)
        fillQuarter(left = false, top = true, 0f, 1f, 0f)
        fillQuarter(left = true, top = false, 0f, 0f, 1f)
        fillQuarter(left = false, top = false, 1f, 1f, 1f)

        val readback = FrameReadback()
        assertFalse(readback.poll())
        readback.start(width, height)
        assertTrue(readback.isPending)
        GLES30.glFinish()
        assertTrue(readback.poll())
        val frame = checkNotNull(readback.copy())
        readback.finish()

        assertFalse(readback.isPending)
        assertEquals(CapturedFrame.PixelOrder.RGBA, frame.order)
        assertEquals("top left", listOf(255, 0, 0, 255), frame.pixel(0, 0))
        assertEquals("top right", listOf(0, 255, 0, 255), frame.pixel(width - 1, 0))
        assertEquals("bottom left", listOf(0, 0, 255, 255), frame.pixel(0, height - 1))
        assertEquals("bottom right", listOf(255, 255, 255, 255), frame.pixel(width - 1, height - 1))

        readback.start(width, height) // ready for the next photo
        GLES30.glFinish()
        assertTrue(readback.poll())
        readback.stopCopying() // the preview is going away
        assertNull(readback.copy())
        assertTrue(readback.isStopped)
        readback.discard()
        assertFalse(readback.isPending || readback.isStopped)

        readback.start(width, height) // and comes back
        GLES30.glFinish()
        assertTrue(readback.poll())
        assertEquals(listOf(255, 0, 0, 255), readback.copy()?.pixel(0, 0))
        readback.finish()
    }

    private fun CapturedFrame.pixel(x: Int, y: Int) =
        List(4) { pixels[(y * width + x) * CapturedFrame.BYTES_PER_PIXEL + it].toInt() and 0xFF }

    private fun fillQuarter(left: Boolean, top: Boolean, r: Float, g: Float, b: Float) {
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(if (left) 0 else width / 2, if (top) height / 2 else 0, width / 2, height / 2)
        GLES30.glClearColor(r, g, b, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
    }

    private fun withGl(block: () -> Unit) {
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        check(EGL14.eglInitialize(display, version, 0, version, 1))
        val configs = arrayOfNulls<EGLConfig>(1)
        val attributes = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE,
        )
        check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, IntArray(1), 0))
        val context = EGL14.eglCreateContext(
            display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0,
        )
        val surface = EGL14.eglCreatePbufferSurface(
            display, configs[0], intArrayOf(EGL14.EGL_WIDTH, width, EGL14.EGL_HEIGHT, height, EGL14.EGL_NONE), 0,
        )
        check(EGL14.eglMakeCurrent(display, surface, surface, context))
        try {
            block()
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, surface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }
    }
}
