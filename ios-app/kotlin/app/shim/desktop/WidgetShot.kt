package android.compat
import java.io.File
import kotlinx.coroutines.*
/** Draws every widget at its usual sizes, from the data the app has kept. */
object WidgetShot { @JvmStatic fun main(a: Array<String>) { Host.density = 3f; Host.night = "night" in a; javax.swing.SwingUtilities.invokeAndWait { startApp() }; Thread.sleep(9000)
    if ("pat" in a) { val c = android.app.Application.current; io.atmos.weather.widgets.BuddyMood.startReaction(c, "嘿嘿，再摸一下嘛！"); io.atmos.weather.widgets.BuddyMood.holdReaction(c) }
    val sizes = listOf(158f to 158f, 338f to 158f, 338f to 354f)
    Widgets.kinds.forEach { k -> val w = Widgets.widgetOf(k) ?: return@forEach println("no $k"); sizes.forEachIndexed { i, (x, y) -> try { Host.placedNow = listOf(Widgets.Placed(5 + i, k, x.toInt(), y.toInt())); val b = runBlocking { w.picture(android.app.Application.current, 5 + i, x, y, 3f) }; val o = java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o); File(a[0], k.substringAfterLast('.') + "$i.png").writeBytes(o.toByteArray()); if ("keep" in a) runBlocking { Host.placedNow = listOf(Widgets.Placed(100 + i + 10 * Widgets.kinds.indexOf(k), k, x.toInt(), y.toInt())); Widgets.draw(w, Host.placedNow[0].id) }; println("${k.substringAfterLast('.')} $i ${b.width}x${b.height}") } catch (e: Throwable) { println("FAILED $k $i"); e.printStackTrace(System.out) } } }; Runtime.getRuntime().halt(0) } }
