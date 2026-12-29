package io.atmos.weather.melt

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
import io.atmos.weather.comfort.RainGauges
import io.atmos.weather.comfort.RainNow
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.domain.model.*
import io.atmos.weather.isle.Measured
import io.atmos.weather.isle.Spot
import io.atmos.weather.isle.Wet
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import io.atmos.weather.ui.set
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
import java.time.Instant
import java.util.zip.GZIPInputStream

/** The strip with its five pages, painted without the graphics chip, with the rain of 三興村 (2026-12-27) over the island. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class MeltPicturesTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private var w = 400; private var h = 860
    private lateinit var root: View
    private val filming = System.getenv("THINN_FILM") != null; private val dir = File("build/game-sheets/pages").apply { mkdirs() }
    /** Nothing is asked of the network; the handler can be set once in a process. */ @org.junit.Before fun offline() { try { io.atmos.weather.ui.installOfflineWorkspaceNetwork() } catch (_: Error) { } }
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

    /** A phone as they are: the camera sits in the status bar, and both say how high they are. */
    private val bar = 45
    private fun hole() { val i = android.graphics.Insets.of(0, bar, 0, 0); val t = android.view.WindowInsets.Type.statusBars(); val cut = android.view.DisplayCutout(i, null, android.graphics.Rect(w / 2 - 12, 0, w / 2 + 12, bar), null, null)
        root.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(t, i).setInsetsIgnoringVisibility(t, i).setVisible(t, true).setDisplayCutout(cut).build()) }
    /** The name row stands right under the bar; it used to keep clear of the bar and once more of the camera, and lay on the words below it. */
    private fun rowStandsClear(what: String) { val back = nodes().first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == "返回" } == true }.let { n -> generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) } }.boundsInRoot; assertTrue("$what: the row is at $back", back.top >= bar && back.bottom <= bar + 58) }

    private fun page(dark: Boolean = false, content: @Composable () -> Unit, act: () -> Unit) { Engine3.flat(true)
        app.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit(); IOS27AppearanceMode.update(app, if (dark) "dark" else "light")
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!; for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); ShadowDialog.reset()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try { view.setContent { ThinnAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(-1, -1)) }; a.setContentView(parent); root = parent; run(160); hole(); run(160); act() }
        finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }
    private fun settle(ms: Long = 900) { repeat(9) { run(ms / 9); Thread.sleep(90) } }
    private fun words() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { t -> t.text } ?: emptyList() }
    private fun sides(what: String) { val bad = nodes().filter { n -> val b = n.boundsInRoot; n.config.contains(SemanticsActions.OnClick) && b.width > 0 && b.height > 0 && (b.left < -1f || b.right > w + 1f) && generateSequence(n) { it.parent }.none { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) } }; assertTrue("$what: " + bad.map { it.boundsInRoot }, bad.isEmpty()) }
    private val measured get() = Measured(listOf(Spot("臺北", 25.04, 121.51, 6.0, 14.2, 3.0, 60), Spot("宜蘭", 24.76, 121.75, 7.0, 14.0, 5.0, 10), Spot("花蓮", 23.98, 121.6, 16.0, 17.3, 2.0, 20), Spot("玉山", 23.49, 120.95, 3845.0, 0.1, 6.0, 300), Spot("臺中", 24.15, 120.68, 84.0, 14.4, 3.0, 0), Spot("高雄", 22.63, 120.3, 2.0, 20.1, 5.0, 330), Spot("恆春", 22.0, 120.74, 22.0, 21.2, 10.0, 40), Spot("澎湖", 23.57, 119.56, 10.0, 15.0, 19.0, 20)), moment.epochSecond,
        listOf(Wet("頭城", 24.86, 121.8, 6.5), Wet("宜蘭", 24.76, 121.75, 2.0), Wet("花蓮", 23.98, 121.6, .5), Wet("臺中", 24.15, 120.68, 0.0), Wet("高雄", 22.63, 120.3, 0.0)), moment.epochSecond)

    private val moment = Instant.ofEpochSecond(System.currentTimeMillis() / 600_000 * 600)
    private fun open(n: String) = GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("rain/$n")!!)
    private val village = WeatherCity("test", "台灣 · 嘉義縣 · 三興村", GeoPoint(23.5635, 120.4743))
    private fun weather(): WeatherSnapshot { val now = Instant.now(); val zone = java.time.ZoneId.of("Asia/Taipei"); val hour = Instant.ofEpochSecond(now.epochSecond / 3600 * 3600); val day = now.atZone(zone).toLocalDate()
        val hours = List(48) { i -> val at = hour.plusSeconds(i * 3600L); val h = at.atZone(zone).hour; HourlyWeather(at, 14 + 5 * kotlin.math.sin((h - 9) / 24.0 * 6.283), if (i < 8) 80 - i * 7 else 10, if (h in 8..16) 4.0 else 0.0, humidityPct = 90 - i % 24, windKmh = 14.0 + i % 9, weatherCode = if (i < 6) 61 else 3, feelsLikeC = 12 + 5 * kotlin.math.sin((h - 9) / 24.0 * 6.283)) }
        return WeatherSnapshot(village, now, now, "test", 12.4, 10.1, 93, 16.0, 1019.0, WeatherCondition.RAIN, false, day.atTime(6, 38).atZone(zone).toInstant(), day.atTime(17, 24).atZone(zone).toInstant(), hours, maxTempC = 18.0, minTempC = 10.0, weatherCode = 61, windDirectionDeg = 20, visibilityM = 9000.0, usAqi = 42, pm25 = 10.0, timeZoneId = "Asia/Taipei",
            daily = List(7) { DailyWeather(day.plusDays(it.toLong()), 18.0 + it, 10.0 + it % 4, listOf(80, 20, 10, 0, 10, 40, 60)[it], listOf(61, 3, 2, 0, 1, 3, 61)[it]) }) }

    private fun strip(name: String, dark: Boolean, subject: Subject, shown: String, wide: Int, high: Int, check: (List<String>) -> Unit) { w = wide; h = high; val snap = weather(); val feed = MeltFeed(village); val control = MeltControl(); control.go(subject, shown)
        val pictures = open("sanxing-radar.gz").use { it.readBytes() }.let { b -> val n = RainNowcast.W * RainNowcast.H; List(4) { b.copyOfRange(it * n, (it + 1) * n) } }; val gauges = open("sanxing-gauges.csv.gz").bufferedReader().readLines().map { l -> val f = l.split(','); RainGauges.Gauge(f[0], f[0], f[1].toDouble(), f[2].toDouble(), moment, f[3].toDouble(), f[4].toDouble()) }
        val points = MeltStore.points(app); feed.points = points; feed.film = RadarFilm.of(pictures.mapIndexed { i, d -> RainRadar.Frame(moment.minusSeconds(600L * i), d) }.reversed()); feed.field = IsleField.of(points.land, measured); feed.rain = RainNow.answer(pictures, moment, gauges, village.coordinate.latitude, village.coordinate.longitude, moment, null); feed.rainKnown = true
        val film = feed.film; val field = feed.field; val rain = feed.rain; val news = MeltNews().apply { known = true }
        page(dark, { MeltHost(control, feed, news, snap, false, emptyList(), true, false, 0, {}, MeltActs({}, {}, {}, {}, {})) }) { settle(1800); feed.film = film; feed.field = field; feed.rain = rain; settle(2700); sides(name); if (wide < 700) rowStandsClear(name); shot("melt-$name"); check(words()) } }

    @Test fun everyPageHasItsPictureItsSentenceAndItsTime() {
        strip("day", false, Subject.DAY, "temp", 400, 860) { t -> assertTrue(t.toString(), "什麼時候出門" in t || "今日重點" in t) }
        strip("damp", false, Subject.DAY, "hum", 400, 860) { t -> assertTrue(t.toString(), t.any { "潮濕" in it }) }
        strip("light-isle", false, Subject.ISLE, "temp", 400, 860) { }; strip("light-sky", false, Subject.SKY, "moon", 400, 860) { }; strip("light-globe", false, Subject.RAIN, "globe", 400, 860) { }
        strip("rain", true, Subject.RAIN, "isle", 400, 860) { t -> assertTrue("it poured on the village: $t", t.any { "正在下" in it }) }
        strip("near", false, Subject.RAIN, "near", 400, 860) { t -> assertTrue(t.toString(), t.any { "正在下" in it }) }
        strip("isle", true, Subject.ISLE, "temp", 400, 860) { t -> assertTrue(t.toString(), t.any { "最熱" in it && "最冷" in it }) }
        strip("safe", false, Subject.SAFE, "calm", 400, 860) { t -> assertTrue(t.toString(), t.any { "沒有任何警報" in it }) }
        strip("sky", true, Subject.SKY, "moon", 400, 860) { t -> assertTrue(t.toString(), "日月" in t) } }
    @Test fun onSmallAndLargeScreensToo() {
        strip("small", false, Subject.RAIN, "isle", 340, 640) { }; strip("tablet", true, Subject.ISLE, "temp", 1200, 800) { }; strip("fold", false, Subject.DAY, "temp", 740, 840) { } }
}
