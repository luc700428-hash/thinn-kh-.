@file:Suppress("ALL")
package android.compat
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.geometry.Offset
import javax.swing.SwingUtilities
/** Lives with the app for some minutes as a person would (scrolling, changing pages, widgets on the home screen) and tells
 *  everything that held the main thread longer than MS in one go, with what it was. usage: Soak SECONDS MS page,page,... [widgets] */
@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
object Soak { class One(val at: Float, val ms: Long, val frame: Boolean, val page: String, val stacks: List<List<String>>)
  @Volatile var began = 0L; @Volatile var frame = false; @Volatile var main: Thread? = null; val seen = ArrayList<List<String>>(); val all = ArrayList<One>(); var page = "home"; val t0 = System.nanoTime()
  fun own(e: StackTraceElement) = e.className.startsWith("io.atmos") || e.className.startsWith("android.") || e.className.startsWith("com.kyant") || e.className.startsWith("okhttp3")
  @JvmStatic fun main(args: Array<String>) { val secs = args[0].toInt(); val min = args[1].toLong(); val pages = args[2].split(','); val d = 3f; val w = 1179; val h = 2556
    val q = object : java.awt.EventQueue() { override fun dispatchEvent(e: java.awt.AWTEvent) { synchronized(seen) { seen.clear() }; main = Thread.currentThread(); frame = false; began = System.nanoTime(); try { super.dispatchEvent(e) } finally { val ms = (System.nanoTime() - began) / 1_000_000; began = 0; if (ms >= min) synchronized(seen) { all += One((System.nanoTime() - t0) / 1e9f, ms, frame, page, seen.toList()) } } } }
    java.awt.Toolkit.getDefaultToolkit().systemEventQueue.push(q)
    Thread { while (true) { val b = began; val t = main; if (b != 0L && t != null && System.nanoTime() - b > 4_000_000) { val s = t.stackTrace.filter(::own).map { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber }; synchronized(seen) { if (began == b) seen += s } }; Thread.sleep(3) } }.also { it.isDaemon = true; it.start() }
    Host.widthDp = 393; Host.heightDp = 852; Host.density = d; Host.watched = true; if ("widgets" in args) Host.placedNow = listOf(0, 1, 2, 6).map { Widgets.Placed(it * 10 + 11, Widgets.kinds[it], 338, 158) } + Widgets.Placed(12, Widgets.kinds[0], 338, 354)
    val mx = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean; lateinit var s: androidx.compose.ui.scene.ComposeScene
    Prefs.of("thinn_settings").edit().putBoolean("v8_intro_completed", true).commit()
    SwingUtilities.invokeAndWait { startApp(); android.app.Stage.away(3); s = androidx.compose.ui.scene.CanvasLayersComposeScene(Density(d, 1f), LayoutDirection.Ltr, IntSize(w, h), kotlinx.coroutines.Dispatchers.Main, invalidate = {}); s.setContent { Root(IntSize(w, h), false) } }
    fun frame() { SwingUtilities.invokeAndWait { frame = true; val rec = org.jetbrains.skia.PictureRecorder(); s.render(rec.beginRecording(org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat())).asComposeCanvas(), System.nanoTime() - t0); rec.finishRecordingAsPicture().close(); rec.close() } }
    var was = mx.allThreadIds.associateWith { mx.getThreadAllocatedBytes(it) }; var since = System.nanoTime(); var mainBytes = 0L; var ms = 1000L; var i = 0; val end = System.nanoTime() + secs * 1_000_000_000L; var turn = 0
    while (System.nanoTime() < end) { val t = System.nanoTime(); frame(); i++
      if (i % 200 == 60) { val up = i / 200 % 3 != 2; val y = { k: Float -> (if (up) 640f - 380f * k else 260f + 380f * k) * d }; SwingUtilities.invokeAndWait { s.sendPointerEvent(PointerEventType.Press, Offset(200 * d, y(0f)), type = PointerType.Touch, timeMillis = ms) }; for (k in 1..14) { ms += 8; SwingUtilities.invokeAndWait { s.sendPointerEvent(PointerEventType.Move, Offset(200 * d, y(k / 14f)), type = PointerType.Touch, timeMillis = ms) }; frame() }; SwingUtilities.invokeAndWait { s.sendPointerEvent(PointerEventType.Release, Offset(200 * d, y(1f)), type = PointerType.Touch, timeMillis = ms + 8) }; ms += 2000 }
      if ((System.nanoTime() - since) / 1e9 > 10) { val now = mx.allThreadIds.associateWith { mx.getThreadAllocatedBytes(it) }; val sec = (System.nanoTime() - since) / 1e9; val m = main!!.id; val tot = now.entries.sumOf { it.value - (was[it.key] ?: 0L) }; println(String.format("%5.0fs %-14s frames/s %5.1f  alloc MB/s all %6.1f main %6.1f", (System.nanoTime() - t0) / 1e9, page, i / sec, tot / sec / 1e6, ((now[m] ?: 0) - (was[m] ?: 0)) / sec / 1e6)); was = now; since = System.nanoTime(); i = 0; turn++
        if (turn % 2 == 0) { page = pages[turn / 2 % pages.size]; SwingUtilities.invokeAndWait { if (page == "back") (android.app.Stage.pages.lastOrNull() as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() else Go.page = page } } }
      val left = 8 - (System.nanoTime() - t) / 1_000_000; if (left > 0) Thread.sleep(left) }
    println("widgets drawn meanwhile " + (java.io.File("/tmp/keep").list()?.size ?: 0) + ", owed " + Widgets.owing); Host.watched = false; kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.Default) { Widgets.fill() }; println("after leaving " + (java.io.File("/tmp/keep").list()?.size ?: 0) + ", owed " + Widgets.owing)
    println("3D pictures " + android.opengl.EGL14.made + ", painted on " + android.opengl.EGL14.painter)
    println("== held the main thread"); synchronized(seen) { all.sortedByDescending { it.ms }.take(40).forEach { o -> println(String.format("%6.1fs %5d ms %s on %s", o.at, o.ms, if (o.frame) "frame" else "TASK", o.page)); val c = HashMap<String, Int>(); o.stacks.forEach { l -> l.distinct().forEach { c[it] = (c[it] ?: 0) + 1 } }; c.entries.sortedByDescending { it.value }.take(9).forEach { println("        ${it.value * 100 / maxOf(1, o.stacks.size)}% ${it.key}") } } }
    println("tasks over $min ms: " + all.count { !it.frame } + ", frames: " + all.count { it.frame }); Runtime.getRuntime().halt(0) } }
