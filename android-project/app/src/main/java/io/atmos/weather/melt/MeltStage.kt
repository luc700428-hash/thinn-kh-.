package io.atmos.weather.melt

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
import io.atmos.weather.isle.Pace
import io.atmos.weather.ui.DecorFrames
import io.atmos.weather.widgets.game.three.AndroidGl
import java.util.concurrent.ConcurrentLinkedQueue

/** Paints the strip's canvas on a thread of its own, at the display's highest rate, and rests when nothing of it can be seen. */
internal class MeltStage(private val points: MeltPoints, private val power: android.os.PerformanceHintManager? = null) {
    @Volatile var hz = 60f; private val pace = Pace(); private var hint: android.os.PerformanceHintManager.Session? = null; private var asked = 0L
    private val thread = HandlerThread("melt", android.os.Process.THREAD_PRIORITY_DISPLAY).apply { start() }; private val hand = Handler(thread.looper); private val ui = Handler(Looper.getMainLooper())
    private var display: EGLDisplay? = null; private var context: EGLContext? = null; private var config: EGLConfig? = null; private var surface: EGLSurface? = null; private var texture: SurfaceTexture? = null; private var painter: MeltPainter? = null; private var w = 0; private var h = 0
    private val todo = ConcurrentLinkedQueue<() -> Unit>(); val scene = MeltScene(points.land); private val moment = Moment(); private var last = 0L; private var ticking = false; private var fails = 0; private var gone = false; private var near: Pair<Dots, Dots>? = null; private var stars: Dots? = null; private var worldA = -1; private var worldB = -1; private var blank = false
    val place get() = scene.place; @Volatile var running = true
    /** The eye for the words over the picture: the matrix, the shift, how clear they are, which picture; then the age of it all. Two of them, so one can be read while the other is written. */
    private val eyes = arrayOf(FloatArray(22), FloatArray(22)); @Volatile private var front = 0; @Volatile var shown = 0; private set; fun eye(): FloatArray = eyes[front]
    /** The points around the place, for whoever paints the scene in the stage's stead. */ val around get() = near; val sky get() = stars
    var onFail: (() -> Unit)? = null; var onFirst: (() -> Unit)? = null
    /** Runs [f] on the painting thread before the next picture. */ fun post(f: MeltScene.() -> Unit) { todo.add { scene.f() } }
    /** Where the graphics chip cannot paint, the screen paints the same scene itself and takes what was handed over up to then. */
    fun drain() { while (true) { (todo.poll() ?: break)() } }
    fun give(f: RadarFilm) = todo.add { scene.film = f; painter?.take(f) }
    fun give(f: IsleField) = todo.add { scene.field = f; painter?.take(f) }
    fun give(f: WorldRain) = todo.add { scene.world = f; worldA = -1; worldB = -1 }
    fun give(d: Dots) = todo.add { stars = d; painter?.stars(d) }
    fun home(lat: Double, lon: Double, ground: Dots, roads: Dots) = todo.add { scene.lat = lat; scene.lon = lon; scene.youX = points.land.x(lon); scene.youZ = points.land.z(lat); near = ground to roads; painter?.place(ground, roads) }

    fun open(t: SurfaceTexture, w: Int, h: Int) { hand.post { hand.removeCallbacks(tidy); bare(); texture = t; this.w = w; this.h = h; shown = 0; if (ready()) tick() } }
    fun size(w: Int, h: Int) { hand.post { if (this.w == w && this.h == h) return@post; this.w = w; this.h = h; bare(); if (ready()) tick() } }
    /** The picture is gone from the screen; what it was painted with stays for a while, so that the next opening starts at once. */
    fun close(t: SurfaceTexture?) { if (!hand.post { bare(); texture = null; t?.release(); hand.removeCallbacks(tidy); hand.postDelayed(tidy, 90_000L) }) t?.release() }
    /** Gets ready before anyone asks: the shader is built and the points are on the chip, so that a page opens with its picture. Called again while the home page lies there; without that it is put away after a while. */
    fun warm() { hand.post { if (gone || texture != null) return@post; hand.removeCallbacks(tidy); hand.postDelayed(tidy, 90_000L); if (context != null && painter != null) return@post
        runCatching { begin(); val s = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 8, EGL14.EGL_HEIGHT, 8, EGL14.EGL_NONE), 0); if (s == null || s == EGL14.EGL_NO_SURFACE) return@post; surface = s; if (EGL14.eglMakeCurrent(display, s, s, context)) paints(); bare() }.onFailure { Log.w(TAG, "warm", it); shut() } } }
    private val tidy = Runnable { if (texture == null) shut() }
    fun quit() { hand.post { gone = true; runCatching { hint?.close() }; hint = null; shut(); thread.quitSafely() } }
    private fun bare() { surface?.let { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); EGL14.eglDestroySurface(display, it) }; surface = null }
    private fun shut() { painter = null; worldA = -1; worldB = -1; display?.let { d -> EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); surface?.let { EGL14.eglDestroySurface(d, it) }; context?.let { EGL14.eglDestroyContext(d, it) }; EGL14.eglReleaseThread() }; surface = null; context = null; display = null }
    private fun ready(): Boolean { if (gone) return false; val t = texture ?: return false; return runCatching {
        begin()
        if (surface == null) { t.setDefaultBufferSize(wide, high); val s = EGL14.eglCreateWindowSurface(display, config, t, intArrayOf(EGL14.EGL_NONE), 0); check(s != null && s != EGL14.EGL_NO_SURFACE) { "no surface" }; surface = s }
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "not current" }
        paints(); true }.onFailure { Log.w(TAG, "open", it); fail() }.getOrDefault(false) }
    private fun paints() { if (painter == null) painter = MeltPainter(AndroidGl(), points).also { p -> p.keep = share; scene.film?.let(p::take); scene.field?.let(p::take); near?.let { p.place(it.first, it.second) }; stars?.let(p::stars) } }
    private fun begin() {
        if (context == null) { display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "no display" }; val got = arrayOfNulls<EGLConfig>(1); val n = IntArray(1)
            fun choose(kinds: Int) = EGL14.eglChooseConfig(display, intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, kinds, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 16, EGL14.EGL_NONE), 0, got, 0, 1, n, 0) && n[0] > 0
            check(choose(EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT) || choose(EGL14.EGL_WINDOW_BIT)) { "no config" }; config = got[0]
            val c = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(c != null && c != EGL14.EGL_NO_CONTEXT) { "no context" }; context = c } }
    private val wide get() = (w * pace.scale).toInt().coerceAtLeast(2); private val high get() = (h * pace.scale).toInt().coerceAtLeast(2)
    /** Part of the points of the air; the ground takes its half when this falls below one. */ private var share = 1f; private var slow = 0; private var mean = 0f
    /** Tells the phone how long a picture may take, so that it does not clock down to half the rate. What still takes longer is painted with fewer points first, then coarser; never less often. */
    private fun keep(spent: Long) { val period = (1e9 / hz.coerceIn(30f, 240f)).toLong(); runCatching { if (power != null && hint == null && asked == 0L) hint = power.createHintSession(intArrayOf(android.os.Process.myTid()), period); if (asked != period) { hint?.updateTargetWorkDuration(period); asked = period }; hint?.reportActualWorkDuration(spent.coerceAtLeast(1L)) }
        if (spent > 250_000_000L) return; mean = if (slow == 0) spent.toFloat() else mean + (spent - mean) * .06f; if (++slow < 60) return
        if (share > .4f && mean > period * .9f) { share *= .72f; painter?.keep = share; slow = 0; pace.rest(); return }
        if (pace.took(spent / 1e9f, period / 1e9f)) { bare(); ready() } }
    private fun fail() { shut(); ui.post { onFail?.invoke() } }
    private fun tick() { if (!ticking) { ticking = true; last = 0L; Choreographer.getInstance().postFrameCallback(frame) } }
    private val frame = object : Choreographer.FrameCallback { override fun doFrame(now: Long) { if (gone || surface == null) { ticking = false; return }; Choreographer.getInstance().postFrameCallback(this); if ((!running || DecorFrames.atRest) && shown > 2) { last = 0L; return }
        val dt = if (last == 0L) 1 / 60f else ((now - last) / 1e9f).coerceIn(.001f, .05f); last = now; runCatching { val from = System.nanoTime(); draw(dt); fails = 0; keep(System.nanoTime() - from) }.onFailure { Log.w(TAG, "frame", it); if (++fails > 3) fail() } } }
    private fun draw(dt: Float) { val p = painter ?: return; if (w < 2 || h < 2) return; while (true) { val f = todo.poll() ?: break; f(); slow = 0; pace.rest() }
        val on = scene.step(dt, wide, high, moment); if (!on && blank) { eyes[front][18] = 0f; return }; blank = !on
        scene.world?.let { g -> if (scene.looks[1].pic == Pic.GLOBE) { val k = FloatArray(3); g.at(scene.place.time[1], k); val a = k[0].toInt(); val b = k[1].toInt(); if (a != worldA) { p.world(0, g.maps[a]); worldA = a }; if (b != worldB) { p.world(1, g.maps[b]); worldB = b } } }
        p.paint(moment, wide, high); val e = eyes[1 - front]; scene.wordPose.m.copyInto(e); e[16] = scene.wordPose.sh[0]; e[17] = scene.wordPose.sh[1]; e[18] = scene.words; e[19] = (scene.worded ?: Pic.RIDGE).ordinal.toFloat(); e[20] = scene.looks[1].near; e[21] = scene.time; front = 1 - front
        if (!EGL14.eglSwapBuffers(display, surface)) { val q = EGL14.eglGetError(); if (q == EGL14.EGL_CONTEXT_LOST) { shut(); ready() } else error("swap $q") } else { shown++; if (shown == 2) ui.post { onFirst?.invoke() } } }
    private companion object { const val TAG = "Melt" }
}
