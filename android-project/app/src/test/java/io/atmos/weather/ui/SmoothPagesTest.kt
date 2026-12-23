package io.atmos.weather.ui

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import io.atmos.weather.domain.model.*
import io.atmos.weather.domain.repository.*
import io.atmos.weather.presentation.home.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * 26.1: a page that nobody touches may draw (points, rain, light) but must not recompose: animated
 * values are read while drawing. One card on the home page that broke this rule was rebuilt 120
 * times a second. Scrolling is measured as well and written to build/smooth.txt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w412dp-h915dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SmoothPagesTest : IPadFixture() {
    private val w = 824; private val h = 1830; private val step = 8L
    private class Result(val changes: Long, val still: List<Float>, val scroll: List<Float>, val scrollChanges: Long, val opening: Float, val painting: Float)

    private var brief = false
    private fun measure(name: String, content: @Composable () -> Unit): Result {
        val c = RuntimeEnvironment.getApplication(); c.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit()
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay()
        ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(step))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try {
            val opened = System.nanoTime(); var opening = 0f
            view.setContent { ThinnAppTheme { AdaptiveWindowProvider { content() } } }
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }; a.setContentView(parent)
            val sheet = android.graphics.RenderNode("page").apply { setPosition(0, 0, w, h) }
            fun frame(): Float {
                val began = System.nanoTime()
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
                parent.draw(sheet.beginRecording()); sheet.endRecording(); return (System.nanoTime() - began) / 1e6f
            }
            fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
            var sum = 0f; repeat(12) { val f = frame(); opening = maxOf(opening, f); sum += f }; if (brief || System.nanoTime() < opened) return Result(0, emptyList(), emptyList(), 0, opening, sum)
            repeat(600) { frame() }
            // What the graphics chip has to paint for one frame, painted here by the processor: only good for comparing pages.
            val painting = if (System.getenv("THINN_PAINT") != null) paint(parent) { frame() } else 0f
            val writers = java.util.TreeMap<String, Int>()
            val watch = if (System.getenv("THINN_WRITERS") == null) null else androidx.compose.runtime.snapshots.Snapshot.registerGlobalWriteObserver { s ->
                val at = Throwable().stackTrace.filter { it.className.startsWith("io.atmos") && !it.className.contains("SmoothPages") }.take(2).joinToString(" < ") { it.className.substringAfterLast('.') + ":" + it.lineNumber }.ifEmpty { Throwable().stackTrace.drop(3).take(9).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName } }
                writers.merge(at, 1, Int::plus) }
            if (System.getenv("THINN_FILM") != null) repeat(3) { n -> photograph(parent, File("build/smooth-${name.replace(' ', '-')}-$n.png")); repeat(60) { frame() } }
            val before = changes(); val still = List(240) { frame() }; val idle = changes() - before; watch?.dispose(); if (watch != null) println(writers.entries.sortedByDescending { it.value }.take(12).joinToString("\n") { "  ${it.value}  ${it.key}" })
            // A finger running up the page, then the fling.
            var down = 0L; var y = h * .8f
            fun touch(action: Int) { val now = SystemClock.uptimeMillis(); if (action == MotionEvent.ACTION_DOWN) down = now; MotionEvent.obtain(down, now, action, w - 16f, y, 0).also { parent.dispatchTouchEvent(it); it.recycle() } }
            fun swipe(): List<Float> { y = h * .8f; touch(MotionEvent.ACTION_DOWN); val out = ArrayList<Float>(); repeat(24) { y -= 34f; touch(MotionEvent.ACTION_MOVE); out += frame() }; touch(MotionEvent.ACTION_UP); repeat(70) { out += frame() }; return out }
            if (System.getenv("THINN_HOME") != null) { val dir = File("build/motion-films/show-${name.replace(' ', '-')}").apply { deleteRecursively(); mkdirs() }; var n = 0
                fun shot() = photograph(parent, File(dir, "%04d.jpg".format(n++)))
                repeat(230) { frame(); frame(); shot() }; y = h * .8f; touch(MotionEvent.ACTION_DOWN); repeat(30) { y -= 13f; touch(MotionEvent.ACTION_MOVE); frame(); y -= 13f; touch(MotionEvent.ACTION_MOVE); frame(); shot() }; touch(MotionEvent.ACTION_UP); repeat(110) { frame(); frame(); shot() } }
            swipe(); val mid = changes(); val scroll = swipe() + swipe(); return Result(idle, still, scroll, changes() - mid, opening, painting)
        } finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }
    private fun paint(root: View, step: () -> Unit): Float {
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2); val node = android.graphics.RenderNode("paint").apply { setPosition(0, 0, w, h) }
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; val out = ArrayList<Float>()
        repeat(9) { step(); root.draw(node.beginRecording()); node.endRecording(); val t = System.nanoTime(); r.createRenderRequest().setWaitForPresent(true).syncAndDraw(); out += (System.nanoTime() - t) / 1e6f; reader.acquireNextImage()?.close() }
        r.destroy(); reader.close(); return out.sorted()[4]
    }
    /** For the design review (THINN_FILM=1): the page as a phone's own renderer draws it. */
    private fun photograph(root: View, to: File) {
        val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1)
        val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; root.draw(node.beginRecording()); node.endRecording()
        val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }; r.createRenderRequest().setWaitForPresent(true).syncAndDraw()
        val image = reader.acquireNextImage(); val plane = image.planes[0]
        val b = android.graphics.Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, android.graphics.Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
        to.outputStream().use { b.compress(if (to.extension == "jpg") android.graphics.Bitmap.CompressFormat.JPEG else android.graphics.Bitmap.CompressFormat.PNG, 97, it) }; b.recycle(); image.close(); r.destroy(); reader.close()
    }
    private fun List<Float>.at(p: Float) = sorted()[(p * (size - 1)).toInt()]

    @Test fun pagesAtRestDrawButDoNotRecompose() {
        installOfflineWorkspaceNetwork(); val context = RuntimeEnvironment.getApplication(); initializeWorkspaceWorkers(context)
        val stores = ArrayList<ViewModelStore>()
        fun home(cond: WeatherCondition, day: Boolean): @Composable () -> Unit {
            val repo = object : WeatherDataRepository { override suspend fun load(city: WeatherCity, forceRefresh: Boolean) = WeatherLoadResult.Success(weather().copy(city = city, condition = cond, isDay = day), false, false) }
            val vm = WeatherViewModel(repo, context); stores += ViewModelStore().apply { put("weather", vm) }; return { WeatherHomeScreen(vm, {}) }
        }
        val pages = listOf<Pair<String, @Composable () -> Unit>>(
            "home clear" to home(WeatherCondition.CLEAR, true), "home rain" to home(WeatherCondition.RAIN, false),
            "settings" to { AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, {}) },
            "language" to { LanguagePage {} }, "theme" to { ThemeColorPage {} }, "alarms" to { io.atmos.weather.alarm.WeatherAlarmPage {} },
            "sponsor" to { io.atmos.weather.support.SponsorPage {} }, "briefings" to { io.atmos.weather.briefing.WeatherBriefingSettingsPage({}) },
            "quake setup" to { io.atmos.weather.permission.QuakeSetup {} }, "santa" to { io.atmos.weather.santa.SantaTrackerPage(weather()) {} },
            "haptics" to { val e = remember { io.atmos.weather.haptics.HapticEngine(context) }; Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { io.atmos.weather.haptics.HapticSettingsPanel(io.atmos.weather.haptics.HapticSettings(), e) {} } },
            "tools" to { AppGlassToolsPage({}, {}, {}, {}) }, "tasks" to { io.atmos.weather.task.TaskCenterPage {} },
            "marine" to { io.atmos.weather.ocean.MarinePage(SampleCities.all.first()) {} }, "typhoon" to { io.atmos.weather.typhoon.TyphoonCenterPage(emptyList(), {}) },
            "insights" to { io.atmos.weather.insights.WeatherInsightsPage(weather(), false) {} }, "seismic" to { io.atmos.weather.earthquake.SeismicLiveMapPage({}, {}, emptyList(), onRefreshReports = {}) },
            "sky" to { io.atmos.weather.sky.SkyPlannerPage(SampleCities.all.first(), "Asia/Taipei") {} }, "stars" to { io.atmos.weather.sky.StarMapPage(SampleCities.all.first()) {} },
            "widgets" to { WidgetSettingsPage {} }, "island" to { IslandSettingsPage {} },
            "update" to { io.atmos.weather.update.UpdateCenterContent(io.atmos.weather.next.NextOtaState.UpToDate, "26.1.001", null, null, true, {}, {}, {}, {}, {}, false, emptyList(), "0", {}) },
        ) + listOf("live", "pressure", "calendar", "rules", "family", "snap", "closure", "water", "kit", "shelter", "disaster", "transit", "buddy").map { id ->
            Pair<String, @Composable () -> Unit>("life $id") { io.atmos.weather.life.LifeFeaturePage(id, weather()) {} } }
        val only = System.getenv("THINN_PAGES")?.split(','); val lines = ArrayList<String>(); val restless = ArrayList<String>()
        for ((name, page) in pages) {
            if (only != null && name !in only) continue
            // THINN_OPEN=1: only how long a page keeps the phone busy when it opens, once everything has been used before.
            if (System.getenv("THINN_OPEN") != null) { repeat(5) { brief = true; measure(name, page) }; val r = measure(name, page); brief = false; lines += "%-12s opening %.1f ms, first twelve frames %.1f ms".format(name, r.opening, r.painting); continue }
            val r = measure(name, page)
            lines += "%-12s idle recompositions in 240 frames: %4d   still %.2f / %.2f ms   scroll %.2f / %.2f / max %.2f ms, recompositions %d   opening %.1f ms   painting %.0f ms".format(name, r.changes, r.still.at(.5f), r.still.at(.95f), r.scroll.at(.5f), r.scroll.at(.95f), r.scroll.at(1f), r.scrollChanges, r.opening, r.painting)
            if (r.changes > 12) restless += "$name ${r.changes}"
        }
        stores.forEach { it.clear() }
        File("build/smooth.txt").writeText(lines.joinToString("\n")); println(lines.joinToString("\n"))
        assertTrue("Recomposing at rest: $restless", restless.isEmpty())
    }
}
