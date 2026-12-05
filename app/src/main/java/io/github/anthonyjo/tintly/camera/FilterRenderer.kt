package io.github.anthonyjo.tintly.camera

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import android.view.Surface
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.core.content.ContextCompat
import io.github.anthonyjo.tintly.data.CapturedFrame
import io.github.anthonyjo.tintly.filter.FilterSpec
import io.github.anthonyjo.tintly.filter.Filters
import io.github.anthonyjo.tintly.filter.FrameStats
import io.github.anthonyjo.tintly.filter.ShaderSource
import io.github.anthonyjo.tintly.filter.ThumbnailConfig
import io.github.anthonyjo.tintly.filter.ThumbnailScheduler
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Draws CameraX preview frames (an external OES texture) through the selected filter's fragment
 * shader. Every [ThumbnailConfig.intervalMs] it also draws the same frame, centre-cropped to a
 * square, through every filter into a small offscreen atlas and hands the results out as
 * thumbnails. All GL work runs on the GLSurfaceView thread; the public methods are thread-safe.
 */
class FilterRenderer(
    private val view: GLSurfaceView,
    private val callbacks: Callbacks,
    private val filters: List<FilterSpec> = Filters.all,
    thumbnailConfig: ThumbnailConfig = ThumbnailConfig(),
) : GLSurfaceView.Renderer {

    interface Callbacks {
        /** About twice a second, on the GL thread. */
        fun onFrameStats(summary: FrameStats.Summary)
        fun onFrameCaptured(frame: CapturedFrame)
        fun onCaptureFailed(error: Throwable)

        /** One square bitmap per filter id, on a background thread. The bitmaps are new each time. */
        fun onThumbnails(thumbnails: Map<String, Bitmap>)
    }

    private class Program(
        val id: Int,
        val position: Int,
        val texCoord: Int,
        val texture: Int,
        val transform: Int,
    )

    @Volatile
    private var filterId: String = Filters.default.id

    @Volatile
    private var glReady = false

    @Volatile
    private var inForeground = true

    @Volatile
    private var pickerVisible = true

    private val pendingRequest = AtomicReference<SurfaceRequest?>(null)
    private val captureRequested = AtomicBoolean(false)

    // GL thread state
    private val programs = HashMap<String, Program>()
    private var textureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var width = 0
    private var height = 0
    private val transformMatrix = FloatArray(16)
    private val vertexBuffer = floatBuffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val textureBuffer = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)

    // Thumbnails (GL thread): all filters side by side in one texture, read back in one call.
    private val thumbnails = ThumbnailScheduler(thumbnailConfig)
    private val thumbSize = thumbnailConfig.sizePx
    private val thumbVertexBuffer = floatBuffer(-1f, 1f, 1f, 1f, -1f, -1f, 1f, -1f) // y flipped: rows come out top-down
    private val thumbTextureBuffer = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)
    private var atlasTexture = 0
    private var atlasFramebuffer = 0
    private val atlasWidth = filters.size * thumbSize
    private val atlasBytes = atlasWidth * thumbSize * CapturedFrame.BYTES_PER_PIXEL
    private var readbackBuffer = 0 // GL_PIXEL_PACK_BUFFER: glReadPixels returns at once, no GPU stall
    private var readbackFence = 0L // signalled when the pixels are in readbackBuffer; 0 = none pending
    private var thumbRenders = 0
    private var thumbTotalNs = 0L

    // Turning pixels into bitmaps is CPU work that does not need GL: keep it off the GL thread.
    private val bitmapExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TintlyThumbs").apply { isDaemon = true }
    }

    private val displayStats = FrameStats(capacity = 30)
    private val perfStats = FrameStats(capacity = 600)
    private var perfFilterId = filterId
    private var lastDisplayReportNs = 0L
    private var lastPerfReportNs = 0L

    /** Give this to [Preview.setSurfaceProvider]. */
    val surfaceProvider = Preview.SurfaceProvider { request ->
        pendingRequest.getAndSet(request)?.willNotProvideSurface()
        view.queueEvent { provideSurfaceIfReady() }
    }

    fun setFilter(id: String) {
        filterId = id
        view.requestRender()
    }

    /** Saves the next drawn frame. */
    fun requestCapture() {
        captureRequested.set(true)
        view.requestRender()
    }

    /** Call right after [GLSurfaceView.onPause]: the EGL context and its textures are gone. */
    fun onContextLost() {
        glReady = false
    }

    /** False while the app is in the background: thumbnails stop. */
    fun setInForeground(foreground: Boolean) {
        inForeground = foreground
    }

    /** False while the filter picker is off screen: thumbnails stop. */
    fun setPickerVisible(visible: Boolean) {
        pickerVisible = visible
        view.requestRender()
    }

    fun release() {
        glReady = false
        pendingRequest.getAndSet(null)?.willNotProvideSurface()
        view.queueEvent {
            programs.values.forEach { GLES20.glDeleteProgram(it.id) }
            programs.clear()
            if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            deleteAtlas()
            surfaceTexture?.release()
            bitmapExecutor.shutdown()
            surfaceTexture = null
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        programs.clear() // handles from a lost context are invalid
        filters.forEach { spec ->
            programs[spec.id] = createProgram(ShaderSource.VERTEX, ShaderSource.fragment(spec))
        }

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)

        surfaceTexture?.release()
        // Each new camera frame triggers one draw (RENDERMODE_WHEN_DIRTY).
        surfaceTexture = SurfaceTexture(textureId).apply {
            setOnFrameAvailableListener { view.requestRender() }
        }
        // Atlas handles from a lost context are invalid too; recreate on the next thumbnail pass.
        atlasTexture = 0
        atlasFramebuffer = 0
        readbackBuffer = 0
        readbackFence = 0L
        thumbnails.reset()
        displayStats.reset()
        perfStats.reset()
        glReady = true
        provideSurfaceIfReady()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
        GLES20.glViewport(0, 0, width, height)
        setThumbnailCrop(width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val texture = surfaceTexture ?: return
        val startNs = System.nanoTime()

        texture.updateTexImage()
        texture.getTransformMatrix(transformMatrix)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val currentFilter = filterId
        val program = programs[currentFilter] ?: programs[Filters.default.id] ?: return
        drawQuad(program, vertexBuffer, textureBuffer)

        val drawNs = System.nanoTime() - startNs
        if (captureRequested.getAndSet(false)) capture()
        updateThumbnailsIfDue(startNs)
        recordStats(currentFilter, startNs, drawNs)
    }

    private fun drawQuad(program: Program, vertices: FloatBuffer, texCoords: FloatBuffer) {
        GLES20.glUseProgram(program.id)
        GLES20.glEnableVertexAttribArray(program.position)
        GLES20.glVertexAttribPointer(program.position, 2, GLES20.GL_FLOAT, false, 0, vertices)
        GLES20.glEnableVertexAttribArray(program.texCoord)
        GLES20.glVertexAttribPointer(program.texCoord, 2, GLES20.GL_FLOAT, false, 0, texCoords)
        GLES20.glUniformMatrix4fv(program.transform, 1, false, transformMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(program.texture, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(program.position)
        GLES20.glDisableVertexAttribArray(program.texCoord)
    }

    /** The centre square of what the preview shows, in the preview's texture coordinates. */
    private fun setThumbnailCrop(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        var x0 = 0f
        var x1 = 1f
        var y0 = 0f
        var y1 = 1f
        if (height > width) {
            val half = width.toFloat() / height / 2f
            y0 = 0.5f - half
            y1 = 0.5f + half
        } else {
            val half = height.toFloat() / width / 2f
            x0 = 0.5f - half
            x1 = 0.5f + half
        }
        thumbTextureBuffer.put(floatArrayOf(x0, y0, x1, y0, x0, y1, x1, y1)).position(0)
    }

    private fun updateThumbnailsIfDue(nowNs: Long) {
        collectThumbnailsIfReady()
        val active = inForeground && pickerVisible
        if (thumbnails.setActive(active)) {
            Log.i(THUMB_TAG, if (active) "thumbnails resumed" else "thumbnails paused (foreground=$inForeground picker=$pickerVisible)")
        }
        if (readbackFence != 0L || !thumbnails.isDue(nowNs) || width == 0 || height == 0) return
        thumbnails.onRendered(nowNs)
        val startNs = System.nanoTime()
        try {
            renderThumbnails()
        } catch (error: Exception) {
            Log.w(THUMB_TAG, "thumbnail pass failed", error)
        } finally {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, width, height)
        }
        recordThumbnailTime(System.nanoTime() - startNs)
    }

    /**
     * Draws the current camera frame through every filter, one [thumbSize] square each, into the
     * atlas and starts an asynchronous read into [readbackBuffer]. [collectThumbnailsIfReady] picks
     * the pixels up on a later frame, once the GPU has finished.
     */
    private fun renderThumbnails() {
        ensureAtlas()
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, atlasFramebuffer)
        // Scaling ~1440 px down to ~160 px: sample with LINEAR for this pass only so the thumbnails do
        // not shimmer; the preview keeps NEAREST (its 1:1 output is unchanged).
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        filters.forEachIndexed { index, spec ->
            val program = programs[spec.id] ?: return@forEachIndexed
            GLES20.glViewport(index * thumbSize, 0, thumbSize, thumbSize)
            drawQuad(program, thumbVertexBuffer, thumbTextureBuffer)
        }
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)

        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, readbackBuffer)
        GLES30.glReadPixels(0, 0, atlasWidth, thumbSize, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, 0)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        val error = GLES20.glGetError()
        check(error == GLES20.GL_NO_ERROR) { "thumbnail glReadPixels failed: 0x${Integer.toHexString(error)}" }
        readbackFence = GLES30.glFenceSync(GLES30.GL_SYNC_GPU_COMMANDS_COMPLETE, 0)
    }

    /** If the last thumbnail read has finished on the GPU, copies the pixels out and builds bitmaps off-thread. */
    private fun collectThumbnailsIfReady() {
        val fence = readbackFence
        if (fence == 0L) return
        val status = GLES30.glClientWaitSync(fence, 0, 0) // poll, never wait
        if (status == GLES30.GL_TIMEOUT_EXPIRED) return
        GLES30.glDeleteSync(fence)
        readbackFence = 0L
        if (status == GLES30.GL_WAIT_FAILED) {
            Log.w(THUMB_TAG, "thumbnail fence failed: 0x${Integer.toHexString(GLES20.glGetError())}")
            return
        }
        val startNs = System.nanoTime()
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, readbackBuffer)
        val mapped = GLES30.glMapBufferRange(GLES30.GL_PIXEL_PACK_BUFFER, 0, atlasBytes, GLES30.GL_MAP_READ_BIT) as ByteBuffer?
        val pixels = mapped?.let { source ->
            ByteBuffer.allocate(atlasBytes).also { copy ->
                copy.put(source.order(ByteOrder.nativeOrder()))
                copy.rewind()
            }
        }
        GLES30.glUnmapBuffer(GLES30.GL_PIXEL_PACK_BUFFER)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
        recordThumbnailTime(System.nanoTime() - startNs)
        if (pixels == null) {
            Log.w(THUMB_TAG, "thumbnail buffer could not be mapped")
            return
        }
        bitmapExecutor.execute { deliverThumbnails(pixels) }
    }

    /** Background thread: splits the atlas pixels into one bitmap per filter. */
    private fun deliverThumbnails(pixels: ByteBuffer) {
        val startNs = System.nanoTime()
        val atlas = Bitmap.createBitmap(atlasWidth, thumbSize, Bitmap.Config.ARGB_8888)
        atlas.copyPixelsFromBuffer(pixels)
        val result = filters.withIndex().associate { (index, spec) ->
            spec.id to Bitmap.createBitmap(atlas, index * thumbSize, 0, thumbSize, thumbSize)
        }
        atlas.recycle()
        callbacks.onThumbnails(result)
        Log.d(
            THUMB_TAG,
            String.format(Locale.US, "delivered %d thumbnails (bitmaps %.2f ms)", result.size, (System.nanoTime() - startNs) / 1_000_000.0),
        )
    }

    private fun recordThumbnailTime(ns: Long) {
        thumbRenders++
        thumbTotalNs += ns
    }

    private fun ensureAtlas() {
        if (atlasFramebuffer != 0) return
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        atlasTexture = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTexture)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, atlasWidth, thumbSize, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glGenFramebuffers(1, ids, 0)
        atlasFramebuffer = ids[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, atlasFramebuffer)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, atlasTexture, 0,
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            deleteAtlas()
            error("thumbnail framebuffer incomplete: 0x${Integer.toHexString(status)}")
        }
        GLES30.glGenBuffers(1, ids, 0)
        readbackBuffer = ids[0]
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, readbackBuffer)
        GLES30.glBufferData(GLES30.GL_PIXEL_PACK_BUFFER, atlasBytes, null, GLES30.GL_STREAM_READ)
        GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER, 0)
    }

    private fun deleteAtlas() {
        if (readbackFence != 0L) GLES30.glDeleteSync(readbackFence)
        if (readbackBuffer != 0) GLES30.glDeleteBuffers(1, intArrayOf(readbackBuffer), 0)
        if (atlasFramebuffer != 0) GLES20.glDeleteFramebuffers(1, intArrayOf(atlasFramebuffer), 0)
        if (atlasTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(atlasTexture), 0)
        readbackFence = 0L
        readbackBuffer = 0
        atlasFramebuffer = 0
        atlasTexture = 0
    }

    /** Option (a) from the stage 2 comparison: read back exactly what was just drawn. */
    private fun capture() {
        try {
            check(width > 0 && height > 0) { "Surface has no size yet" }
            val buffer = ByteBuffer.allocateDirect(width * height * CapturedFrame.BYTES_PER_PIXEL)
                .order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
            val error = GLES20.glGetError()
            check(error == GLES20.GL_NO_ERROR) { "glReadPixels failed: 0x${Integer.toHexString(error)}" }
            val bytes = ByteArray(buffer.capacity())
            buffer.rewind()
            buffer.get(bytes)
            callbacks.onFrameCaptured(CapturedFrame(width, height, bytes))
        } catch (error: Exception) {
            callbacks.onCaptureFailed(error)
        }
    }

    private fun recordStats(currentFilter: String, startNs: Long, drawNs: Long) {
        if (currentFilter != perfFilterId) {
            perfFilterId = currentFilter
            perfStats.reset()
            thumbRenders = 0
            thumbTotalNs = 0
            lastPerfReportNs = startNs
        }
        displayStats.onFrame(startNs, drawNs)
        perfStats.onFrame(startNs, drawNs)

        if (startNs - lastDisplayReportNs >= DISPLAY_INTERVAL_NS) {
            lastDisplayReportNs = startNs
            displayStats.summary()?.let(callbacks::onFrameStats)
        }
        if (startNs - lastPerfReportNs >= PERF_INTERVAL_NS) {
            lastPerfReportNs = startNs
            perfStats.summary()?.let { s ->
                Log.i(
                    PERF_TAG,
                    String.format(
                        Locale.US,
                        "filter=%s frames=%d fps=%.2f avgFrameMs=%.2f p95FrameMs=%.2f avgDrawMs=%.3f size=%dx%d",
                        currentFilter, s.frames, s.fps, s.avgFrameMs, s.p95FrameMs, s.avgDrawMs, width, height,
                    ) + String.format(
                        Locale.US,
                        " thumbGlCalls=%d avgThumbGlMs=%.2f",
                        thumbRenders,
                        if (thumbRenders == 0) 0.0 else thumbTotalNs / thumbRenders / 1_000_000.0,
                    ),
                )
            }
            perfStats.reset()
            thumbRenders = 0
            thumbTotalNs = 0
        }
    }

    private fun provideSurfaceIfReady() {
        val texture = surfaceTexture
        if (!glReady || texture == null) return
        val request = pendingRequest.getAndSet(null) ?: return
        texture.setDefaultBufferSize(request.resolution.width, request.resolution.height)
        val surface = Surface(texture)
        request.provideSurface(surface, ContextCompat.getMainExecutor(view.context)) { surface.release() }
    }

    private fun createProgram(vertexSource: String, fragmentSource: String): Program {
        val vertex = loadShader(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fragment = loadShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val id = GLES20.glCreateProgram()
        GLES20.glAttachShader(id, vertex)
        GLES20.glAttachShader(id, fragment)
        GLES20.glLinkProgram(id)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] == 0) {
            val info = GLES20.glGetProgramInfoLog(id)
            GLES20.glDeleteProgram(id)
            throw IllegalStateException("Could not link program: $info")
        }
        GLES20.glDeleteShader(vertex) // flagged; freed with the program
        GLES20.glDeleteShader(fragment)
        return Program(
            id = id,
            position = GLES20.glGetAttribLocation(id, "a_Position"),
            texCoord = GLES20.glGetAttribLocation(id, "a_TexCoord"),
            texture = GLES20.glGetUniformLocation(id, "u_Texture"),
            transform = GLES20.glGetUniformLocation(id, "u_TransformMatrix"),
        )
    }

    private fun loadShader(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val info = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw IllegalStateException("Could not compile shader $type: $info")
        }
        return shader
    }

    private companion object {
        const val PERF_TAG = "TintlyPerf"
        const val THUMB_TAG = "TintlyThumbs"
        const val DISPLAY_INTERVAL_NS = 500_000_000L
        const val PERF_INTERVAL_NS = 5_000_000_000L

        fun floatBuffer(vararg values: Float): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(values).position(0) }
    }
}
