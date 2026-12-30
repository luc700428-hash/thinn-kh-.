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
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.HourlyWeather
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.trd
import io.atmos.weather.ui.set
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
import io.atmos.weather.widgets.game.three.Engine3
import kotlin.math.abs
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
    private fun shot(name: String) { if (!filming) return; val p = grab(); File(dir, "$name.jpg").outputStream().use { p.compress(Bitmap.CompressFormat.JPEG, 92, it) }; p.recycle() }
    private fun grab(): Bitmap { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val v = views().last(); layout(v)
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1); val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; val c = node.beginRecording(); v.draw(c); node.endRecording()
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; r.createRenderRequest().setWaitForPresent(true).syncAndDraw(); val image = reader.acquireNextImage(); val plane = image.planes[0]; val p = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }; image.close(); r.destroy(); reader.close(); b.recycle()
        return p }

    private fun page(dark: Boolean = false, content: @Composable () -> Unit, act: () -> Unit) { Engine3.flat(true)
        app.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit(); IOS27AppearanceMode.update(app, if (dark) "dark" else "light")
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!; for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(16)); ShadowDialog.reset()
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try { view.setContent { ThinnAppTheme { Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background)) { content() } } }; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(-1, -1)) }; a.setContentView(parent); root = parent; run(160); act() }
        finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }
    private fun settle(ms: Long = 900) { repeat(9) { run(ms / 9); Thread.sleep(90) } }
    /** What waits by the clock on the wall needs the clock on the wall. */ private fun rest() { repeat(6) { Thread.sleep(300); run(260) } }
    private fun tap(t: String) { val name = NAMES[t]; val n = nodes().first { if (name != null) trd(name) in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() else it.config.getOrNull(SemanticsProperties.TestTag) == t }; (generateSequence(n) { it.parent } + walk(n)).first { it.config.contains(SemanticsActions.OnClick) }.config[SemanticsActions.OnClick].action!!.invoke(); run(60) }
    private fun words() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text)?.map { t -> t.text } ?: emptyList() }
    private fun sides(what: String) { val bad = nodes().filter { n -> val b = n.boundsInRoot; n.config.contains(SemanticsActions.OnClick) && b.width > 0 && b.height > 0 && (b.left < -1f || b.right > w + 1f) && generateSequence(n) { it.parent }.none { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) } }; assertTrue("$what: " + bad.map { it.boundsInRoot }, bad.isEmpty()) }
    private val measured = Measured(listOf(Spot("臺北", 25.04, 121.51, 6.0, 14.2, 3.0, 60), Spot("宜蘭", 24.76, 121.75, 7.0, 14.0, 5.0, 10), Spot("花蓮", 23.98, 121.6, 16.0, 17.3, 2.0, 20), Spot("玉山", 23.49, 120.95, 3845.0, 0.1, 6.0, 300), Spot("臺中", 24.15, 120.68, 84.0, 14.4, 3.0, 0), Spot("高雄", 22.63, 120.3, 2.0, 20.1, 5.0, 330), Spot("恆春", 22.0, 120.74, 22.0, 21.2, 10.0, 40), Spot("澎湖", 23.57, 119.56, 10.0, 15.0, 19.0, 20)), 1_798_200_600L,
        listOf(Wet("頭城", 24.86, 121.8, 6.5), Wet("宜蘭", 24.76, 121.75, 2.0), Wet("花蓮", 23.98, 121.6, .5), Wet("臺中", 24.15, 120.68, 0.0), Wet("高雄", 22.63, 120.3, 0.0)), 1_798_200_600L)
    private val last = Quake(23.9, 121.72, 18.0, 4.8, 1_798_100_000L, "花蓮縣壽豐鄉")

    private val peaks = listOf(io.atmos.weather.snow.Peak.DATUN to (15 to 45), io.atmos.weather.snow.Peak.TAIPING to (35 to 50), io.atmos.weather.snow.Peak.XUESHAN to (55 to 55), io.atmos.weather.snow.Peak.HEHUAN to (60 to 60), io.atmos.weather.snow.Peak.ALISHAN to (0 to 5), io.atmos.weather.snow.Peak.YUSHAN to (30 to 30)).map { (p, v) -> io.atmos.weather.snow.PeakSnow(p, v.first, v.second, java.time.Instant.parse("2026-12-26T18:00:00Z"), if (p == io.atmos.weather.snow.Peak.DATUN) 1.6 else -4.0) }
    private val NAMES = Layer.entries.associate { "isle-${it.name}" to it.label } + mapOf("isle-cut-ALL" to "全景", "isle-cut-NS" to "南北剖面", "isle-cut-EW" to "東西剖面", "isle-WAVE" to "震波")
    /** Radar pictures of a real rainy hour, as the app keeps them. */
    private val moment = java.time.Instant.ofEpochSecond(System.currentTimeMillis() / 600_000 * 600)
    private val film by lazy { val b = java.util.zip.GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("rain/sanxing-radar.gz")!!).use { it.readBytes() }; val n = io.atmos.weather.comfort.rain.RainNowcast.W * io.atmos.weather.comfort.rain.RainNowcast.H; io.atmos.weather.melt.RadarFilm.of(List(4) { io.atmos.weather.comfort.rain.RainRadar.Frame(moment.minusSeconds(600L * it), b.copyOfRange(it * n, (it + 1) * n)) }.reversed())!! }
    /** Clouds on the same net: a front over the north and loose ones in the south, drifting east. */
    private val clouds by lazy { val w = io.atmos.weather.comfort.rain.RainNowcast.W; val n = io.atmos.weather.comfort.rain.RainNowcast.H; io.atmos.weather.melt.RadarFilm.of(List(3) { k -> io.atmos.weather.comfort.rain.RainRadar.Frame(moment.minusSeconds(1200L * (2 - k) + 1800), ByteArray(w * n) { i -> val x = i % w - k * 9f; val y = (i / w).toFloat(); val a = kotlin.math.sin(x * .021f + kotlin.math.sin(y * .017f) * 1.7f) * .5f + kotlin.math.sin(y * .033f - x * .013f) * .5f + kotlin.math.sin(x * .071f + y * .053f) * .22f; (((a * .5f + (y - 230) / 260f) * 60).coerceIn(0f, 60f)).toInt().toByte() }) }, 7)!! }
    private val village = Here(23.5635, 120.4743)
    @Composable private fun Sky(start: Layer, home: Here? = village) = IsleContent(measured, false, emptyList(), null, home, start, {}, peaks, film = film, clouds = clouds, far = {})
    @Composable private fun Ground(q: Quake?, start: Layer = Layer.DEEP, live: Quake? = null, home: Here? = Here(25.03, 121.54)) = IsleContent(measured, false, IsleData.packed(app), q, home, start, {}, live = live)

    @Test fun theAirByDayAndByNight() { for (dark in listOf(true, false)) for ((n, a, b) in listOf(Triple("phone", 400, 860), Triple("small", 340, 640), Triple("fold", 720, 800), Triple("tablet", 1200, 780), Triple("land", 860, 400))) { if (!dark && n in listOf("small", "fold")) continue; val tag = "$n-${if (dark) "night" else "day"}"; w = a; h = b
        page(dark, { Sky(Layer.RAIN) }) { settle(1500); sides(tag); shot("isle-$tag-RAIN"); val t = words(); assertTrue("$t", "降雨雷達" in t && t.any { "雷達實測，中央氣象署" in it } && t.containsAll(listOf("小雨", "中雨", "大雨")) && t.any { "這一小時雨最大：頭城 6.5 mm" in it }); assertTrue("what the radar says of the village: $t", t.any { "看雷達" in it })
            if (n == "phone") for (q in Layer.sky.drop(1)) { tap("isle-${q.name}"); settle(1500); sides("$tag $q"); shot("isle-$tag-${q.name}"); if (q == Layer.SNOW) assertTrue(words().any { "陽明山降雪 15%，下冰霰 45%" in it } && "合歡山最可能下雪，60%" in words()); if (q == Layer.WIND) assertTrue(words().any { "澎湖" in it }) } } } }
    /** What comes is never told as if it had been seen. */
    @Test fun whatIsSeenAndWhatIsReckonedAreKeptApart() { w = 400; h = 860; page(true, { Sky(Layer.RAIN) }) { settle(1200); val bar = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == "melt-bar-rain" }; val set = walk(bar).first { it.config.contains(SemanticsActions.SetProgress) }.config[SemanticsActions.SetProgress].action!!
        set(1f); settle(1800); var t = words(); assertTrue("$t", t.any { "推估，依雷達上雨的走向" in it } && t.none { "雷達實測" in it } && t.any { "越久越不準" in it }); shot("isle-phone-later")
        set(0f); settle(1800); t = words(); assertTrue("$t", t.any { "雷達實測，中央氣象署" in it } && t.none { "推估" in it }); assertTrue("the gauges speak of now only", t.none { "mm" in it }) } }
    private val south = Quake(22.4, 120.7, 45.0, 5.1, 1_798_200_000L, "屏東縣來義鄉"); private val east = Quake(24.6, 122.1, 62.0, 5.4, 1_798_200_000L, "宜蘭縣近海")
    @Test fun theGroundIsCutOpenWhereTheEarthquakeWas() { for ((n, a, b, q) in listOf(listOf("phone", 400, 860, last), listOf("east", 400, 860, east), listOf("south", 400, 860, south), listOf("small", 340, 640, south), listOf("tablet", 1200, 780, last), listOf("land", 860, 400, south))) for (dark in listOf(true, false)) { if (!dark && n in listOf("small", "land")) continue; val tag = "$n-${if (dark) "night" else "day"}"; w = a as Int; h = b as Int; page(dark, { Ground(q as Quake) }) { until("震央"); settle(4500); sides("deep $tag"); shot("deep-$tag"); val t = words(); assertTrue(t.toString(), "震央" in t && "50 km" in t && t.any { "規模 ${(q as Quake).size}，深 ${q.depth.toInt()} 公里" == it }); if (q === south) assertTrue(t.toString(), "歐亞板塊" in t && t.any { "歐亞板塊往東，鑽到菲律賓海板塊底下。" in it }); if (q === east) assertTrue(t.toString(), "菲律賓海板塊" in t && t.any { "菲律賓海板塊往北，鑽到歐亞板塊底下。" in it })
        if (n == "phone") { tap("isle-cut-EW"); rest(); shot("deep-$tag-EW"); assertTrue(words().toString(), words().containsAll(listOf("歐亞板塊", "菲律賓海板塊"))); tap("isle-cut-ALL"); rest(); shot("deep-$tag-all"); assertTrue("it stays whole when asked to", "震央" !in words()); tap("isle-WAVE"); rest(); rest(); shot("isle-$tag-WAVE"); assertTrue(words().any { "花蓮縣壽豐鄉" in it || "強震波到你這裡了" in it }) } } } }
    /** The rock is worked out beside the picture: that takes real time. */ private fun until(t: String) { for (i in 0 until 60) { if (t in words()) return; settle(450) }; fail("$t never came: ${words()}") }
    /** On the home page the radar is the same island; tapping it or one of its four ways leads on. */
    @Test fun theCardOfTheHomePageShowsTheIsland() { for (dark in listOf(true, false)) { w = 400; h = 860; val went = ArrayList<String>(); val at = WeatherCity("t", "三星", GeoPoint(village.lat, village.lon)); val now = moment
        val weather = WeatherSnapshot(at, now, now, "test", 22.0, 23.0, 82, 14.0, 1004.0, WeatherCondition.RAIN, true, null, null, (0..5).map { HourlyWeather(now.plusSeconds(3600L * it), 22.0 - it, 60 - it * 8, 0.0) }, timeZoneId = "Asia/Taipei")
        page(dark, { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(14.dp)) { io.atmos.weather.ui.RadarThreeHourContent(weather, null, false, {}, {}, now, picture = { IsleRadarPicture(weather, film to clouds) { went += it } }, past = { ink, soft -> io.atmos.weather.ui.PastRainBars(List(48) { if (it in 20..29) (it - 19) * .4 else 0.0 }, ink, soft) }) } }) { settle(1500); rest(); sides("card"); shot("card-${if (dark) "night" else "day"}"); val t = words(); assertTrue("$t", t.containsAll(listOf("降雨雷達", "雲", "溫度", "雪", "風", "這兩天下了多少")) && t.any { "雷達實測" in it })
            press("雲"); press("溫度"); tap("home-radar-picture"); assertEquals(listOf("satellite", "radar:TEMP", "radar"), went) } } }
    /** The page of earthquakes has the ground as one of its parts, under its own header and over the dock. */
    @Test fun theGroundIsAPartOfThePageOfEarthquakes() { for (dark in listOf(true, false)) { w = 400; h = 860; page(dark, { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, emptyList(), onRefreshReports = {}, onRegion = {}) }) { settle(); press("地底"); settle(1500); rest(); rest(); sides("ground"); shot("quake-${if (dark) "night" else "day"}"); assertTrue(words().toString(), words().containsAll(listOf("地底", "全景", "東西剖面", "震波"))) } } }
    /** r173 lifted the header of the page over everything: a report that was opened lay under its title and its switch. */
    /** 「我希望他能夠是動態的」: the drops hung in the air. Now they fall, and nothing but them and the clouds changes. */
    @Test fun theRainOnTheHomeCardFalls() { w = 400; h = 420; val at = WeatherCity("t", "三星", GeoPoint(village.lat, village.lon)); val now = moment; val weather = WeatherSnapshot(at, now, now, "test", 22.0, 23.0, 82, 14.0, 1004.0, WeatherCondition.RAIN, true, null, null, emptyList(), timeZoneId = "Asia/Taipei"); for (dark in listOf(true, false)) page(dark, { androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().padding(14.dp)) { IsleRadarPicture(weather, film to clouds) {} } }) { settle(1500)
        fun pixels() = grab().let { b -> IntArray(b.width * b.height).also { q -> b.getPixels(q, 0, b.width, 0, 0, b.width, b.height) } }
        val a = pixels(); shot("card-rain-1-$dark"); settle(180); val b = pixels(); shot("card-rain-2-$dark"); settle(180); val c = pixels(); fun off(x: IntArray, y: IntArray) = x.indices.count { x[it] != y[it] } * 100f / x.size
        assertTrue("it moves: ${off(a, b)}% ${off(b, c)}%", off(a, b) > .3f && off(b, c) > .3f && off(a, b) < 45f) } }
    @Test fun aReportThatIsOpenedCoversThePageItCameFrom() { w = 400; h = 860; val quake = io.atmos.weather.earthquake.EarthquakeReport("r", moment, "花蓮縣政府西南方 31.0 公里 (位於花蓮縣萬榮鄉)", 3.5, 23.9, 23.74, 121.41, "2級", "花蓮縣萬榮鄉發生規模3.5有感地震", "https://scweb.cwa.gov.tw/", "小區域有感", listOf("花蓮縣" to "2級", "南投縣" to "1級"))
        fun top(b: Bitmap) = IntArray(b.width * 230).also { b.getPixels(it, 0, b.width, 0, 0, b.width, 230) }
        for (dark in listOf(true, false)) { var alone = IntArray(0); var over = IntArray(0)
            page(dark, { androidx.compose.material3.MaterialTheme(colorScheme = io.atmos.weather.ui.BrandPalette.dark) { io.atmos.weather.earthquake.SeismicReportDetailPage(quake, null, {}, {}) } }) { settle(1500); alone = top(grab()) }
            page(dark, { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, listOf(quake), onRefreshReports = {}, onRegion = {}) }) { settle(); press("報告"); settle(1500); shot("report-list-$dark"); press("最大震度"); settle(1500); shot("report-open-$dark"); over = top(grab()) }
            val off = alone.indices.count { i -> val a = alone[i]; val b = over[i]; maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255))) > 24 }
            assertTrue("$off of ${alone.size} points of the top differ", off < alone.size / 200) } }
    @Test fun aWarningIsShownAtOnce() { page(true, { Ground(last, live = south, home = null) }) { until("剛剛發生的地震"); settle(2600); assertTrue(words().toString(), "剛剛發生的地震" in words() && "速報推估，以官方公布為準" in words()); shot("deep-live") } }
    @Test fun otherTonguesAndNoNetwork() { w = 360; h = 700; I18n.set(app, I18n.Lang.DE); page(true, { Sky(Layer.RAIN) }) { settle(); sides("de"); shot("isle-DE") }; page(true, { Ground(south, home = null) }) { until("Epizentrum"); settle(2600); sides("de deep"); shot("deep-DE") }; I18n.set(app, I18n.Lang.ZH_TW); var asked = 0; page(true, { IsleContent(null, true, emptyList(), null, null, Layer.TEMP, {}) { asked++ } }) { settle(); press("觀測資料暫時拿不到，點一下再試"); assertEquals(1, asked) } }
}
