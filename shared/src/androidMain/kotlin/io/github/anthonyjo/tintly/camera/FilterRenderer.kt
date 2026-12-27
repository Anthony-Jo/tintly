package io.github.anthonyjo.tintly.camera

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.core.content.ContextCompat
import io.github.anthonyjo.tintly.filter.CaptureStats
import io.github.anthonyjo.tintly.filter.FilterSpec
import io.github.anthonyjo.tintly.filter.Filters
import io.github.anthonyjo.tintly.filter.FrameStats
import io.github.anthonyjo.tintly.filter.ShaderSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * Draws CameraX preview frames (an external OES texture) through the selected filter's fragment
 * shader. All GL work runs on the GLSurfaceView thread; the public methods are thread-safe.
 */
class FilterRenderer(
    private val view: GLSurfaceView,
    private val callbacks: PreviewCallbacks,
    /** The GL context was replaced, so the camera must be given a new surface. GL thread. */
    private val onSurfaceLost: () -> Unit,
    private val filters: List<FilterSpec> = Filters.all,
) : GLSurfaceView.Renderer {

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

    /** While paused there is no current GL context, so GL objects must wait to be freed. */
    @Volatile
    private var paused = false

    private val pendingRequest = AtomicReference<SurfaceRequest?>(null)
    private val captureRequested = AtomicBoolean(false)

    /** A photo was asked for and not answered yet; whoever clears it answers, so exactly once. */
    private val captureOpen = AtomicBoolean(false)

    /** For the performance log: when the preview last came to the front; 0 once its first frame is drawn. */
    @Volatile
    private var resumedAtMs = 0L

    @Volatile
    private var cameraFrameArrived = false

    // GL thread state
    private val programs = HashMap<String, Program>()
    private var textureId = 0
    private var surfaceTexture: SurfaceTexture? = null
    private var width = 0
    private var height = 0
    private val transformMatrix = FloatArray(16)
    private val vertexBuffer = floatBuffer(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val textureBuffer = floatBuffer(0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f)

    private val displayStats = FrameStats(capacity = 30)
    private val perfStats = FrameStats(capacity = 600)
    private val captureStats = CaptureStats()
    private val readback = FrameReadback()
    private val copyExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "TintlyCapture").apply { isDaemon = true }
    }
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

    /** Reads the next drawn frame; answers with exactly one captured or failed callback. */
    fun requestCapture() {
        captureOpen.set(true)
        captureRequested.set(true)
        view.requestRender()
    }

    /** Call right before [GLSurfaceView.onResume]. */
    fun onResumed() {
        paused = false
        cameraFrameArrived = false
        resumedAtMs = SystemClock.elapsedRealtime()
    }

    /** Call right before [GLSurfaceView.onPause]. May wait a moment for a photo being copied. */
    fun onPausing() {
        paused = true
        readback.stopCopying()
    }

    /** Call right after [GLSurfaceView.onPause]. The GL context may or may not survive. */
    fun onPaused() {
        captureRequested.set(false)
        failCapture(IllegalStateException("Preview stopped"))
    }

    fun release() {
        glReady = false
        readback.stopCopying()
        copyExecutor.shutdown()
        captureRequested.set(false)
        failCapture(IllegalStateException("Preview closed"))
        pendingRequest.getAndSet(null)?.willNotProvideSurface()
        view.queueEvent {
            programs.values.forEach { GLES20.glDeleteProgram(it.id) }
            programs.clear()
            if (textureId != 0) GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            surfaceTexture?.release()
            surfaceTexture = null
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val contextReplaced = surfaceTexture != null
        programs.clear() // handles from a lost context are invalid
        readback.forget()
        val compileStartNs = System.nanoTime()
        filters.forEach { spec ->
            programs[spec.id] = createProgram(ShaderSource.VERTEX, ShaderSource.fragment(spec))
        }
        Log.i(PERF_TAG, String.format(Locale.US, "shaders count=%d compileMs=%.1f", filters.size, (System.nanoTime() - compileStartNs) / 1e6))

        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)

        surfaceTexture?.release()
        // Each new camera frame triggers one draw (RENDERMODE_WHEN_DIRTY).
        surfaceTexture = SurfaceTexture(textureId).apply {
            setOnFrameAvailableListener {
                cameraFrameArrived = true
                view.requestRender()
            }
        }
        displayStats.reset()
        perfStats.reset()
        glReady = true
        provideSurfaceIfReady()
        if (contextReplaced) onSurfaceLost()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        val texture = surfaceTexture ?: return
        val startNs = System.nanoTime()
        captureStats.onFrame(startNs)?.let(::logCapture)
        if (readback.isStopped) readback.discard() // a photo cut off by a pause

        texture.updateTexImage()
        texture.getTransformMatrix(transformMatrix)

        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        val currentFilter = filterId
        val program = programs[currentFilter] ?: programs[Filters.default.id] ?: return
        GLES20.glUseProgram(program.id)
        GLES20.glEnableVertexAttribArray(program.position)
        GLES20.glVertexAttribPointer(program.position, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)
        GLES20.glEnableVertexAttribArray(program.texCoord)
        GLES20.glVertexAttribPointer(program.texCoord, 2, GLES20.GL_FLOAT, false, 0, textureBuffer)
        GLES20.glUniformMatrix4fv(program.transform, 1, false, transformMatrix, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, textureId)
        GLES20.glUniform1i(program.texture, 0)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(program.position)
        GLES20.glDisableVertexAttribArray(program.texCoord)

        val drawNs = System.nanoTime() - startNs
        logFirstFrame()
        if (!readback.isPending && captureRequested.getAndSet(false)) {
            captureStats.onCapture(startNs)
            val captureNs = System.nanoTime()
            startCapture()
            captureStats.addRenderThreadTime(System.nanoTime() - captureNs)
        }
        recordStats(currentFilter, startNs, drawNs)
    }

    /**
     * Starts reading back exactly what was just drawn. [collectCapture] delivers it a few
     * milliseconds later, so the preview waits neither for the GPU nor for the copying.
     */
    private fun startCapture() {
        try {
            readback.start(width, height)
            pollCaptureLater()
        } catch (error: Exception) {
            failCapture(error)
        }
    }

    /** Does not depend on the next camera frame, which may be late or never come. */
    private fun pollCaptureLater() {
        view.postDelayed({ view.queueEvent(::collectCapture) }, CAPTURE_POLL_MS)
    }

    private fun collectCapture() {
        if (paused || !readback.isPending) return
        val startNs = System.nanoTime()
        try {
            val ready = readback.poll()
            captureStats.addRenderThreadTime(System.nanoTime() - startNs)
            if (ready) copyExecutor.execute(::deliverCapture) else pollCaptureLater()
        } catch (error: Exception) {
            failCapture(error)
        }
    }

    /** Capture thread. */
    private fun deliverCapture() {
        try {
            val frame = readback.copy() ?: return // the preview stopped, which has been reported
            view.queueEvent(::finishCapture)
            if (captureOpen.compareAndSet(true, false)) callbacks.onFrameCaptured(frame)
        } catch (error: Exception) {
            view.queueEvent(::finishCapture)
            failCapture(error)
        }
    }

    private fun finishCapture() {
        if (paused) return // discarded at the next frame
        val startNs = System.nanoTime()
        readback.finish()
        captureStats.addRenderThreadTime(System.nanoTime() - startNs)
    }

    private fun failCapture(error: Exception) {
        if (captureOpen.compareAndSet(true, false)) callbacks.onCaptureFailed(error)
    }

    /** The first camera picture after coming to the front; earlier draws are empty. */
    private fun logFirstFrame() {
        val resumedAt = resumedAtMs
        if (resumedAt == 0L || !cameraFrameArrived) return
        resumedAtMs = 0L
        val now = SystemClock.elapsedRealtime()
        Log.i(PERF_TAG, "firstFrame sinceResumeMs=${now - resumedAt} sinceProcessStartMs=${now - Process.getStartElapsedRealtime()}")
    }

    private fun logCapture(s: CaptureStats.Summary) {
        Log.i(
            PERF_TAG,
            String.format(
                Locale.US, "capture renderThreadMs=%.2f longestFrameMs=%.2f size=%dx%d",
                s.renderThreadMs, s.longestFrameMs, width, height,
            ),
        )
    }

    private fun recordStats(currentFilter: String, startNs: Long, drawNs: Long) {
        if (currentFilter != perfFilterId) {
            perfFilterId = currentFilter
            perfStats.reset()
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
                    ),
                )
            }
            perfStats.reset()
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
        val id = GlPrograms.create(vertexSource, fragmentSource)
        return Program(
            id = id,
            position = GLES20.glGetAttribLocation(id, "a_Position"),
            texCoord = GLES20.glGetAttribLocation(id, "a_TexCoord"),
            texture = GLES20.glGetUniformLocation(id, "u_Texture"),
            transform = GLES20.glGetUniformLocation(id, "u_TransformMatrix"),
        )
    }

    private companion object {
        const val PERF_TAG = "TintlyPerf"
        const val CAPTURE_POLL_MS = 4L
        const val DISPLAY_INTERVAL_NS = 500_000_000L
        const val PERF_INTERVAL_NS = 5_000_000_000L

        fun floatBuffer(vararg values: Float): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(values).position(0) }
    }
}
