package io.atmos.weather.ui

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.ViewModelStore
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.repository.WeatherDataRepository
import io.atmos.weather.domain.repository.WeatherLoadResult
import io.atmos.weather.presentation.home.WeatherHomeScreen
import io.atmos.weather.presentation.home.WeatherViewModel
import org.junit.Assert.assertTrue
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
import java.io.File
import java.time.Duration

/**
 * 一鏡到底 from the home page into a page and back: 「有非常明顯的掉偵非常無敵卡頓」. While a page travels it and what lies
 * behind it are two finished pictures that are only moved. Whatever writes something down in every one of those frames
 * (because it was told that it had moved) has the phone paint a whole screen of cards again, 120 times a second.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w412dp-h915dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class OpeningPagesTest : IPadFixture() {
    private val w = 824; private val h = 1830; private val step = 8L

    @Test fun whileAPageTravelsNothingIsPaintedAnew() {
        installOfflineWorkspaceNetwork(); val c = RuntimeEnvironment.getApplication(); initializeWorkspaceWorkers(c)
        c.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit()
        val repo = object : WeatherDataRepository { override suspend fun load(city: WeatherCity, forceRefresh: Boolean) = WeatherLoadResult.Success(weather().copy(city = city, condition = WeatherCondition.CLEAR, isDay = true), false, false) }
        val vm = WeatherViewModel(repo, c); val store = ViewModelStore().apply { put("weather", vm) }
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay(); ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(step))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a); val lines = ArrayList<String>(); val restless = ArrayList<String>()
        try {
            view.setContent { ThinnAppTheme { AdaptiveWindowProvider { WeatherHomeScreen(vm, {}) } } }
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }; a.setContentView(parent)
            val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 2); val node = android.graphics.RenderNode("paint").apply { setPosition(0, 0, w, h) }
            val chip = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true }
            var paint = 0f
            fun frame(show: Boolean = false): Float {
                val began = System.nanoTime(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(step))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
                parent.draw(node.beginRecording()); node.endRecording(); val took = (System.nanoTime() - began) / 1e6f
                if (show) { val t = System.nanoTime(); chip.createRenderRequest().setWaitForPresent(true).syncAndDraw(); paint = (System.nanoTime() - t) / 1e6f; reader.acquireNextImage()?.close() }
                return took
            }
            fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::walk)
            fun nodes() = walk((view.getChildAt(0) as androidx.compose.ui.node.RootForTest).semanticsOwner.unmergedRootSemanticsNode)
            fun press(name: String) { val n = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true || n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == name } == true } ?: error("no $name: " + nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { x -> x.text }?.take(12) })
                generateSequence(n) { it.parent }.first { it.config.contains(SemanticsActions.OnClick) }.config[SemanticsActions.OnClick].action!!.invoke() }
            repeat(420) { frame() }
            fun travel(what: String) {
                // The page is built in the first frames; what is counted is its way.
                var wait = 0; while (!FluidMotion.busy && wait++ < 60) frame()
                assertTrue("$what never set out", FluidMotion.busy); repeat(3) { frame(true) }
                val writers = java.util.TreeMap<String, Int>(); val took = ArrayList<Float>(); val painted = ArrayList<Float>()
                val watch = androidx.compose.runtime.snapshots.Snapshot.registerGlobalWriteObserver { _ ->
                    val at = Throwable().stackTrace.filter { it.className.startsWith("io.atmos") && !it.className.contains("OpeningPages") }.take(2).joinToString(" < ") { it.className.substringAfterLast('.') + ":" + it.lineNumber }.ifEmpty { "compose" }; writers.merge(at, 1, Int::plus) }
                try { while (FluidMotion.busy && took.size < 200) { took += frame(true); painted += paint } } finally { watch.dispose() }
                fun List<Float>.at(p: Float) = sorted()[(p * (size - 1)).toInt()]
                lines += "%s: %d frames   work %.1f / %.1f / max %.1f ms   painting %.0f / %.0f ms".format(what, took.size, took.at(.5f), took.at(.9f), took.at(1f), painted.at(.5f), painted.at(.9f))
                writers.entries.sortedByDescending { it.value }.filter { it.value > took.size / 3 }.forEach { lines += "    ${it.value}  ${it.key}"; if (it.key != "compose" && !it.key.startsWith("FluidMotion") && !it.key.startsWith("FluidTravel") && !it.key.startsWith("SteadyClock")) restless += "$what ${it.value} ${it.key}" }
            }
            for (name in System.getenv("THINN_PRESS")?.split(',') ?: listOf("穿什麼", "設定家和公司")) { press(name); travel("opening $name"); repeat(60) { frame() }; a.onBackPressedDispatcher.onBackPressed(); travel("closing $name"); repeat(60) { frame() } }
            chip.destroy(); reader.close()
        } finally { view.disposeComposition(); store.clear(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused); File("build/opening.txt").writeText(lines.joinToString("\n")); println(lines.joinToString("\n")) }
        assertTrue("Told in every frame that it had moved: $restless", restless.isEmpty())
    }
}
