package io.atmos.weather.widgets.game.three

import android.content.Context
import android.graphics.Bitmap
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
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.game.Look
import io.atmos.weather.widgets.game.Mien
import io.atmos.weather.widgets.game.MienFlow
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Faces that never stand still: each is painted again and again beside the stage's thread, and handed over
 * when it is done. The world, the head and its turning go on with every picture whatever a face is doing.
 */
internal class LiveFaces : Faces3 {
    private class One(val size: Int, val cue: FaceCue) : Faces3.Live { override var id = 0; val done = AtomicReference<Bitmap?>(null); val busy = AtomicBoolean(false); var wait = 0f; var sheet: Bitmap? = null
        private val flow = MienFlow(); private var since = 0f; private var fresh = true
        @Volatile private var took = 0f
        /** A blink is over in a seventh of a second, so a face that moves is painted sixty times a second and one that only looks thirty; half of that on a phone that has none to spare, and never faster than half the painter's time. */
        override fun next(dt: Float) { wait -= dt; since += dt; if (wait > 0f || !busy.compareAndSet(false, true)) return; val gone = since; since = 0f; painters.execute { val from = System.nanoTime(); val b = sheet ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { sheet = it }; if (runCatching { paint(b, gone) }.onFailure { Log.w("Stage3", "face", it) }.isSuccess) { took = (System.nanoTime() - from) / 1e9f; done.set(b) } else busy.set(false) }; wait = ((if (flow.age < .8f || flow.blink > 0f || flow.shake > .01f) .0155f else .031f) * (if (Engine3.spare) 1f else 1.9f)).coerceAtLeast(took * 2f).coerceAtMost(.058f) }
        private fun paint(b: Bitmap, dt: Float) { val look = cue.look as? Look ?: Look(); val n = cue.feel; val want = Mien.named(n).let { m -> if (cue.talk) m.talking() else m }; if (fresh) { fresh = false; flow.set(want) } else flow.update(want, dt.coerceAtMost(.12f)); if (cue.hero) FaceArt.hero(b, look, want, flow, cue.time, cue.lx, cue.ly, cue.detail, cue.hair) else { val m = if (n == null) BuddyFace.entries.firstOrNull { it.name == cue.moving } else null; FaceArt.spirit(b, look, want, flow, m, cue.time, cue.lx, cue.ly, cue.detail, cue.middle) } } }
    private val all = ArrayList<One>(); private var bytes: ByteBuffer? = null; private var turn = 0
    override fun live(size: Int, cue: FaceCue): Faces3.Live = One(size, cue).also { all += it }
    /** Takes at most one finished face to the chip; called before each picture. */
    fun take(p: Painter) { for (k in all.indices) { val f = all[(turn + k) % all.size]; val b = f.done.getAndSet(null) ?: continue; turn = (turn + k + 1) % all.size; val need = f.size * f.size * 4; val d = bytes?.takeIf { it.capacity() >= need } ?: Model.direct(need).also { bytes = it }; d.clear(); b.copyPixelsToBuffer(d); d.flip(); f.id = if (f.id == 0) p.picture(f.size, f.size, d) else p.picture(f.size, f.size, d, f.id); f.busy.set(false); return } }
    fun drop(gl: Gl) { val ids = all.map { it.id }.filter { it != 0 }.toIntArray(); if (ids.isNotEmpty()) gl.delete(IntArray(0), ids, IntArray(0), IntArray(0), IntArray(0), IntArray(0)); all.clear() }
    companion object { private val painters = Executors.newSingleThreadExecutor { r -> Thread(r, "buddy-faces").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } } }
}

/**
 * Draws the game's world on its own thread, in step with the screen's highest rate. There is one for
 * the whole app; the stage that came last is the one that moves, the others keep their last picture.
 */
internal object Engine3 {
    private const val TAG = "Stage3"
    /** The world cannot be shown on this device (too old a chip, a broken driver): the pages then draw flat. */
    var broken by mutableStateOf(false); private set
    var ready by mutableStateOf(false); private set
    @Volatile private var models: Models3? = null; private val ui = Handler(Looper.getMainLooper()); private var thread: HandlerThread? = null; private var hand: Handler? = null
    private var display: EGLDisplay? = null; private var context: EGLContext? = null; private var config: EGLConfig? = null; private var tiny: EGLSurface? = null; private var painter: Painter? = null; private var gl: Gl? = null; private var app: Context? = null
    /** A stage of the game is open: nothing else may use the chip meanwhile. */ @Volatile var busy = false; private set
    private val stages = ArrayList<Stage>(); private var ticking = false; private var last = 0L; private var fails = 0
    /** What the phone keeps up with; the world is painted by it. */
    private val pace = StagePace(); /** The phone has time left over. */ internal val spare: Boolean get() = pace.step == 0; private var known = false; private var odd = false
    /** Tells the phone how long a picture may take, so that it does not clock down to half the rate. */
    private var hint: android.os.PerformanceHintManager.Session? = null; private var asked = 0L

    class Stage(val world: World3, private val opaque: Boolean) {
        internal var surface: EGLSurface? = null; internal var texture: SurfaceTexture? = null; internal var w = 0; internal var h = 0; internal var generation = 0; internal var shown = 0; internal var faces = LiveFaces(); internal val todo = ConcurrentLinkedQueue<() -> Unit>()
        @Volatile var running = true
        /** Runs [f] on the stage's thread before the next picture. */ fun post(f: () -> Unit) { todo.add(f) }
        /** Called on the main thread when the first picture is there. */ var onFirst: (() -> Unit)? = null }
    private var generation = 1

    private fun start(c: Context): Handler { app = c.applicationContext; hand?.let { return it }; val t = HandlerThread("buddy-stage", android.os.Process.THREAD_PRIORITY_DISPLAY); t.start(); thread = t; return Handler(t.looper).also { hand = it } }
    /** Reads the shapes ahead of time, so the first page opens at once. */
    fun warm(c: Context) { if (broken || models != null) return; start(c).post { runCatching { load()?.all() }.onFailure { Log.e(TAG, "shapes", it); fail() } } }
    private fun load(): Models3? { models?.let { return it }; val c = app ?: return null; return runCatching { val f = { n: String -> c.assets.open("buddy3d/$n.t3d").use { Model.read(it) } }; Models3({ f("hero") }, { f("folk") }, { f("things") }, { f("props") }) }.onFailure { Log.e(TAG, "shapes", it); fail() }.getOrNull()?.also { models = it } }
    private fun fail() { ui.post { broken = true } }
    /** Draws flat although the chip could do more: for the tests, and for a phone that asks for it. */
    fun flat(on: Boolean) { broken = on }

    fun add(c: Context, s: Stage, t: SurfaceTexture, w: Int, h: Int) { val q = start(c); q.removeCallbacks(rest); q.post { s.texture = t; s.w = w; s.h = h; stages.remove(s); stages.add(s); busy = true; if (open() && surface(s)) tick() } }
    /**
     * The phone was turned or folded: the surface is made anew in its new shape and painted at once, also for
     * a stage that rests or lies under another page. Left as it was, it showed the old picture pulled out of
     * shape, or whatever the chip had lying in that memory (26.1.007, 橫向轉回直向).
     */
    fun size(s: Stage, w: Int, h: Int) { hand?.post { if (s.w == w && s.h == h) return@post; s.w = w; s.h = h; s.shown = 0; if (s.surface != null) { EGL14.eglMakeCurrent(display, tiny, tiny, context); EGL14.eglDestroySurface(display, s.surface); s.surface = null }; if (s.texture != null && open() && surface(s)) tick() } }
    /** Takes the stage away and waits until nothing draws on its surface any more. */
    fun remove(s: Stage, t: SurfaceTexture?) { val q = hand; if (q == null) { t?.release(); return }; q.post { stages.remove(s); busy = stages.isNotEmpty(); if (s.surface != null) { EGL14.eglMakeCurrent(display, tiny, tiny, context); gl?.let { g -> if (s.generation == generation) { s.faces.drop(g); s.generation = 0 } }; EGL14.eglDestroySurface(display, s.surface); s.surface = null }; s.texture = null; t?.release(); if (stages.isEmpty()) q.postDelayed(rest, 12_000) } }
    private val rest = Runnable { if (stages.isEmpty()) { close(); models = null; Places.forget() } }

    private fun open(): Boolean { if (broken) return false; if (context != null) return true
        return runCatching { display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY); val v = IntArray(2); check(EGL14.eglInitialize(display, v, 0, v, 1)) { "no display" }; val want = intArrayOf(EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT, EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8, EGL14.EGL_NONE); val got = arrayOfNulls<EGLConfig>(1); val n = IntArray(1); check(EGL14.eglChooseConfig(display, want, 0, got, 0, 1, n, 0) && n[0] > 0) { "no config" }; config = got[0]
            val made = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0); check(made != null && made != EGL14.EGL_NO_CONTEXT) { "no context" }; context = made; tiny = EGL14.eglCreatePbufferSurface(display, config, intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0); check(EGL14.eglMakeCurrent(display, tiny, tiny, context)) { "not current" }
            checkNotNull(load()); generation++; val g = AndroidGl(); gl = g; painter = Painter(g, object : Painter.Pictures { override fun leaf(): ByteBuffer { val b = FaceArt.leaves(); val d = Model.direct(256 * 256 * 4); b.copyPixelsToBuffer(d); d.flip(); b.recycle(); return d }; override fun paper(): ByteBuffer = FaceArt.paper() }).also { it.warm() }; true }.onFailure { Log.e(TAG, "open", it); close(); fail() }.getOrDefault(false).also { if (it) ui.post { ready = true } } }
    private fun surface(s: Stage): Boolean { if (s.surface != null) return true; val t = s.texture ?: return false; val made = EGL14.eglCreateWindowSurface(display, config, t, intArrayOf(EGL14.EGL_NONE), 0); s.surface = made.takeIf { it != null && it != EGL14.EGL_NO_SURFACE }; if (s.surface == null) { Log.w(TAG, "surface " + EGL14.eglGetError()); return false }; return true }
    private fun close() { painter = null; if (display != null) { EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); for (s in stages) if (s.surface != null) { EGL14.eglDestroySurface(display, s.surface); s.surface = null }; if (tiny != null) EGL14.eglDestroySurface(display, tiny); if (context != null) EGL14.eglDestroyContext(display, context); EGL14.eglReleaseThread() }; context = null; tiny = null; display = null; ui.post { ready = false } }

    private fun tick() { if (!ticking) { ticking = true; last = 0L; Choreographer.getInstance().postFrameCallback(frame) } }
    private val frame = object : Choreographer.FrameCallback { override fun doFrame(now: Long) { val s = stages.firstOrNull { it.surface != null && it.shown < 2 && it.w > 1 && it.h > 1 } ?: stages.lastOrNull { it.surface != null }; if (s == null) { ticking = false; return }; Choreographer.getInstance().postFrameCallback(this); // While a page travels the world rests with everything else, and goes on from the same moment.
        if ((!s.running || io.atmos.weather.ui.DecorFrames.atRest) && s.shown > 2) { last = 0L; return }; if (pace.half && s.shown > 2) { odd = !odd; if (odd) return }
        val dt = if (last == 0L) pace.beat else (now - last) / 1e9f; last = now; runCatching { val from = System.nanoTime(); draw(s, dt); tell(System.nanoTime() - from) }.onFailure { Log.e(TAG, "frame", it); if (++fails > 3) { fail(); close() } } } }
    private fun draw(s: Stage, dt: Float) { val p = painter ?: return; val m = models ?: return; if (s.w < 2 || s.h < 2) return; if (!EGL14.eglMakeCurrent(display, s.surface, s.surface, context)) { lost(s); return }
        if (s.generation != generation) { s.generation = generation; s.faces = LiveFaces(); s.world.enter(m, s.faces) }; s.faces.take(p)
        while (true) (s.todo.poll() ?: break)(); s.world.step(dt.coerceIn(.001f, .05f), s.w, s.h); val dots = s.w.toFloat() * s.h; if (!known) recall(); val cap = sqrt(1_750_000f / dots).coerceAtMost(1f); if (pace.took(dt)) keep(); val fine = pace.fine; s.world.scene.grass = if (fine > .97f) 1f else fine * fine; s.world.scene.lean = pace.lean; p.paint(s.world.scene, s.w, s.h, min(cap, 1f) * fine)
        if (!EGL14.eglSwapBuffers(display, s.surface)) { val e = EGL14.eglGetError(); if (e == EGL14.EGL_CONTEXT_LOST) lost(s) else if (e == EGL14.EGL_BAD_SURFACE || e == EGL14.EGL_BAD_NATIVE_WINDOW) { EGL14.eglMakeCurrent(display, tiny, tiny, context); EGL14.eglDestroySurface(display, s.surface); s.surface = null } } else if (++s.shown == 2) s.onFirst?.let { ui.post(it) }; fails = 0 }
    /** The chip forgot everything (it may, when another app needs it): build it all again. */
    private fun lost(s: Stage) { Log.w(TAG, "context lost"); close(); if (open()) stages.forEach { surface(it) } }
    /** What this phone could keep up with last time: the next visit starts there instead of stuttering its way down again. */
    private fun recall() { known = true; val f = app?.getSharedPreferences("stage3", 0) ?: return; pace.recall(f.getInt("step", 0), System.currentTimeMillis() - f.getLong("even_at", 0L) < 86_400_000L) }
    private fun keep() { app?.getSharedPreferences("stage3", 0)?.edit()?.putInt("step", pace.step)?.putLong("even_at", if (pace.half) System.currentTimeMillis() else 0L)?.remove("fine")?.remove("half_at")?.apply() }
    private fun tell(spent: Long) { val period = (pace.beat * (if (pace.half) 2f else 1f) * 1e9f).toLong(); runCatching { if (hint == null && asked == 0L) hint = app?.getSystemService(android.os.PerformanceHintManager::class.java)?.createHintSession(intArrayOf(android.os.Process.myTid()), period); if (asked != period) { hint?.updateTargetWorkDuration(period); asked = period }; hint?.reportActualWorkDuration(spent.coerceAtLeast(1L)) } }
    /** The display runs at [rate] now. */ internal fun atPace(rate: Float) { pace.display(rate) }
}

/** Shows [world]; [cover] lies over it until the first picture is there. */
@Composable internal fun WorldView(world: World3, modifier: Modifier = Modifier, running: Boolean = true, onStage: (Engine3.Stage) -> Unit = {}, cover: @Composable () -> Unit = {}) {
    val c = LocalContext.current; val stage = remember(world) { Engine3.Stage(world, true) }; var there by remember(world) { mutableStateOf(false) }; stage.running = running
    DisposableEffect(stage) { stage.onFirst = { there = true }; onStage(stage); onDispose { stage.onFirst = null } }
    // The rate the display runs at now, not the highest it knows: in battery saver a phone gives 60, and the world is not painted coarser for that.
    val rate = io.atmos.weather.ui.rememberDisplayRefreshRate(); LaunchedEffect(rate) { rate?.let(Engine3::atPace) }
    // A new world gets a new view: the old one belongs to the stage before.
    androidx.compose.runtime.key(stage) { AndroidView(factory = { TextureView(it).apply { isOpaque = true; surfaceTextureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { Engine3.add(c, stage, t, w, h); io.atmos.weather.ui.HighRefreshWindow.vote(this@apply) }
        override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) { there = false; Engine3.size(stage, w, h) }
        override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { Engine3.remove(stage, t); return false }
        override fun onSurfaceTextureUpdated(t: SurfaceTexture) {} } } }, modifier = modifier.fillMaxSize()) }
    if (!there) cover()
}
