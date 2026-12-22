package io.atmos.weather.ui

import android.content.Context
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Draws the opening film ([IntroScore]) on a surface and a thread of its own, at the display's top
 * rate and in the exact shape of the window: there is no video, so nothing is cropped or scaled.
 *
 * The app loading underneath cannot make it stutter, and it cannot hold the app up: it never touches
 * the main thread, and any failure ends in [Listener.failed], after which the app simply opens.
 */
internal class IntroStage(context: Context, private val listener: Listener) : SurfaceView(context), SurfaceHolder.Callback {
    /** Called on the main thread. */
    interface Listener { fun shown(); fun standing(); fun finished(); fun failed() }

    private val main = Handler(Looper.getMainLooper())
    private var painter: Painter? = null

    init {
        setZOrderOnTop(true)
        holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        HighRefreshWindow.bindSurface(this)
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        runCatching {
            val rate = if (HighRefreshWindow.highRefresh(context)) DecorFrames.topRate(display) else display?.refreshRate ?: 60f
            val p = painter ?: Painter(context.applicationContext, rate) { what -> main.post { if (painter != null) what(listener) } }.also { painter = it; it.start() }
            p.open(holder.surface, width, height)
        }.onFailure { listener.failed() }
    }
    /** Android takes the surface back when this returns, so the painter must have let go of it by then. */
    override fun surfaceDestroyed(holder: SurfaceHolder) { painter?.close() }

    fun release() { val p = painter ?: return; p.close(); painter = null; p.finish() }

    private class Painter(private val context: Context, rate: Float, private val tell: ((Listener) -> Unit) -> Unit) : HandlerThread("thinn-intro", Process.THREAD_PRIORITY_DISPLAY), Choreographer.FrameCallback {
        private val handler by lazy { Handler(looper) }
        private val step = 1e9 / rate.coerceIn(30f, 240f)
        private val score = IntroScore()
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY; private var gl: EGLContext = EGL14.EGL_NO_CONTEXT; private var config: EGLConfig? = null
        private var window: EGLSurface = EGL14.EGL_NO_SURFACE
        private var width = 0; private var height = 0
        /** Below 1 the picture is worked out smaller and enlarged: only on a phone whose graphics are too slow for every pixel. */
        private var scale = 1f; private var canvas = 0; private var canvasTexture = 0; private var canvasWidth = 0; private var canvasHeight = 0
        // The clock starts a touch early: sound needs a moment to leave the speaker.
        private var t = -.05; private var last = 0L; private var frames = 0; private var slow = 0; private var beat = 1.0
        private var said = 0; private var broken = false

        fun open(surface: Surface, w: Int, h: Int) { handler.post { guard { if (window == EGL14.EGL_NO_SURFACE) attach(surface, w, h) else { width = w; height = h } } } }

        fun close() {
            if (Looper.myLooper() == looper) { detach(); return }
            val done = CountDownLatch(1)
            if (handler.post { detach(); done.countDown() }) runCatching { done.await(400, TimeUnit.MILLISECONDS) }
        }

        fun finish() { handler.post { detach(); if (gl != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, gl); gl = EGL14.EGL_NO_CONTEXT; EGL14.eglReleaseThread() }; quitSafely() }

        private inline fun guard(work: () -> Unit) {
            if (broken) return
            try { work() } catch (e: Exception) { broken = true; android.util.Log.w("ThinnIntro", "opening film skipped", e); detach(); tell { it.failed() } }
        }

        private fun attach(surface: Surface, w: Int, h: Int) {
            if (!surface.isValid) return
            val first = gl == EGL14.EGL_NO_CONTEXT
            if (first) connect()
            window = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(window != EGL14.EGL_NO_SURFACE && EGL14.eglMakeCurrent(display, window, window, gl)) { "surface ${EGL14.eglGetError()}" }
            width = w; height = h
            if (first) { build(); rehearse() }
            last = 0L; Choreographer.getInstance().removeFrameCallback(this); Choreographer.getInstance().postFrameCallback(this)
        }

        private fun detach() {
            Choreographer.getInstance().removeFrameCallback(this)
            if (window == EGL14.EGL_NO_SURFACE) return
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(display, window); window = EGL14.EGL_NO_SURFACE
        }

        private fun connect() {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val version = IntArray(2)
            check(display != EGL14.EGL_NO_DISPLAY && EGL14.eglInitialize(display, version, 0, version, 1)) { "display" }
            val found = arrayOfNulls<EGLConfig>(1); val count = IntArray(1)
            val wish = intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, 0x40, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_NONE)
            check(EGL14.eglChooseConfig(display, wish, 0, found, 0, 1, count, 0) && count[0] > 0) { "config" }
            config = found[0]
            gl = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(gl != EGL14.EGL_NO_CONTEXT) { "context" }
        }

        private var uSize = 0; private var uSun = 0; private var uLight = 0; private var uPane = 0; private var uGlass = 0; private var uEdge = 0; private var uStroke = 0
        private var uWord = 0; private var uSegA = 0; private var uSegP = 0; private var uArcA = 0; private var uArcB = 0; private var uParts = 0

        private fun build() {
            fun shader(kind: Int, text: String): Int {
                val s = GLES30.glCreateShader(kind); GLES30.glShaderSource(s, text); GLES30.glCompileShader(s)
                val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0); check(ok[0] != 0) { "shader " + GLES30.glGetShaderInfoLog(s) }; return s
            }
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, "#version 300 es\nin vec2 at; void main() { gl_Position = vec4(at, 0., 1.); }"))
            GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, context.assets.open("intro/opening.frag").bufferedReader().use { it.readText() }))
            GLES30.glBindAttribLocation(p, 0, "at"); GLES30.glLinkProgram(p)
            val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); check(ok[0] != 0) { "program " + GLES30.glGetProgramInfoLog(p) }
            GLES30.glUseProgram(p)
            fun at(name: String) = GLES30.glGetUniformLocation(p, name)
            uSize = at("size"); uSun = at("sun"); uLight = at("light"); uPane = at("pane"); uGlass = at("glass"); uEdge = at("edge"); uStroke = at("stroke")
            uWord = at("word"); uSegA = at("segA"); uSegP = at("segP"); uArcA = at("arcA"); uArcB = at("arcB"); uParts = at("parts")
            // One triangle larger than the window.
            val buffer = IntArray(1); GLES30.glGenBuffers(1, buffer, 0); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer[0])
            val corners = ByteBuffer.allocateDirect(24).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)); position(0) }
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 24, corners, GLES30.GL_STATIC_DRAW); GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0)
            GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_DITHER)
        }

        /** Before anything is seen, the heaviest moment is drawn unseen: the driver finishes preparing, and the time it takes says how fine a picture this phone can keep up with. */
        private fun rehearse() {
            var ms = Double.MAX_VALUE
            repeat(3) { val from = System.nanoTime(); paint(1.75); GLES30.glFinish(); ms = minOf(ms, (System.nanoTime() - from) / 1e6) }
            val room = step / 1e6 * .45
            if (ms > room) scale = sqrt(room / ms).toFloat().coerceIn(COARSEST, 1f).let { if (it > .92f) 1f else it }
        }

        override fun doFrame(now: Long) {
            if (window == EGL14.EGL_NO_SURFACE) return
            Choreographer.getInstance().postFrameCallback(this)
            guard {
                val gap = if (last == 0L) 0.0 else (now - last) / 1e9
                // Real time, except that a long hold-up is not skipped over.
                t += gap.coerceIn(0.0, .1); last = now; if (gap > .003) beat = minOf(beat, gap)
                // Late again and again: draw a little less finely rather than let the motion break up.
                if (t in .5..3.2) { slow = if (gap > beat * 1.7) slow + 1 else (slow - 1).coerceAtLeast(0); if (slow > 8 && scale > COARSEST) { scale = (scale * .78f).coerceAtLeast(COARSEST); slow = 0 } }
                if (t <= IntroScore.END + .1) { paint(t); check(EGL14.eglSwapBuffers(display, window)) { "swap ${EGL14.eglGetError()}" } }
                if (said == 0) { said = 1; tell { it.shown() } }
                if (said == 1 && t >= IntroScore.STANDING) { said = 2; tell { it.standing() } }
                if (said == 2 && t >= IntroScore.END) { said = 3; tell { it.finished() } }
            }
        }

        private fun paint(at: Double) {
            val w = (width * scale).roundToInt().coerceAtLeast(1); val h = (height * scale).roundToInt().coerceAtLeast(1); val small = scale < 1f
            if (small) canvas(w, h)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, if (small) canvas else 0); GLES30.glViewport(0, 0, w, h)
            score.at(at, w, h)
            GLES30.glUniform2f(uSize, w.toFloat(), h.toFloat()); GLES30.glUniform4fv(uSun, 1, score.sun, 0); GLES30.glUniform4fv(uLight, 1, score.light, 0); GLES30.glUniform4fv(uPane, 1, score.pane, 0)
            score.stroke[3] = (frames++ and 7).toFloat()
            GLES30.glUniform4fv(uGlass, 1, score.glass, 0); GLES30.glUniform4fv(uEdge, 1, score.edge, 0); GLES30.glUniform4fv(uStroke, 1, score.stroke, 0); GLES30.glUniform4fv(uWord, 1, score.word, 0)
            if (score.segmentCount > 0) { GLES30.glUniform4fv(uSegA, score.segmentCount, score.segments, 0); GLES30.glUniform1fv(uSegP, score.segmentCount, score.segmentInk, 0) }
            if (score.arcCount > 0) { GLES30.glUniform4fv(uArcA, score.arcCount, score.arcs, 0); GLES30.glUniform4fv(uArcB, score.arcCount, score.arcOpenings, 0) }
            GLES30.glUniform2i(uParts, score.segmentCount, score.arcCount)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
            if (small) {
                GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, canvas); GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
                GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, width, height, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR)
            }
        }

        private fun canvas(w: Int, h: Int) {
            if (canvas != 0 && w == canvasWidth && h == canvasHeight) return
            val id = IntArray(1)
            if (canvas == 0) { GLES30.glGenFramebuffers(1, id, 0); canvas = id[0] } else { id[0] = canvasTexture; GLES30.glDeleteTextures(1, id, 0) }
            GLES30.glGenTextures(1, id, 0); canvasTexture = id[0]; canvasWidth = w; canvasHeight = h
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, canvasTexture); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, w, h)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, canvas); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, canvasTexture, 0)
            check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) { "canvas" }
        }
        private companion object { const val COARSEST = .35f }
    }
}
