@file:Suppress("ALL")
package android.compat
import androidx.compose.ui.unit.*
import java.io.File
import javax.swing.SwingUtilities
/** usage: Shot OUT.png WIDTHdp HEIGHTdp DENSITY SECONDS [night] [tap:x,y@t ...] */
@OptIn(androidx.compose.ui.InternalComposeUiApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    org.jetbrains.skiko.Library.load(); Host.widthDp = args[1].toInt(); Host.heightDp = args[2].toInt(); Host.density = args[3].toFloat(); val secs = args[4].toFloat(); Host.night = "night" in args
    args.filter { it.startsWith("pref:") }.forEach { val (n, k, v) = it.drop(5).split('|'); Prefs.of(n).edit().apply { when { v == "true" || v == "false" -> putBoolean(k, v == "true"); v.startsWith("i") && v.drop(1).toIntOrNull() != null -> putInt(k, v.drop(1).toInt()); v.startsWith("f") && v.drop(1).toFloatOrNull() != null -> putFloat(k, v.drop(1).toFloat()); else -> putString(k, v) } }.commit() }
    val taps = args.filter { it.startsWith("tap:") }.map { val (p, t) = it.drop(4).split('@'); val (x, y) = p.split(',').map { it.toFloat() }; Triple(x, y, t.toFloat()) }.toMutableList(); val shots = args.filter { it.startsWith("shot:") }.map { it.drop(5).split('@').let { (n, t) -> n to t.toFloat() } }.toMutableList(); val drags = args.filter { it.startsWith("drag:") }.map { val (p, t) = it.drop(5).split('@'); p.split(',').map { it.toFloat() } to t.toFloat() }.toMutableList()
    val tour = args.filter { it.startsWith("go:") }.map { it.drop(3).split('@').let { (n, t) -> n to t.toFloat() } }.toMutableList()
    val w = (Host.widthDp * Host.density).toInt(); val h = (Host.heightDp * Host.density).toInt(); lateinit var s: androidx.compose.ui.ImageComposeScene
    Thread.setDefaultUncaughtExceptionHandler { t, e -> println("UNCAUGHT in ${t.name}"); e.printStackTrace(System.out); if (!e.toString().contains("ancell")) Runtime.getRuntime().halt(3) }
    SwingUtilities.invokeAndWait { startApp(); android.app.Stage.away(3); s = androidx.compose.ui.ImageComposeScene(w, h, Density(Host.density, 1f), coroutineContext = kotlinx.coroutines.Dispatchers.Main) { Root(IntSize(w, h), Host.night) } }
    val t0 = System.nanoTime(); var last: org.jetbrains.skia.Image? = null; var n = 0; var spent = 0L
    while (true) { val t = (System.nanoTime() - t0) / 1e9f; if (t > secs) break
        SwingUtilities.invokeAndWait { val d = Host.density
            tour.firstOrNull()?.let { (n, at) -> if (t >= at) { tour.removeAt(0); if (n == "back") (android.app.Stage.pages.lastOrNull() as? androidx.activity.ComponentActivity)?.onBackPressedDispatcher?.onBackPressed() else Go.page = n } }
            taps.firstOrNull()?.let { (x, y, at) -> if (t >= at) { taps.removeAt(0); val o = androidx.compose.ui.geometry.Offset(x * d, y * d); s.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, o, type = androidx.compose.ui.input.pointer.PointerType.Touch, timeMillis = (t * 1000).toLong()); s.render(System.nanoTime() - t0); s.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, o, type = androidx.compose.ui.input.pointer.PointerType.Touch, timeMillis = (t * 1000).toLong() + 60) } }
            drags.firstOrNull()?.let { (p, at) -> if (t >= at) { drags.removeAt(0); val T = androidx.compose.ui.input.pointer.PointerType.Touch; var ms = (t * 1000).toLong(); val o = { k: Float -> androidx.compose.ui.geometry.Offset((p[0] + (p[2] - p[0]) * k) * d, (p[1] + (p[3] - p[1]) * k) * d) }; s.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, o(0f), type = T, timeMillis = ms); for (i in 1..12) { ms += 16; s.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Move, o(i / 12f), type = T, timeMillis = ms); s.render(System.nanoTime() - t0) }; s.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Release, o(1f), type = T, timeMillis = ms + 16) } }
            val a = System.nanoTime(); last?.close(); last = s.render(System.nanoTime() - t0); spent += System.nanoTime() - a; n++
            shots.firstOrNull()?.let { (f, at) -> if (t >= at) { shots.removeAt(0); File(f).writeBytes(last!!.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); println("shot $f") } } }
        Thread.sleep(4) }
    println("frames $n avg ${spent / 1e6 / maxOf(1, n)} ms pages " + android.app.Stage.pages.map { it::class.simpleName }); File(args[0]).writeBytes(last!!.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes); Runtime.getRuntime().halt(0)
}
