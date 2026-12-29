package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.HapticSettings
import io.atmos.weather.haptics.HapticSettingsPanel
import io.atmos.weather.permission.FirstRunGuide
import io.atmos.weather.permission.QuakeSetup
import io.atmos.weather.presentation.home.WeatherAppearance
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
import java.io.File
import java.time.Duration
import kotlin.math.abs

/**
 * 26.1: films the app's own motion frame by frame at 120 Hz (the real pages, touched like a finger
 * does) and checks that it never jumps, also when it is interrupted half way.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w400dp-h860dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class MotionFilmTest {
    private var w = 800; private var h = 1720
    private val frameMs = 8L

    private inner class Film(val root: View, name: String) {
        private val dir = File("build/motion-films/$name").apply { deleteRecursively(); mkdirs() }
        private var n = 0; private var tick = 0; private val filming = System.getenv("THINN_FILM") != null || System.getenv("THINN_SHOW") != null
        /** Advances one display frame; every [every]-th one is saved. */
        fun frame(every: Int = 2) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(frameMs))
            layout(root)
            // The checks need no pictures; THINN_FILM=1 saves every frame for the design review.
            // Without a picture the frame is still drawn (recorded): Compose places new content as it draws.
            if (tick++ % every == 0 && filming) shot() else android.graphics.RenderNode("frame").apply { setPosition(0, 0, w, h); root.draw(beginRecording()); endRecording() }
        }
        fun run(ms: Long, every: Int = 2, each: () -> Unit = {}) { repeat((ms / frameMs).toInt()) { frame(every); each() } }
        fun shot(as_: String? = null) {
            val b = photograph()
            val show = as_ == null && System.getenv("THINN_SHOW") != null
            File(dir, as_ ?: (if (show) "%04d.jpg" else "%04d.png").format(n++)).outputStream().use { b.compress(if (show) Bitmap.CompressFormat.JPEG else Bitmap.CompressFormat.PNG, if (show) 97 else 100, it) }; b.recycle()
        }
        /** Through the same renderer a phone uses, so shaders and shadows are the real ones. */
        private fun photograph(): Bitmap {
            val reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, 1)
            val node = android.graphics.RenderNode("film").apply { setPosition(0, 0, w, h) }; val c = node.beginRecording(); root.draw(c); node.endRecording()
            val r = android.graphics.HardwareRenderer().apply { setSurface(reader.surface); setContentRoot(node); isOpaque = true; setLightSourceGeometry(w / 2f, 0f, 1200f, 1600f); setLightSourceAlpha(.039f, .19f) }
            r.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            val image = reader.acquireNextImage(); val plane = image.planes[0]
            val b = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, h, Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(plane.buffer) }
            image.close(); r.destroy(); reader.close(); return b
        }
        private var downAt = 0L
        fun touch(action: Int, x: Float, y: Float) {
            val now = SystemClock.uptimeMillis(); if (action == MotionEvent.ACTION_DOWN) { downAt = now; TouchOrigin.down(x, y) }
            MotionEvent.obtain(downAt, now, action, x, y, 0).also { root.dispatchTouchEvent(it); it.recycle() }
        }
        fun tap(at: Offset, holdMs: Long = 80) { touch(MotionEvent.ACTION_DOWN, at.x, at.y); run(holdMs); touch(MotionEvent.ACTION_UP, at.x, at.y) }
        fun find(label: String): Offset = all(root).first { n -> n.config.contains(SemanticsProperties.Text) && n.config[SemanticsProperties.Text].any { it.text == label } && n.boundsInRoot.width > 0 }.boundsInRoot.center
        /** A slow finger along the right edge, let go at rest: the page moves by [dy] and no further. */
        fun drag(dy: Float) {
            val x = w - 14f; var y = if (dy < 0) h * .80f else h * .25f; touch(MotionEvent.ACTION_DOWN, x, y)
            repeat(20) { y += dy / 20; run(frameMs, 100_000); touch(MotionEvent.ACTION_MOVE, x, y) }
            repeat(8) { run(frameMs, 100_000); touch(MotionEvent.ACTION_MOVE, x, y) }
            touch(MotionEvent.ACTION_UP, x, y); run(240, 100_000)
        }
        /** Scrolls the page until [label] is on screen. */
        fun reveal(label: String): Offset {
            repeat(14) {
                if (has(label)) find(label).let { if (it.y in 200f..(h - 120f)) return it }
drag(-640f)
            }
            if (!has(label)) error("no \"$label\"; on screen: " + all(root).filter { it.config.contains(SemanticsProperties.Text) }.joinToString { n -> n.config[SemanticsProperties.Text].joinToString("") { it.text }.take(12) + n.boundsInRoot.let { "@${it.top.toInt()}" } })
            return find(label)
        }
        fun has(label: String) = all(root).any { n -> n.config.contains(SemanticsProperties.Text) && n.config[SemanticsProperties.Text].any { it.text == label } && n.boundsInRoot.width > 0 }
    }

    private fun layout(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
    }
    private fun all(view: View): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
        if (view is RootForTest) return walk(view.semanticsOwner.unmergedRootSemanticsNode)
        return if (view is ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()
    }

    private fun film(name: String, dark: Boolean = false, content: @Composable () -> Unit, act: Film.() -> Unit) {
        val c = RuntimeEnvironment.getApplication()
        c.getSharedPreferences("thinn_settings", 0).edit().clear().putBoolean("reduce_motion", false).putBoolean("sound_enabled", false).commit()
        IOS27AppearanceMode.update(c, if (dark) "dark" else "light")
        // Compose keeps one dispatcher per process; a looper reset between films drops the wake-up it
        // is waiting for and leaves it asleep, so tell it that nothing is on its way.
        val ui = androidx.compose.ui.platform.AndroidUiDispatcher.Main[kotlin.coroutines.ContinuationInterceptor]!!
        for (f in listOf("scheduledTrampolineDispatch", "scheduledFrameDispatch")) ui.javaClass.getDeclaredField(f).apply { isAccessible = true }.setBoolean(ui, false)
        val wasPaused = ShadowChoreographer.isPaused(); val delay = ShadowChoreographer.getFrameDelay()
        // Frames come only when the clock moves: one display frame of 120 Hz at a time.
        ShadowChoreographer.setPaused(true); ShadowChoreographer.setFrameDelay(Duration.ofMillis(frameMs))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try {
            view.setContent { ThinnAppTheme { content() } }
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)) }
            a.setContentView(parent)
            repeat(8) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(frameMs)); layout(parent) }
            Film(parent, name).act()
        } finally { view.disposeComposition(); controller.pause().stop().destroy(); ShadowChoreographer.setFrameDelay(delay); ShadowChoreographer.setPaused(wasPaused) }
    }

    /** The scale and top-left corner a page is drawn at, from its own coordinates. */
    private class Probe { var at: LayoutCoordinates? = null
        fun scale(): Float { val c = at?.takeIf { it.isAttached } ?: return 0f; return (c.localToRoot(Offset(c.size.width.toFloat(), 0f)).x - c.localToRoot(Offset.Zero).x) / c.size.width } }

    @Composable private fun HapticPage(engine: HapticEngine, probe: Probe) {
        var s by remember { mutableStateOf(HapticSettings()) }
        Column(Modifier.fillMaxSize().onGloballyPositioned { probe.at = it }.background(MaterialTheme.colorScheme.background)) {
            IOSSettingsHeader("震動回饋", onBack = {})
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp)) {
                HapticSettingsPanel(s, engine) { s = it }
            }
        }
    }

    @Test fun pagesGrowOutOfTheTapAndSurviveInterruption() {
        val engine = HapticEngine(RuntimeEnvironment.getApplication())
        var a by mutableStateOf(false); var b by mutableStateOf(false)
        val pa = Probe(); val pb = Probe()
        film("page", content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, { b = true }, onAdvancedCategory = { if (it == "觸覺") a = true })
                // B stands before A in the tree on purpose: whichever opened last must be on top.
                MainDetailLayer(b, { b = false }) { Box(Modifier.fillMaxSize().onGloballyPositioned { pb.at = it }) { QuakeSetup {} } }
                MainDetailLayer(a, { a = false }) { HapticPage(engine, pa) }
            }
        }) {
            run(600, 100_000)
            shot("settings.png")
            val rowA = reveal("震動回饋"); shot("settings-lower.png")
            // 1. Open A out of its row and let it settle, then close it.
            tap(rowA)
            val track = ArrayList<Float>()
            run(1100) { track += pa.scale() }
            assertEquals(1f, track.last(), .002f)
            shot("haptics-page.png")
            a = false; run(900); assertFalse("A has left", pa.at?.isAttached == true)
            // 2. A opens → interrupted at 0.12 s → back home → B at once.
            track.clear(); val other = ArrayList<Float>()
            repeat(6) { drag(700f) }; run(300, 100_000)
            val rowB = find("地震設定")
            TouchOrigin.down(rowB.x, h * .86f); a = true; run(136, 2) { track += pa.scale() }
            val turning = track.last(); assertTrue("interrupted mid-flight: $turning", turning in .25f..0.97f)
            a = false; run(96, 2) { track += pa.scale() }
            assertTrue("A is still on its way home", pa.scale() > .3f)
            val sample = { track += pa.scale(); other += pb.scale() }
            touch(MotionEvent.ACTION_DOWN, rowB.x, rowB.y); run(32, 2, sample); touch(MotionEvent.ACTION_UP, rowB.x, rowB.y); run(900, 2, sample)
            File("build/motion-films/track.csv").writeText("a\n" + track.joinToString("\n") + "\nb\n" + other.joinToString("\n"))
            assertTrue(b); assertEquals(1f, other.last(), .002f)
            // No jump: from one 120 Hz frame to the next the page never moves more than a spring this
            // stiff can, and it turns around smoothly at the interruption.
            val moving = track.takeWhile { it > 0f }.drop(1)
            val biggest = moving.zipWithNext { x, y -> abs(y - x) }.maxOrNull() ?: 0f
            assertTrue("page A jumped by $biggest", biggest < .09f)
            val opening = other.filter { it > 0f }.drop(1); val jump = opening.zipWithNext { x, y -> abs(y - x) }.maxOrNull() ?: 0f
            assertTrue("page B jumped by $jump", jump < .09f)
            shot("quake-page.png")
        }
    }

    /** The back swipe holds the page like a card; let go, it goes home into its row, never out to the side. */
    @Test fun theBackSwipeTakesThePageHome() {
        val page = Probe(); var open by mutableStateOf(false)
        film("back", dark = true, content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, { open = true }, onAdvancedCategory = {})
                MainDetailLayer(open, { open = false }) { Column(Modifier.fillMaxSize().onGloballyPositioned { page.at = it }.background(MaterialTheme.colorScheme.background).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                    io.atmos.weather.update.UpdateHero(io.atmos.weather.next.NextOtaState.UpToDate, "26.1.003", null, 0, false, {}, {}, {}, {}); SettingsArt(SettingsArtKind.HEALTH) } }
            }
        }) {
            run(600, 100_000); val row = reveal("地震設定"); tap(row); run(700); assertTrue(open); assertEquals(1f, page.scale(), .002f)
            var c: android.content.Context = root.context; while (c !is ComponentActivity) c = (c as android.content.ContextWrapper).baseContext
            val back = c.onBackPressedDispatcher
            fun at(p: Float) = androidx.activity.BackEventCompat(w - 40f - 500f * p, h * .5f, p, androidx.activity.BackEventCompat.EDGE_RIGHT)
            fun edge(x: Float): Float { val a = page.at!!; return a.localToRoot(Offset(a.size.width * x, 0f)).x }
            fun left() = edge(0f)
            fun right() = edge(1f)
            back.dispatchOnBackStarted(at(0f))
            for (i in 1..40) { back.dispatchOnBackProgressed(at(i / 40f)); frame(); assertTrue("pushed aside: ${left()}..${right()}", left() >= -1f && right() <= w + 1f && abs((left() + right()) / 2 - w / 2f) < w * .06f) }
            assertTrue("held smaller: ${page.scale()}", page.scale() in .88f..0.92f); shot("held.png")
            back.onBackPressed(); run(120, 2) { if (page.at?.isAttached == true) assertTrue(right() <= w + 1f || left() > w) }; shot("home.png"); run(700)
            assertFalse(open); assertFalse("gone home", page.at?.isAttached == true)
        }
    }

    /** A tablet held sideways: the page is pulled out of the tapped card like liquid and drawn back into it. */
    @Test @Config(qualifiers = "zh-rTW-sw800dp-w1280dp-h800dp-land-mdpi") fun aTabletPullsPagesOutAndDrawsThemBackIn() {
        w = 1280; h = 800; var open by mutableStateOf(false); val page = Probe(); assertTrue(FluidWarp.available)
        film("tablet", dark = true, content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, { open = true }, onAdvancedCategory = {})
                MainDetailLayer(open, { open = false }) { Box(Modifier.fillMaxSize().onGloballyPositioned { page.at = it }) { QuakeSetup {} } }
            }
        }) {
            run(600, 100_000); val row = reveal("地震設定"); tap(row); run(1100, 6); assertTrue(open); shot("open.png")
            open = false; run(1000, 6); assertFalse("gone home", page.at?.isAttached == true); shot("home.png")
        }
    }

    /** A page with a window of its own: closed in any way, its last picture goes home in the window underneath. */
    @Test fun aPageWithItsOwnWindowComesHomeToo() {
        var open by mutableStateOf(false)
        film("window", dark = false, content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, { open = true }, onAdvancedCategory = {})
                if (open) ThinnDialog({ open = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { QuakeSetup {} } }
                PagesComingHome()
            }
        }) {
            run(600, 100_000); tap(reveal("地震設定")); run(900, 100_000); assertTrue(open)
            // Its own window is drawn like any other: that is where its last picture comes from.
            val own = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            fun drawOwn() { layout(own); android.graphics.RenderNode("own").apply { setPosition(0, 0, w, h); own.draw(beginRecording()); endRecording() } }
            repeat(90) { run(frameMs, 100_000); drawOwn() }
            // A finger that rests on a button takes the page's photo; that is what comes home.
            val t0 = android.os.SystemClock.uptimeMillis(); own.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0, 0, w / 2f, h / 2f, 0)); run(120, 100_000); drawOwn(); own.dispatchTouchEvent(android.view.MotionEvent.obtain(t0, t0 + 120, 1, w / 2f, h / 2f, 0)); run(60, 100_000)
            open = false; run(40, 1); assertEquals("handed over", 1, FluidLanding.under(null)!!.homing.size)
            run(700, 5)
            // The picture of the closed window is handed over beside the frames: a slow machine needs a few more of them.
            var more = 0; while (FluidLanding.under(null)!!.homing.isNotEmpty() && more++ < 40) { Thread.sleep(25); run(100, 100_000) }
            assertEquals("arrived", 0, FluidLanding.under(null)!!.homing.size); shot("home.png")
        }
    }

    /** 26.1.005 on the emulator: the sheet measured itself inside the page that was still growing, and never came to rest. */
    @Test fun aSheetComesToRest() {
        var open by mutableStateOf(false)
        film("sheet", dark = false, content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { EverydayToolsSheet(if (open) "氣象單位換算" else null) { open = false }; PagesComingHome() }
        }) {
            run(200, 100_000); open = true; run(32, 100_000)
            val own = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
            fun drawOwn() { layout(own); android.graphics.RenderNode("own").apply { setPosition(0, 0, w, h); own.draw(beginRecording()); endRecording() } }
            var changes = 0; val seen = LinkedHashSet<String>()
            val stop = androidx.compose.runtime.snapshots.Snapshot.registerApplyObserver { c, _ -> changes++; c.forEach { seen += it.toString().take(160) } }
            try {
                repeat(400) { run(frameMs, 100_000); drawOwn() }
                println("changes on the way $changes"); changes = 0; seen.clear()
                repeat(120) { run(frameMs, 100_000); drawOwn() }
                println("changes at rest $changes: $seen")
                assertTrue("$changes changes at rest: $seen", changes <= 2)
            } finally { stop.dispose() }
        }
    }

    /** The clock on its wheel, in the sheet that holds it everywhere: there at once, whole, every time it is opened, and turning without being put together again. */
    @Test fun theClockWheelIsThereAtOnceEveryTime() {
        var open by mutableStateOf(false); var hour by mutableIntStateOf(22); var minute by mutableIntStateOf(0)
        film("clock", dark = true, content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                androidx.compose.material3.Text("開始", Modifier.padding(top = 300.dp).clickable { open = true }.padding(20.dp), color = MaterialTheme.colorScheme.onSurface)
                if (open) IOSFormSheet("勿擾開始", onDismiss = { open = false }, onDone = { open = false }) { IOSClockDrums(hour, minute, { hour = it }, { minute = it }) }; PagesComingHome()
            }
        }) {
            run(200, 100_000)
            repeat(3) { round ->
                tap(find("開始")); assertTrue(open); run(40, 100_000); val own = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
                val sheet = Film(own, "clock-$round"); sheet.run(720, 6)
                val first = all(own).filter { it.config.contains(SemanticsProperties.Text) && it.boundsInRoot.width > 0 }.flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }
                println("round $round: $first"); for (t in listOf("AM", "PM", "59")) assertTrue("$t is missing in round $round: $first", t in first)
                // A finger on the hours.
                val y0 = h * .82f; val x = w * .52f; fun touch(kind: Int, y: Float) = own.dispatchTouchEvent(MotionEvent.obtain(android.os.SystemClock.uptimeMillis(), android.os.SystemClock.uptimeMillis(), kind, x, y, 0))
                val was = hour; touch(MotionEvent.ACTION_DOWN, y0); var y = y0; repeat(24) { y -= 9f; sheet.run(8, 3); touch(MotionEvent.ACTION_MOVE, y) }; touch(MotionEvent.ACTION_UP, y); sheet.run(900, 12); println("hour $was -> $hour"); assertNotEquals(was, hour)
                open = false; run(60, 100_000); run(900, 100_000)
            }
        }
    }

    @Test fun iconsSinkAndSpringBack() {
        film("icons", content = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AppGlassSettingsPage(WeatherAppearance(), {}, false, {}, {}, {}, {}, {})
            }
        }) {
            run(80, 2)
            run(400, 100_000)
            for (label in listOf("天氣提醒與通知", "天氣鬧鐘")) { tap(find(label), 160); run(620, 2) }
        }
    }

    @Test fun hapticTilesBeatWithTheirPattern() {
        val engine = HapticEngine(RuntimeEnvironment.getApplication())
        film("haptics", dark = true, content = { HapticPage(engine, Probe()) }) {
            run(300, 100_000); reveal("慶祝")
            for (label in listOf("氣泡", "成功", "慶祝")) { tap(find(label), 40); run(900) }
        }
    }

    @Test fun firstRunShowsTheEarthquakeStory() {
        film("first-run-quake", content = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { QuakeSetup {} } }) {
            run(2400); tap(find("5+"), 40); run(5400); shot("quake-setup.png")
        }
        film("first-run-steps", content = { FirstRunGuide {} }) {
            run(900); shot("welcome.png"); tap(reveal("開始設定"), 60); run(1100); shot("permissions.png")
            tap(reveal("下一步"), 60); run(1500); shot("choices.png"); reveal("觸感與聲音"); run(300); shot("choices-end.png"); tap(reveal("下一步"), 60); run(1500); shot("quake.png"); tap(reveal("完成，開始使用"), 60); run(1000)
        }
        film("first-run-dark", dark = true, content = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { QuakeSetup {} } }) { run(1700, 400); shot("quake-dark.png") }
    }

    /** 光點波場: every picture as the phone draws it, for the design review (THINN_FILM=1). */
    @Test fun everyFieldInItsPlace() {
        if (System.getenv("THINN_FILM") == null) return
        for ((n, kinds) in SettingsArtKind.entries.chunked(3).withIndex()) for (dark in listOf(false, true)) film("fields-$n-${if (dark) "night" else "day"}", dark, content = {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                kinds.forEach { SettingsArt(it) }
                if (n == 4) { LiveSurfaceArt(SurfaceArt.NOW_BAR, Modifier.height(212.dp)); LockWeatherArt(true, false) ; GlassPreviewArt(.66f, .55f, .65f, false) }
            }
        }) { run(1400, 100_000); shot("a.png"); run(1100, 100_000); shot("b.png"); run(1300, 100_000); shot("c.png") }
        val now = java.time.Instant.now()
        val sets: List<Pair<String, @Composable () -> Unit>> = listOf(
            "heroes-0" to { io.atmos.weather.alarm.AlarmHero(null, now) {}
                io.atmos.weather.ocean.OceanHero(io.atmos.weather.ocean.MarineHour(now, 1.8, 60.0, 7.0, null, null, null, null, null, null))
                io.atmos.weather.typhoon.StormHero(null, true, false, "", false) {} },
            "heroes-1" to { io.atmos.weather.life.LifeHero(IOSColors.orange) { AppText("稍後轉涼，記得帶件外套", fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)); AppText("現在 21°C · 體感 20°C · 六小時最低氣溫 20°C"); Spacer(Modifier.height(40.dp)) }
                io.atmos.weather.typhoon.StormHero(null, false, false, "目前沒有影響臺灣的颱風。", false) {}
                io.atmos.weather.permission.PermissionHero(io.atmos.weather.permission.OnboardingPermissions.Item.NOTIFICATIONS, false)
                MotionPreviewArt(.5f, .5f, false) },
            "heroes-2" to { io.atmos.weather.update.UpdateHero(io.atmos.weather.next.NextOtaState.Downloading(.55f), "26.0.410", "26.1.001", 18_000_000, false, {}, {}, {}, {})
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { IOSActivityIndicator(Modifier.size(40.dp)); IOSActivityIndicator() }; IOSLinearProgressIndicator({ .6f }); IOSLinearProgressIndicator() },
            "heroes-3" to { io.atmos.weather.support.SponsorSky(androidx.compose.ui.graphics.Color(0xFFFF9A6B), 0); io.atmos.weather.update.UpdateHero(io.atmos.weather.next.NextOtaState.UpToDate, "26.1.001", null, null, false, {}, {}, {}, {}) },
        )
        for ((name, content) in sets) for (dark in listOf(false, true)) film("$name-${if (dark) "night" else "day"}", dark, content = {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
        }) { run(1400, 100_000); shot("a.png"); run(1100, 100_000); shot("b.png"); run(1300, 100_000); shot("c.png") }
        film("welcome", content = { io.atmos.weather.permission.Welcome {} }) { run(1900, 100_000); shot("a.png"); run(2400, 100_000); shot("b.png") }
        film("ring", dark = true, content = { io.atmos.weather.alarm.AlarmFullScreen("07:30", "起床", true, false, {}, {}, "晴時多雲 21°") }) { run(1900, 100_000); shot("a.png") }
    }

    /** The preview film for the owner, 60 frames a second of the real pages and pictures (THINN_SHOW=1). */
    @Test fun previewOfTheFields() {
        if (System.getenv("THINN_SHOW") == null) return
        val only = System.getenv("THINN_SHOW")!!.split(','); fun wanted(n: String) = "1" in only || n in only
        val now = java.time.Instant.now(); val tall = Modifier.height(212.dp)
        @Composable fun page(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 20.dp, vertical = 44.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
        val kinds = SettingsArtKind.entries
        // Three cards a page; a finger touches the middle one half way.
        for ((n, part) in kinds.chunked(3).withIndex()) for (dark in listOf(false, true)) { val name = "show-$n-${if (dark) "night" else "day"}"; if (!wanted(name)) continue
            film(name, dark, content = { page { part.forEach { SettingsArt(it) }; if (part.size < 3) { LiveSurfaceArt(SurfaceArt.NOW_BAR, tall); GlassPreviewArt(.66f, .55f, .65f, false) } } }) { run(2400); tap(Offset(w * .30f, h * .42f)); run(1200); tap(Offset(w * .72f, h * .46f)); run(1500) } }
        for (dark in listOf(false, true)) { val s = if (dark) "night" else "day"
            if (wanted("show-pages-$s")) film("show-pages-$s", dark, content = { page {
                io.atmos.weather.alarm.AlarmHero(null, now) {}
                io.atmos.weather.ocean.OceanHero(io.atmos.weather.ocean.MarineHour(now, 1.8, 60.0, 7.0, null, null, null, null, null, null))
                io.atmos.weather.typhoon.StormHero(null, true, false, "", false) {}
                val dams = listOf(Triple("石門水庫", 20_000.0, 72.0), Triple("曾文水庫", 50_000.0, 46.0), Triple("翡翠水庫", 33_000.0, 91.0), Triple("日月潭", 12_000.0, 64.0)).mapIndexed { i, d ->
                    io.atmos.weather.life.Reservoirs.Level(io.atmos.weather.life.Reservoirs.Info("$i", d.first, "北部", d.second), d.second * d.third / 100, d.third, null) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { dams.forEach { io.atmos.weather.life.WaterTank(it.percent, Modifier.weight(1f).height(150.dp), 22.dp, big = true) } }
            } }) { run(5200) } }
        val loaded = mutableFloatStateOf(.04f)
        if (wanted("show-update")) film("show-update", content = {
            val done = loaded.floatValue
            page { io.atmos.weather.update.UpdateHero(if (done < 1f) io.atmos.weather.next.NextOtaState.Downloading(done) else io.atmos.weather.next.NextOtaState.UpToDate, "26.1.001", if (done < 1f) "26.1.001" else null, 18_000_000, false, {}, {}, {}, {})
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { io.atmos.weather.support.SponsorSky(androidx.compose.ui.graphics.Color(0xFFFF9A6B), 0) } }
        }) { run(3600) { loaded.floatValue = (loaded.floatValue + .0023f).coerceAtMost(1f) }; run(2000) }
        if (wanted("show-welcome")) film("show-welcome", content = { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { io.atmos.weather.permission.Welcome {} } }) { run(5200) }
        if (wanted("show-logo")) { val at = mutableIntStateOf(0); val list = listOf("晴" to LogoLook(LogoLook.Sky.DAY, .08f), "晴時多雲" to LogoLook.brand, "陰雨" to LogoLook(LogoLook.Sky.GREY, .9f), "起霧" to LogoLook(LogoLook.Sky.FOG, 1f), "黃昏" to LogoLook(LogoLook.Sky.DUSK, .56f), "夜晚" to LogoLook(LogoLook.Sky.NIGHT, .56f))
            film("show-logo", content = { Column(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF5F8F6)), Arrangement.Center, Alignment.CenterHorizontally) {
                BrandLogo(list[at.intValue].second, Modifier.size(236.dp)); Spacer(Modifier.height(40.dp)); BrandName(androidx.compose.ui.graphics.Color(0xFF134D3A), false, Modifier.width(250.dp)); Spacer(Modifier.height(56.dp))
                androidx.compose.animation.AnimatedContent(list[at.intValue].first, label = "天氣") { AppText(it, fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp)) } } }) { for (n in list.indices) { at.intValue = n; run(1450) } } }
        if (wanted("show-ring")) film("show-ring", dark = true, content = { io.atmos.weather.alarm.AlarmFullScreen("07:30", "起床", true, false, {}, {}, "晴時多雲 21°") }) { run(3600) }
    }
}
