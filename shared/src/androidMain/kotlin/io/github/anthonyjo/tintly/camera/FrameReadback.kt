package io.github.anthonyjo.tintly.camera

import android.opengl.GLES30
import io.github.anthonyjo.tintly.data.CapturedFrame
import java.nio.ByteBuffer

/**
 * Reads the current framebuffer without holding up the GL thread:
 * 1. [start] copies it into a pixel buffer on the GPU,
 * 2. [poll] maps that buffer once a fence says the GPU is done,
 * 3. [copy] takes the pixels out on a background thread. Mapped GPU memory can be slow to read:
 *    on a Galaxy A34 this step made the GL thread lose more time than a plain glReadPixels,
 * 4. [finish] frees the buffer.
 *
 * One read at a time. GL thread only, except [copy], [stopCopying] and [forget].
 *
 * 평범한 glReadPixels는 GPU가 앞의 그리기를 모두 끝낼 때까지 GL 스레드를 세운다. PBO(pixel buffer object)는
 * GPU 쪽에 두는 픽셀 버퍼이고, 펜스는 "여기까지 끝났는지" 물어볼 수 있는 표시다. 둘을 쓰면 기다리지 않고
 * 읽기를 맡긴 뒤 나중에 확인할 수 있다.
 */
internal class FrameReadback {
    private var buffer = 0
    private var fence = 0L
    private var width = 0
    private var height = 0

    /** Guards [mapped] and [stopped]: the mapped memory must not go away during a [copy]. */
    private val lock = Any()
    private var mapped: ByteBuffer? = null
    private var stopped = false

    val isPending: Boolean get() = buffer != 0

    /** Throws if the read cannot be started. */
    fun start(width: Int, height: Int) {
        check(!isPending) { "A frame is already being read" }
        check(width > 0 && height > 0) { "Surface has no size yet" }
        this.width = width
        this.height = height
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            // Only errors from here on count.
        }
        val ids = IntArray(1)
        GLES30.glGenBuffers(1, ids, 0)
        buffer = ids[0]
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, byteCount, null, GLES30.GL_STREAM_READ)
        // PBO가 연결되어 있으면 마지막 인자는 메모리가 아니라 PBO 안의 시작 위치다. 복사를 예약만 하고 바로 돌아온다.
        GLES30.glReadPixels(0, 0, width, height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, 0)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        val error = GLES30.glGetError()
        if (error == GLES30.GL_NO_ERROR) fence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
        if (fence == 0L) {
            deleteBuffer()
            error("glReadPixels failed: 0x${Integer.toHexString(error)}")
        }
    }

    /** True once the pixels are ready for [copy]; false while the GPU is working. Throws if the read failed. */
    fun poll(): Boolean {
        if (fence == 0L) return false
        val status = GLES30.glClientWaitSync(fence, 0, 0) // looks, never waits
        if (status == GLES30.GL_TIMEOUT_EXPIRED) return false
        GLES30.glDeleteSync(fence)
        fence = 0L
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        val pixels = if (status == GLES30.GL_WAIT_FAILED) {
            null
        } else {
            GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, byteCount, GLES30.GL_MAP_READ_BIT) as ByteBuffer?
        }
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        if (pixels == null) {
            deleteBuffer()
            error("The frame could not be read")
        }
        // 매핑: GPU 버퍼를 CPU가 읽을 수 있는 ByteBuffer로 보이게 한다. unmap하면 이 주소는 더 이상 쓸 수 없다.
        synchronized(lock) { if (!stopped) mapped = pixels }
        return true
    }

    /**
     * Any thread. GL's first row is the bottom one, so the only copy also turns the picture over.
     * Null if [stopCopying] came first.
     */
    fun copy(): CapturedFrame? = synchronized(lock) {
        val source = mapped ?: return null
        mapped = null
        val rowBytes = width * CapturedFrame.BYTES_PER_PIXEL
        val pixels = ByteArray(byteCount)
        for (row in 0 until height) {
            source.position(row * rowBytes)
            source.get(pixels, (height - 1 - row) * rowBytes, rowBytes)
        }
        CapturedFrame(width, height, pixels, CapturedFrame.PixelOrder.RGBA)
    }

    /** Frees the buffer after [copy]. */
    fun finish() {
        if (!isPending) return
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, buffer)
        GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        deleteBuffer()
    }

    /** Call before the GL context goes away: waits for a [copy] in progress and allows no other. */
    fun stopCopying() = synchronized(lock) {
        stopped = true
        mapped = null
    }

    /** Drops everything from a lost GL context and allows new reads. The GL thread must not be running. */
    fun forget() {
        fence = 0L
        buffer = 0
        synchronized(lock) {
            stopped = false
            mapped = null
        }
    }

    private val byteCount get() = width * height * CapturedFrame.BYTES_PER_PIXEL

    private fun deleteBuffer() {
        GLES30.glDeleteBuffers(1, intArrayOf(buffer), 0)
        buffer = 0
    }
}
