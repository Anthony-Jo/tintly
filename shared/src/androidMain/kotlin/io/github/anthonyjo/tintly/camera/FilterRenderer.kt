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
 *
 * GL 함수는 컨텍스트가 붙은 스레드에서만 동작한다. 그래서 다른 스레드에서 온 요청은 값만 바꿔 두거나
 * `view.queueEvent`로 GL 스레드에 넘긴다.
 */
class FilterRenderer(
    private val view: GLSurfaceView,
    private val callbacks: PreviewCallbacks,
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
    // 화면을 덮는 사각형의 네 꼭짓점(x, y)과 텍스처 좌표. 네이티브 드라이버가 주소로 읽으므로 direct 버퍼여야 한다.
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

    // CameraX의 Surface 요청과 GL 준비(onSurfaceCreated)는 어느 쪽이 먼저 올지 모른다. 요청을 보관해 두고
    // 양쪽에서 모두 provideSurfaceIfReady()를 불러, 둘 다 갖춰졌을 때 한 번만 응답한다.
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
        cameraFrameArrived = false
        resumedAtMs = SystemClock.elapsedRealtime()
    }

    /** Call right before [GLSurfaceView.onPause]. May wait a moment for a photo being copied. */
    fun onContextLosing() = readback.stopCopying()

    /** Call right after [GLSurfaceView.onPause]: the EGL context and its textures are gone. */
    fun onContextLost() {
        glReady = false
        readback.forget()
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

    /** 처음 한 번이 아니라 컨텍스트가 새로 생길 때마다, 즉 앱이 돌아올 때마다 불린다. */
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        programs.clear() // handles from a lost context are invalid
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

        // 가장 최근 카메라 프레임을 OES 텍스처에 붙인다. 행렬에는 센서 방향에 맞춘 회전과 잘라낼 영역이 들어 있어
        // 텍스처 좌표에 곱해야 그림이 바로 선다.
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
        // 화면에 내보내기(eglSwapBuffers) 전이라, 방금 필터를 입혀 그린 그림이 아직 프레임버퍼에 있다.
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
        if (!readback.isPending) return
        val startNs = System.nanoTime()
        try {
            val ready = readback.poll()
            captureStats.addRenderThreadTime(System.nanoTime() - startNs)
            // 매핑된 GPU 메모리는 읽기가 느릴 수 있어 복사는 촬영 스레드에 맡기고, 버퍼 정리만 GL 스레드로 되돌린다.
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
        // 카메라는 Surface에 쓰고 GL은 같은 버퍼를 텍스처로 읽으므로, CPU로 픽셀을 복사하지 않는다.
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
