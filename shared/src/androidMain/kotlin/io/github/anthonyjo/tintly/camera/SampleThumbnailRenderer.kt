package io.github.anthonyjo.tintly.camera

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import io.github.anthonyjo.tintly.filter.FilterSpec
import io.github.anthonyjo.tintly.filter.Filters
import io.github.anthonyjo.tintly.filter.ShaderSource
import io.github.anthonyjo.tintly.filter.ThumbnailAtlas
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Draws one square photo through every filter's fragment shader, the same filter bodies the camera
 * preview uses, and returns one bitmap per filter id. It runs once, on the calling thread, in a
 * short-lived offscreen EGL context of its own, so it never touches the preview's GL thread.
 *
 * 화면 없이 GL을 쓰려면 GLSurfaceView가 대신 해 주던 EGL 준비를 직접 해야 한다([OffscreenEgl]).
 * 실제 그림은 텍스처를 붙인 프레임버퍼(FBO)에 그리고 glReadPixels로 꺼낸다.
 */
class SampleThumbnailRenderer(
    private val filters: List<FilterSpec> = Filters.all,
    private val atlas: ThumbnailAtlas = ThumbnailAtlas(filters.size),
) {
    fun render(photo: Bitmap): Map<String, Bitmap> {
        val egl = OffscreenEgl()
        try {
            return drawAll(photo)
        } finally {
            egl.release()
        }
    }

    private fun drawAll(photo: Bitmap): Map<String, Bitmap> {
        val size = atlas.sizePx
        val ids = IntArray(1)

        // Source photo as a plain 2D texture, linearly filtered (256 px down to the cell size).
        GLES20.glGenTextures(1, ids, 0)
        val photoTexture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, photo, 0)

        // Every filter side by side in one framebuffer.
        GLES20.glGenTextures(1, ids, 0)
        val atlasTexture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexture)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, atlas.widthPx, atlas.heightPx, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        GLES20.glGenFramebuffers(1, ids, 0)
        val framebuffer = ids[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, atlasTexture, 0)
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        check(status == GLES20.GL_FRAMEBUFFER_COMPLETE) { "thumbnail framebuffer incomplete: 0x${Integer.toHexString(status)}" }

        // GLUtils puts the bitmap's top row at t = 0, and the quad maps t = 0 to the bottom of each
        // cell; glReadPixels reads bottom-up, so the rows come back top-down, like a Bitmap.
        val vertices = floatBuffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
        val texCoords = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
        val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)

        filters.forEachIndexed { index, spec ->
            val program = GlPrograms.create(ShaderSource.VERTEX, ShaderSource.fragment(spec, input = ShaderSource.Input.IMAGE))
            try {
                GLES20.glViewport(atlas.cellX(index), 0, size, size)
                GLES20.glUseProgram(program)
                val position = GLES20.glGetAttribLocation(program, "a_Position")
                val texCoord = GLES20.glGetAttribLocation(program, "a_TexCoord")
                GLES20.glEnableVertexAttribArray(position)
                GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, vertices)
                GLES20.glEnableVertexAttribArray(texCoord)
                GLES20.glVertexAttribPointer(texCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords)
                GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "u_TransformMatrix"), 1, false, identity, 0)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoTexture)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "u_Texture"), 0)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GLES20.glDisableVertexAttribArray(position)
                GLES20.glDisableVertexAttribArray(texCoord)
            } finally {
                GLES20.glDeleteProgram(program)
            }
        }

        val pixels = ByteBuffer.allocateDirect(atlas.byteCount).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, atlas.widthPx, atlas.heightPx, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        val error = GLES20.glGetError()
        check(error == GLES20.GL_NO_ERROR) { "thumbnail glReadPixels failed: 0x${Integer.toHexString(error)}" }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glDeleteFramebuffers(1, intArrayOf(framebuffer), 0)
        GLES20.glDeleteTextures(2, intArrayOf(photoTexture, atlasTexture), 0)

        val bytes = ByteArray(atlas.byteCount)
        pixels.rewind()
        pixels.get(bytes)
        return atlas.split(bytes).withIndex().associate { (index, cell) ->
            filters[index].id to Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
                copyPixelsFromBuffer(ByteBuffer.wrap(cell))
            }
        }
    }

    // EGL은 GL과 화면 시스템을 잇는 층이다. display(연결), context(GL 상태), surface(그릴 곳)를 만들어
    // eglMakeCurrent로 지금 스레드에 붙여야 GL 함수가 동작한다. 그림은 FBO에 그리므로 surface는 자리만 채우는 1x1이다.
    /** An EGL context with a 1x1 pbuffer surface, current on this thread until [release]. */
    private class OffscreenEgl {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var surface: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            check(display != EGL14.EGL_NO_DISPLAY) { "no EGL display" }
            val version = IntArray(2)
            check(EGL14.eglInitialize(display, version, 0, version, 1)) { "eglInitialize failed" }
            try {
                val configs = arrayOfNulls<EGLConfig>(1)
                val count = IntArray(1)
                val attributes = intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                    EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                    EGL14.EGL_NONE,
                )
                check(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) {
                    "no RGBA8 pbuffer EGL config"
                }
                val config = configs[0]
                context = EGL14.eglCreateContext(
                    display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
                )
                check(context != EGL14.EGL_NO_CONTEXT) { "eglCreateContext failed: 0x${Integer.toHexString(EGL14.eglGetError())}" }
                surface = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0)
                check(surface != EGL14.EGL_NO_SURFACE) { "eglCreatePbufferSurface failed: 0x${Integer.toHexString(EGL14.eglGetError())}" }
                check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent failed" }
            } catch (error: Exception) {
                release()
                throw error
            }
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            // No eglTerminate: the default display is shared with the preview's GLSurfaceView.
            EGL14.eglReleaseThread()
            surface = EGL14.EGL_NO_SURFACE
            context = EGL14.EGL_NO_CONTEXT
        }
    }

    private companion object {
        fun floatBuffer(vararg values: Float) =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(values).position(0) }
    }
}
