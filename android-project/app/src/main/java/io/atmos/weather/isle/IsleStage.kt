package io.atmos.weather.isle

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import io.atmos.weather.widgets.game.three.AndroidGl
import java.util.concurrent.ConcurrentLinkedQueue

/** Paints the island on a thread of its own, at the screen's highest rate, and rests when nobody looks. */
internal class IsleStage(private val land: Island, private val still: Boolean, private val power: android.os.PerformanceHintManager? = null) {
    /** What the display runs at now. */ @Volatile var hz = 60f; private val pace = Pace(); private var hint: android.os.PerformanceHintManager.Session? = null; private var asked = 0L
    private val thread = HandlerThread("isle", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }; private val hand = Handler(thread.looper); private val ui = Handler(Looper.getMainLooper())
    private var display: EGLDisplay? = null; private var context: EGLContext? = null; private var config: EGLConfig? = null; private var surface: EGLSurface? = null; private var texture: SurfaceTexture? = null; private var painter: IslePainter? = null; private var w = 0; private var h = 0
    private val todo = ConcurrentLinkedQueue<() -> Unit>(); val orbit = Orbit(); val scene = Scene(still = still); private var sky: IslePainter.Sky? = null; private var quakes: List<Quake>? = null; private var last = 0L; private var ticking = false; private var fails = 0; private var gone = false
    /** Seconds on this stage. */ @Volatile var time = 0f; private set
    @Volatile var running = true; @Volatile var left = 0f; @Volatile var down = 0f
    /** Where the eye is, for the words that lie over the picture: the matrix, then the shift. Two of them, so one can be read while the other is written. */
    private val seen = arrayOf(FloatArray(18), FloatArray(18)); @Volatile private var front = 0; @Volatile var shown = 0; private set
    fun eye(): FloatArray = seen[front]
    var onFail: (() -> Unit)? = null; var onFirst: (() -> Unit)? = null
    /** Runs [f] on the painting thread before the next picture. */ fun post(f: IsleStage.() -> Unit) { todo.add { f() } }
    fun give(s: IslePainter.Sky) = post { sky = s; painter?.take(s) }; fun give(q: List<Quake>) = post { quakes = q; painter?.take(q) }; private var under: Underground.Cloud? = null; private var face: Pair<Cut, FloatArray>? = null; private var sheets: FloatArray? = null; private var film: io.atmos.weather.melt.RadarFilm? = null; fun give(c: Underground.Cloud, s: FloatArray) = post { under = c; sheets = s; painter?.let { it.takeUnder(c); it.takeSheets(s) } }
    fun give(f: io.atmos.weather.melt.RadarFilm) = post { film = f; painter?.take(f) }; private var over: io.atmos.weather.melt.RadarFilm? = null; fun clouds(f: io.atmos.weather.melt.RadarFilm) = post { over = f; painter?.clouds(f) }
    /** The second of the radar film that is to be seen. */ @Volatile var moment = 0.0
    /** Cuts the ground open there; null closes it. */ fun cut(c: Cut?, f: FloatArray?) = post { if (c != null && f != null) { face = c to f; painter?.takeFace(c, f) }; orbit.cut = c }
    private var peaks: FloatArray? = null; fun snow(p: FloatArray) = post { peaks = p; painter?.takeSnow(p) }

    fun open(t: SurfaceTexture, w: Int, h: Int) { hand.post { texture = t; this.w = w; this.h = h; if (ready()) tick() } }
    fun size(w: Int, h: Int) { hand.post { if (this.w == w && this.h == h) return@post; this.w = w; this.h = h; surface?.let { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(display, it) }; surface = null; if (ready()) tick() } }
    fun close(t: SurfaceTexture?) { if (!hand.post { shut(); texture = null; t?.release() }) t?.release() }
    fun quit() { hand.post { gone = true; runCatching { hint?.close() }; hint = null; shut(); thread.quitSafely() } }
    private fun shut() { painter = null; display?.let { d -> EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); surface?.let { EGL14.eglDestroySurface(d, it) }; context?.let { EGL14.eglDestroyContext(d, it) }; EGL14.eglReleaseThread() }; surface = null; context = null; display = null }
    private fun ready(): Boolean { if (gone) return false; val t = texture ?: return false; return runCatching {
        if (context == null) { display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "no display" }; val got = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            check(EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE), 0, got, 0, 1, n, 0) && n[0] > 0) { "no config" }; config = got[0]
            val c = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(c != null && c != EGL14.EGL_NO_CONTEXT) { "no context" }; context = c }
        if (surface == null) { t.setDefaultBufferSize(wide, high); val s = EGL14.eglCreateWindowSurface(display, config, t, intArrayOf(EGL14.EGL_NONE), 0); check(s != null && s != EGL14.EGL_NO_SURFACE) { "no surface" }; surface = s }
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "not current" }
        if (painter == null) painter = IslePainter(AndroidGl(), land).also { p -> sky?.let(p::take); quakes?.let(p::take); peaks?.let(p::takeSnow); under?.let(p::takeUnder); sheets?.let(p::takeSheets); film?.let(p::take); over?.let(p::clouds); face?.let { p.takeFace(it.first, it.second) } }; true }.onFailure { Log.w(TAG, "open", it); fail() }.getOrDefault(false) }
    private val wide get() = (w * pace.scale).toInt().coerceAtLeast(2); private val high get() = (h * pace.scale).toInt().coerceAtLeast(2)
    /** Tells the phone how long a picture may take, so that it does not clock down to half the rate, and paints coarser if it still takes longer. */
    private fun keep(spent: Long) { val period = (1e9 / hz.coerceIn(30f, 240f)).toLong(); runCatching { if (power != null && hint == null && asked == 0L) hint = power.createHintSession(intArrayOf(android.os.Process.myTid()), period); if (asked != period) { hint?.updateTargetWorkDuration(period); asked = period }; hint?.reportActualWorkDuration(spent.coerceAtLeast(1L)) }
        if (pace.took(spent / 1e9f, period / 1e9f)) { surface?.let { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(display, it) }; surface = null; ready() } }
    private fun fail() { shut(); ui.post { onFail?.invoke() } }
    private fun tick() { if (!ticking) { ticking = true; last = 0L; Choreographer.getInstance().postFrameCallback(frame) } }
    private val frame = object : Choreographer.FrameCallback { override fun doFrame(now: Long) { if (gone || surface == null) { ticking = false; return }; Choreographer.getInstance().postFrameCallback(this); if ((!running || io.atmos.weather.ui.DecorFrames.atRest) && shown > 2) { last = 0L; return }
        val dt = if (last == 0L) 1 / 60f else ((now - last) / 1e9f).coerceIn(.001f, .05f); last = now; runCatching { val from = System.nanoTime(); draw(dt); fails = 0; keep(System.nanoTime() - from) }.onFailure { Log.w(TAG, "frame", it); if (++fails > 3) fail() } } }
    private fun draw(dt: Float) { val p = painter ?: return; if (w < 2 || h < 2) return; time += dt; while (true) { val f = todo.poll() ?: break; f(); pace.rest() }; film?.at(moment, scene.film); over?.at(minOf(moment, over!!.times.last() + 5400.0), scene.over); scene.cloud += (scene.cloudGo - scene.cloud) * (1f - kotlin.math.exp(-dt * 3f)); scene.waves.removeAll { (time - it.t) * Wave.FAST > 200f }; orbit.update(dt, time, scene.layer, w, h, left, down, still); p.paint(orbit, scene, time, wide, high)
        val b = 1 - front; orbit.matrix.copyInto(seen[b]); seen[b][16] = orbit.shift[0]; seen[b][17] = orbit.shift[1]; front = b
        if (!EGL14.eglSwapBuffers(display, surface)) { val e = EGL14.eglGetError(); if (e == EGL14.EGL_CONTEXT_LOST) { shut(); ready() } else error("swap $e") } else { shown++; if (shown == 2) ui.post { onFirst?.invoke() } } }
    companion object { private const val TAG = "Isle"; @Volatile private var kept: Island? = null
        /** The terrain, read once. Not on the main thread. */ fun land(c: Context): Island = kept ?: synchronized(this) { kept ?: Island(java.nio.ByteBuffer.wrap(c.assets.open("isle/land.bin").use { it.readBytes() })).also { kept = it } } }
}
