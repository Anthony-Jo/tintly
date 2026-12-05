package io.github.anthonyjo.tintly.camera

import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext
import android.opengl.GLES20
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Locale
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
    private val callbacks: Callbacks,
    private val filters: List<FilterSpec> = Filters.all,
) : GLSurfaceView.Renderer {

    interface Callbacks {
        /** About twice a second, on the GL thread. */
        fun onFrameStats(summary: FrameStats.Summary)
        fun onFrameCaptured(frame: CapturedFrame)
        fun onCaptureFailed(error: Throwable)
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

    fun release() {
        glReady = false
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
        displayStats.reset()
        perfStats.reset()
        glReady = true
        provideSurfaceIfReady()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        this.width = width
        this.height = height
        GLES20.glViewport(0, 0, width, height)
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
        if (captureRequested.getAndSet(false)) capture()
        recordStats(currentFilter, startNs, drawNs)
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
        const val DISPLAY_INTERVAL_NS = 500_000_000L
        const val PERF_INTERVAL_NS = 5_000_000_000L

        fun floatBuffer(vararg values: Float): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
                .apply { put(values).position(0) }
    }
}
