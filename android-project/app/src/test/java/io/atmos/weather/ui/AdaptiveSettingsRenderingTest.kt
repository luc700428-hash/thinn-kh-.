package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.node.RootForTest
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import androidx.compose.foundation.background
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/** 動態島與即時動態 and the map pages on a phone, an unfolded foldable and a landscape tablet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveSettingsRenderingTest {
    private fun nodes(view: View): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
        if (view is RootForTest) return walk(view.semanticsOwner.unmergedRootSemanticsNode)
        return if (view is ViewGroup) (0 until view.childCount).flatMap { nodes(view.getChildAt(it)) } else emptyList()
    }

    private fun render(name: String, w: Int, h: Int, content: @androidx.compose.runtime.Composable () -> Unit): String {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        io.atmos.weather.stillAnimations(a);io.atmos.weather.steadyFrames()
        val view = ComposeView(a)
        view.setContent { ThinnAppTheme { AdaptiveWindowProvider { content() } } }
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/life-pages").apply { mkdirs() }.let { File(it, "$name.png").outputStream().use { s -> bmp.compress(Bitmap.CompressFormat.PNG, 100, s) } }
        val text = nodes(parent).flatMap { n -> (if (n.config.contains(SemanticsProperties.Text)) n.config[SemanticsProperties.Text].map { it.text } else emptyList()) +
            (if (n.config.contains(SemanticsProperties.ContentDescription)) n.config[SemanticsProperties.ContentDescription] else emptyList()) }.joinToString("|")
        c.pause().stop().destroy()
        return text
    }

    private val sizes = listOf("phone" to (822 to 1782), "fold" to (1380 to 1682), "tablet" to (2560 to 1600))

    @Test fun islandPageShowsAPictureAndFewChoices() {
        for ((n, s) in sizes) {
            val text = render("island-$n", s.first, s.second) { IslandSettingsPage {} }
            assertTrue(text, text.contains("動態島與即時動態") && text.contains("試試看") && text.contains("要顯示的事件") && text.contains("地震速報") && text.contains("鎖定畫面的天氣"))
            assertTrue(text, !text.contains("支援所有 Android 品牌") && !text.contains("系統協定"))
        }
    }

    @Test fun appearancePageShowsPreviews() {
        val text = render("appearance-phone", 822, 1782) { IOS27AppearancePage({}) {
            SettingsSectionTitle("玻璃"); IOSV25SettingsGroup { GlassPreviewArt(.66f, .55f, .65f, false) }
            SettingsSectionTitle("動態"); IOSV25SettingsGroup { MotionPreviewArt(.5f, .5f, false) } } }
        assertTrue(text, text.contains("外觀") && text.contains("自動") && text.contains("玻璃") && !text.contains("手動模式會保留"))
    }

    @Test fun seismicMonitorAndToolsAreQuiet() {
        val now = System.currentTimeMillis()
        val r = java.util.Random(7)
        val fake = (0 until 120).map { i -> io.atmos.weather.earthquake.SeismicStation("s$i", "測站$i", 22.2 + r.nextDouble() * 2.9, 120.2 + r.nextDouble() * 1.6,
            if (i % 9 == 0) 1.4 else .1 + r.nextDouble() * .4, .2 + r.nextDouble() * 2, io.atmos.weather.earthquake.StationAvailability.ONLINE, now) }
        io.atmos.weather.earthquake.ExpTechSeismicService.live.value = io.atmos.weather.earthquake.RealtimeDisplay(enabled = true, rtsStatus = "即時", lastRtsAt = now, stations = fake)
        val text = render("seismic-monitor", 822, 1782) { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, emptyList(), onRefreshReports = {}, onRegion = {}) }
        assertTrue(text, text.contains("地震") && listOf("監測", "報告", "地底", "演練").all { it in text } && text.contains("台灣") && !text.contains("臺灣與離島"))
        val jp = render("seismic-monitor-japan", 822, 1782) { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, emptyList(), onRefreshReports = {},
            region = io.atmos.weather.earthquake.SeismicRegion.Kind.JAPAN, onRegion = {}) }
        assertTrue(jp, jp.contains("日本"))
        val jmaReport = io.atmos.weather.earthquake.EarthquakeReport("jma-1", java.time.Instant.now().minusSeconds(3600), "岩手県沖", 4.0, 40.0, 39.6, 142.3,
            "1", "岩手県沖 M4.0", "https://www.jma.go.jp/", "日本氣象廳")
        render("seismic-report-japan", 822, 900) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFF1B222C))) {
            io.atmos.weather.earthquake.SeismicReportMiniMap(jmaReport, androidx.compose.ui.Modifier.size(320.dp, 320.dp),
                io.atmos.weather.earthquake.SeismicPlace("嘉義市", 23.48, 120.45, "test")) } }
        render("seismic-monitor-malaysia", 822, 1782) { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, listOf(jmaReport.copy(id = "metmy-1", latitude = 5.9, longitude = 116.5, category = "MetMalaysia")),
            onRefreshReports = {}, region = io.atmos.weather.earthquake.SeismicRegion.Kind.MALAYSIA, onRegion = {}) }
        io.atmos.weather.earthquake.ExpTechSeismicService.live.value = io.atmos.weather.earthquake.RealtimeDisplay()
        render("seismic-world", 822, 1782) { io.atmos.weather.earthquake.WorldQuakePage(40.7, -74.0) }
        val tools = render("seismic-tools", 822, 1782) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(16.dp)) {
                io.atmos.weather.earthquake.SeismicReplayPlayer(null, 2, 18f, 60f, true, false, 1f, {}, {}, {}, {}, {}, listOf(6f, 14f, 30f),
                    io.atmos.weather.earthquake.SeismicSimulation.custom(0L, io.atmos.weather.earthquake.SeismicSimulation.Place.HUALIEN, 6.8))
                io.atmos.weather.earthquake.SeismicDrillPanel({}, {}, {}, { _, _ -> })
            }
        }
        assertTrue(tools, tools.contains("第 2 報") && tools.contains("上一報") && tools.contains("各地預估震度") && tools.contains("花蓮縣") && tools.contains("自訂演練"))
    }

    @Test fun japanMonitorMapDrawsPrefecturesStationsAndWaves() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        kotlinx.coroutines.runBlocking { io.atmos.weather.earthquake.JapanPrefectureAtlas.load(ctx) }
        val inc = io.atmos.weather.earthquake.JapanDrills.scenario(ctx, 1_000_000L, nankai = true)
        val net = io.atmos.weather.earthquake.JapanStrongMotion.points(ctx).map { io.atmos.weather.earthquake.SeismicStation(it.code, it.pref, it.lat, it.lon, null, null) }
        val at = 1_000_000L + 38_000L
        val st = io.atmos.weather.earthquake.SeismicDrillField.stations(inc, net, at)
        render("japan-monitor", 822, 1500) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(411.dp, 750.dp)) {
                io.atmos.weather.earthquake.JapanMonitorMap(true, st, inc, inc.latitude!! to inc.longitude!!, 20.0, inc.originAtMs,
                    androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(at) }, io.atmos.weather.earthquake.AbroadEew.Place(35.68, 139.76),
                    androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }, 1f, androidx.compose.ui.geometry.Offset.Zero, { _, _ -> }, 0f, 0f, 0f)
            }
        }
    }

    @Test fun malaysiaMonitorMapDrawsStatesAndNeighbours() {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        kotlinx.coroutines.runBlocking { io.atmos.weather.earthquake.JapanPrefectureAtlas.load(ctx, io.atmos.weather.earthquake.JapanPrefectureAtlas.MALAYSIA)
            io.atmos.weather.earthquake.JapanPrefectureAtlas.load(ctx, io.atmos.weather.earthquake.JapanPrefectureAtlas.SEA_COAST) }
        val inc = io.atmos.weather.earthquake.MalaysiaDrills.scenario(ctx, 1_000_000L, sumatra = true)
        val pts = kotlinx.coroutines.runBlocking { io.atmos.weather.earthquake.MalaysiaDrills.statePoints(ctx, inc) }
        val at = 1_000_000L + 60_000L
        render("malaysia-monitor", 822, 1500) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.size(411.dp, 750.dp)) {
                io.atmos.weather.earthquake.JapanMonitorMap(true, pts, inc, null, 20.0, inc.originAtMs,
                    androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(at) }, io.atmos.weather.earthquake.AbroadEew.Place(3.14, 101.69),
                    androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }, 1f, androidx.compose.ui.geometry.Offset.Zero, { _, _ -> }, 0f, 0f, 0f,
                    io.atmos.weather.earthquake.AbroadEew.Region.MALAYSIA)
            }
        }
    }

    @Test fun eewBannerReadsAtAGlance() {
        val now = System.currentTimeMillis()
        io.atmos.weather.earthquake.SeismicUserLocation.choose(org.robolectric.RuntimeEnvironment.getApplication(), "嘉義市")
        val inc = io.atmos.weather.earthquake.EewIncident("banner", 3, "cwa", now, "嘉義縣大埔鄉", 6.4, 12.0, 23.2, 120.6, false, false, originAtMs = now - 4_000,
            localIntensityByCounty = mapOf("嘉義市" to "6弱", "嘉義縣" to "6強", "臺南市" to "5強", "雲林縣" to "5弱", "南投縣" to "4", "高雄市" to "4", "臺中市" to "3"),
            arrivalAtMsByCounty = mapOf("嘉義市" to now + 9_000))
        val text = render("eew-banner", 822, 600) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color.Black).padding(12.dp)) {
                io.atmos.weather.earthquake.SeismicEewBanner(inc, io.atmos.weather.earthquake.SeismicUserLocation.current(org.robolectric.RuntimeEnvironment.getApplication()),
                    androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(now) }, "live", androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) })
            }
        }
        assertTrue(text, text.contains("收到地震預警") && text.contains("第 3 報") && text.contains("M 6.4"))
    }

    @Test fun widgetPageGroupsEveryOptionUnderAPreview() {
        val text = render("widgets-fold", 1380, 1682) { WidgetSettingsPage {} }
        assertTrue(text, text.contains("卡片") && text.contains("不透明度") && text.contains("跟隨手機") && text.contains("天氣天空") && !text.contains("進階自訂"))
        render("widgets-phone", 822, 1782) { WidgetSettingsPage {} }
    }

    @Test fun customCardColoursOfferPalettesAndAMixer() {
        org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("thinn_settings", 0).edit()
            .putInt("widget_card_mode", io.atmos.weather.widgets.CardTheme.Mode.CUSTOM.ordinal).commit()
        val text = render("widgets-custom-colors", 822, 3600) { WidgetSettingsPage {} }
        assertTrue(text, text.contains("自訂配色") && text.contains("精選配色") && text.contains("自己調配") && text.contains("光暈"))
    }

    @Test fun everySettingsArtDraws() {
        // At rest (as with 減少動態效果), so the picture shows each scene's finished moment.
        org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", true).commit()
        render("settings-arts", 822, 5800) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                SettingsArtKind.entries.forEach { SettingsArt(it) }
            }
        }
    }

    @Test fun mapControlsKeepAComfortableWidthOnTablets() {
        val text = render("radar-tablet", 2560, 1600) { io.atmos.weather.radar.NativeRadarViewer(25.03, 121.56, onClose = {}) { MapPills(listOf("降雨雷達", "衛星雲圖"), 0, {}) } }
        assertTrue(text, text.contains("重新讀取"))
    }

    /** Drags the page with a real touch sequence and returns the screen before and after. */
    private fun dragged(content: @androidx.compose.runtime.Composable () -> Unit): Pair<Bitmap, Bitmap> {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        io.atmos.weather.stillAnimations(a);io.atmos.weather.steadyFrames()
        val view = ComposeView(a); view.setContent { ThinnAppTheme { content() } }
        val w = 822; val h = 1782
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        fun settle(n: Int) = repeat(n) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h) }
        fun shot() = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        settle(10); val before = shot()
        var t = android.os.SystemClock.uptimeMillis()
        fun ev(action: Int, x: Float, y: Float) { parent.dispatchTouchEvent(android.view.MotionEvent.obtain(t, t, action, x, y, 0)); t += 16; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        ev(android.view.MotionEvent.ACTION_DOWN, 400f, 900f)
        for (i in 1..20) ev(android.view.MotionEvent.ACTION_MOVE, 400f + i * 12f, 900f + i * 8f)
        ev(android.view.MotionEvent.ACTION_UP, 640f, 1060f)
        settle(6); val after = shot()
        c.pause().stop().destroy()
        return before to after
    }

    private fun moved(p: Pair<Bitmap, Bitmap>): Boolean {
        // Compare the map area between the top controls and the timeline.
        var diff = 0
        for (y in 700 until 1300 step 3) for (x in 60 until 700 step 3) if (p.first.getPixel(x, y) != p.second.getPixel(x, y)) diff++
        return diff > 8
    }

    @Test fun radarMapFollowsTheFinger() {
        assertTrue(moved(dragged { io.atmos.weather.radar.NativeRadarViewer(23.5, 120.5, onClose = {}) {} }))
    }

    @Test fun satelliteMapFollowsTheFinger() {
        val p = dragged { io.atmos.weather.satellite.SatelliteViewer(23.5, 120.5, onClose = {}) {} }
        File("build/life-pages").apply { mkdirs() }.let { d -> listOf("drag-before" to p.first, "drag-after" to p.second).forEach { (n, b) -> File(d, "$n.png").outputStream().use { s -> b.compress(Bitmap.CompressFormat.PNG, 100, s) } } }
        assertTrue(moved(p))
    }
}
