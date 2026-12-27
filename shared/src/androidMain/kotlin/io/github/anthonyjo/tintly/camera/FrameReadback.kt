package io.github.anthonyjo.tintly.camera

import android.opengl.GLES30
import io.github.anthonyjo.tintly.data.CapturedFrame
import java.nio.ByteBuffer

/**
 * Reads the current framebuffer without making the GL thread wait for the GPU: [start] copies it
 * into a pixel buffer on the GPU, [poll] picks the pixels up once a fence says they are there.
 * One read at a time. GL thread only, except [forget].
 */
internal class FrameReadback {
    private var buffer = 0
    private var fence = 0L
    private var width = 0
    private var height = 0

    val isPending: Boolean get() = fence != 0L

    /** Throws if the read cannot be started. */
    fun start(width: Int, height: Int) {
        check(!isPending) { "A frame is already being read" }
        check(width > 0 && height > 0) { "Surface has no size yet" }
        this.width = width
        this.height = height
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) Unit // only errors from here on count
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        buffer = ids[0]
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, byteCount, null, GLES30.GL_STREAM_READ)
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, 0)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        val error = GLES30.glGetError()
        if (error == GLES30.GL_NO_ERROR) fence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        if (fence == 0L) {
            deleteBuffer()
            error("glReadPixels failed: 0x${Integer.toHexString(error)}")
        }
    }

    /** Null while the GPU is still working (or nothing was started). Throws if the read failed. */
    fun poll(): CapturedFrame? {
        if (!isPending) return null
        val status = GLES30.glClientWaitSync(fence, 0, 0) // looks, never waits
        if (status == GLES30.GL_TIMEOUT_EXPIRED) return null
        GLES30.glDeleteSync(fence)
        fence = 0L
        try {
            check(status != GLES30.GL_WAIT_FAILED) { "Waiting for the frame failed" }
            return CapturedFrame(width, height, copyTopRowFirst(), CapturedFrame.PixelOrder.RGBA)
        } finally {
            deleteBuffer()
        }
    }

    /** Drops a pending read whose GL context is gone. The GL thread must not be running. */
    fun forget() {
        fence = 0L
        buffer = 0
    }

    private val byteCount get() = width * height * CapturedFrame.BYTES_PER_PIXEL

    /** GL's first row is the bottom one, so the only copy also turns the picture over. */
    private fun copyTopRowFirst(): ByteArray {
        val rowBytes = width * CapturedFrame.BYTES_PER_PIXEL
        val pixels = ByteArray(byteCount)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        try {
            val mapped = checkNotNull(
                GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, byteCount, GLES30.GL_MAP_READ_BIT) as ByteBuffer?,
            ) { "The frame could not be mapped" }
            for (row in 0 until height) {
                mapped.position(row * rowBytes)
                mapped.get(pixels, (height - 1 - row) * rowBytes, rowBytes)
            }
            check(GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)) { "The frame was lost while reading" }
        } finally {
            GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        }
        return pixels
    }

    private fun deleteBuffer() {
        GLES30.glDeleteBuffers(1, intArrayOf(buffer), 0)
        buffer = 0
    }
}
