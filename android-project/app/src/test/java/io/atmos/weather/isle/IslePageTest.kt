package io.atmos.weather.isle

import android.app.Application
import android.graphics.Bitmap
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.*
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.trd
import io.atmos.weather.ui.set
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import io.atmos.weather.widgets.game.three.Engine3
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.Duration

/** The island page on every kind of screen, each of its layers, painted without the chip. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class IslePageTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var w = 400; private var h = 860
    private lateinit var root: View
    private val filming = System.getenv("THINN_FILM") != null; private val dir = File("build/game-sheets/pages").apply { mkdirs() }
    @After fun back() { I18n.set(app, I18n.Lang.ZH_TW); Engine3.flat(false) }

    private fun layout(v: View) { v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h) }
    private fun views(): List<View> = listOf(root) + ShadowDialog.getShownDialogs().filter { it.isShowing }.mapNotNull { it.window?.decorView }
    private fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
    private fun nodes(v: View = views().last()): List<SemanticsNode> = if (v is RootForTest) walk(v.semanticsOwner.unmergedRootSemanticsNode) else if (v is ViewGroup) (0 until v.childCount).flatMap { nodes(v.getChildAt(it)) } else emptyList()
    private fun run(ms: Long) { repeat((ms / 16).toInt().coerceAtLeast(1)) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); for (v in views()) { layout(v); android.graphics.RenderNode("f").apply { setPosition(0, 0, w, h); v.draw(beginRecording()); endRecording() } } } }
    private fun has(t: String) = nodes().any { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) }
    private fun press(t: String) { val n = nodes().firstOrNull { n -> (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == t } == true) } ?: error("no \"$t\" on screen: " + nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text }?.take(14) }); val hit = generateSequence(n) { it.parent }.firstOrNull { it.config.contains(SemanticsActions.OnClick) } ?: error("\"$t\" cannot be pressed"); hit.config[SemanticsActions.OnClick].action!!.invoke(); run(60) }
    private fun shot(name: String) { if (!filming) return; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val v = views().last(); layout(v)
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1); val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; val c = node.beginRecording(); v.draw(c); node.endRecording()
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; r.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val image = reader.acquireNextImage(); val plane = image.planes[0]; val p = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }; image.close(); r.destroy(); reader.close(); b.recycle()
        File(dir, "$name.jpg").outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }; p.recycle() }

    private fun page(dark: Boolean = false, content: @Composable () -> Unit, act: () -> Unit) { Engine3.flat(true)
        app.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit(); IOS27AppearanceMode.update(app, if (dark) "dark" else "light")
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!; for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); ShadowDialog.reset()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try { view.setContent { ThinnAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(-1, -1)) }; a.setContentView(parent); root = parent; run(160); act() }
        finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }
    private fun settle(ms: Long = 900) { repeat(9) { run(ms / 9); Thread.sleep(90) } }
    private fun tap(t: String) { val name = NAMES[t]; val n = nodes().first { if (name != null) trd(name) in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() else it.config.getOrNull(SemanticsProperties.TestTag) == t }; (generateSequence(n) { it.parent } + walk(n)).first { it.config.contains(SemanticsActions.OnClick) }.config[SemanticsActions.OnClick].action!!.invoke(); run(60) }
    private fun words() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { t -> t.text } ?: emptyList() }
    private fun sides(what: String) { val bad = nodes().filter { n -> val b = n.boundsInRoot; n.config.contains(SemanticsActions.OnClick) && b.width > 0 && b.height > 0 && (b.left < -1f || b.right > w + 1f) && generateSequence(n) { it.parent }.none { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) } }; assertTrue("$what: " + bad.map { it.boundsInRoot }, bad.isEmpty()) }
    private val measured = Measured(listOf(Spot("臺北", 25.04, 121.51, 6.0, 14.2, 3.0, 60), Spot("宜蘭", 24.76, 121.75, 7.0, 14.0, 5.0, 10), Spot("花蓮", 23.98, 121.6, 16.0, 17.3, 2.0, 20), Spot("玉山", 23.49, 120.95, 3845.0, 0.1, 6.0, 300), Spot("臺中", 24.15, 120.68, 84.0, 14.4, 3.0, 0), Spot("高雄", 22.63, 120.3, 2.0, 20.1, 5.0, 330), Spot("恆春", 22.0, 120.74, 22.0, 21.2, 10.0, 40), Spot("澎湖", 23.57, 119.56, 10.0, 15.0, 19.0, 20)), 1_798_200_600L,
        listOf(Wet("頭城", 24.86, 121.8, 6.5), Wet("宜蘭", 24.76, 121.75, 2.0), Wet("花蓮", 23.98, 121.6, .5), Wet("臺中", 24.15, 120.68, 0.0), Wet("高雄", 22.63, 120.3, 0.0)), 1_798_200_600L)
    private val last = Quake(23.9, 121.72, 18.0, 4.8, 1_798_100_000L, "花蓮縣壽豐鄉")

    private val peaks = listOf(io.atmos.weather.snow.Peak.DATUN to (15 to 45), io.atmos.weather.snow.Peak.TAIPING to (35 to 50), io.atmos.weather.snow.Peak.XUESHAN to (55 to 55), io.atmos.weather.snow.Peak.HEHUAN to (60 to 60), io.atmos.weather.snow.Peak.ALISHAN to (0 to 5), io.atmos.weather.snow.Peak.YUSHAN to (30 to 30)).map { (p, v) -> io.atmos.weather.snow.PeakSnow(p, v.first, v.second, java.time.Instant.parse("2026-12-26T18:00:00Z"), if (p == io.atmos.weather.snow.Peak.DATUN) 1.6 else -4.0) }
    private val NAMES = Layer.entries.associate { "isle-${it.name}" to it.label } + mapOf("isle-cut-ALL" to "全景", "isle-cut-NS" to "南北剖面", "isle-cut-EW" to "東西剖面")
    @Test fun everyLayerOnEveryScreen() { val year = IsleData.packed(app); for ((n, a, b) in listOf(Triple("phone", 400, 860), Triple("small", 340, 640), Triple("fold", 720, 800), Triple("tablet", 1200, 780), Triple("land", 860, 400))) { w = a; h = b; page(true, { IsleContent(measured, false, year, last, Here(25.03, 121.54), Layer.TEMP, {}, peaks) }) { settle(1500); sides(n); shot("isle-$n"); if (n == "phone" || n == "land") for (q in Layer.entries.drop(1)) { tap("isle-${q.name}"); settle(1500); if (q == Layer.WAVE) settle(600); sides("$n $q"); shot("isle-$n-${q.name}"); if (q == Layer.RAIN) assertTrue(words().any { "5 個雨量站裡有 3 個" in it && "頭城最多" in it }); if (q == Layer.SNOW) { val t = words(); assertTrue(t.toString(), t.any { "未來 24 小時最有機會的是合歡山" in it && "12/27 02:00" in it && "陽明山降雪 15%，下冰霰 45%" in it }) }; if (q == Layer.WIND) assertTrue(words().any { "澎湖" in it }); if (q == Layer.WAVE) assertTrue(words().any { "花蓮縣壽豐鄉" in it || "強震波到你這裡了" in it }) } else assertTrue(words().any { "差了 21 度" in it }) } } }
    private val south = Quake(22.4, 120.7, 45.0, 5.1, 1_798_200_000L, "屏東縣來義鄉")
    @Test fun theGroundIsCutOpenWhereTheEarthquakeWas() { val year = IsleData.packed(app); for ((n, a, b, q) in listOf(listOf("phone", 400, 860, last), listOf("south", 400, 860, south), listOf("small", 340, 640, south), listOf("tablet", 1200, 780, last), listOf("land", 860, 400, south))) { w = a as Int; h = b as Int; page(true, { IsleContent(measured, false, year, q as Quake, Here(25.03, 121.54), Layer.DEEP, {}, peaks) }) { until("全景"); settle(700); shot("deep-$n-all"); if (n == "phone") assertTrue(words().toString(), "菲律賓海板塊" in words() && "全景" in words()); until("震央"); settle(2600); sides("deep $n"); shot("deep-$n"); val t = words(); assertTrue(t.toString(), "震央" in t && "50 km" in t && t.any { "規模 ${(q as Quake).size}，深 ${q.depth.toInt()} 公里" == it }); if (q === south) assertTrue(t.toString(), "歐亞板塊" in t && t.any { "歐亞板塊" in it && "它在" in it })
        if (n == "phone") { tap("isle-cut-EW"); settle(2600); shot("deep-$n-EW"); tap("isle-cut-ALL"); settle(4500); assertTrue("it stays whole when asked to", "震央" !in words()) } } } }
    /** The rock is worked out beside the picture: that takes real time. */ private fun until(t: String) { for (i in 0 until 60) { if (t in words()) return; settle(450) }; fail("$t never came: ${words()}") }
    @Test fun aWarningIsShownAtOnce() { val year = IsleData.packed(app); page(true, { IsleContent(measured, false, year, last, null, Layer.DEEP, {}, peaks, live = south) }) { until("剛剛發生的地震"); settle(2600); assertTrue(words().toString(), "剛剛發生的地震" in words() && "速報推估，以官方公布為準" in words()); shot("deep-live") } }
    @Test fun otherTonguesAndNoNetwork() { w = 360; h = 700; I18n.set(app, I18n.Lang.DE); page(true, { IsleContent(measured, false, IsleData.packed(app), last, null, Layer.WIND, {}) }) { settle(); sides("de"); shot("isle-DE") }; page(true, { IsleContent(measured, false, IsleData.packed(app), south, null, Layer.DEEP, {}) }) { until("Epizentrum"); settle(2600); sides("de deep"); shot("deep-DE") }; I18n.set(app, I18n.Lang.ZH_TW); var asked = 0; page(true, { IsleContent(null, true, emptyList(), null, null, Layer.TEMP, {}) { asked++ } }) { settle(); press("觀測資料暫時拿不到，點一下再試"); assertEquals(1, asked) } }
}
