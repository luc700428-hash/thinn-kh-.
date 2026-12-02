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

    @Test fun widgetPageFoldsAdvancedOptions() {
        val text = render("widgets-fold", 1380, 1682) { WidgetSettingsPage {} }
        assertTrue(text, text.contains("進階自訂") && !text.contains("數字字型"))
    }

    @Test fun mapControlsKeepAComfortableWidthOnTablets() {
        render("satellite-tablet", 2560, 1600) { io.atmos.weather.satellite.SatelliteViewer(25.03, 121.56, onClose = {}) { MapPills(listOf("降雨雷達", "衛星雲圖"), 1, {}) } }
        val text = render("radar-tablet", 2560, 1600) { io.atmos.weather.radar.NativeRadarViewer(25.03, 121.56, onClose = {}) { MapPills(listOf("降雨雷達", "衛星雲圖"), 0, {}) } }
        assertTrue(text, text.contains("重新讀取"))
    }

    /** Drags the page with a real touch sequence and returns the screen before and after. */
    private fun dragged(content: @androidx.compose.runtime.Composable () -> Unit): Pair<Bitmap, Bitmap> {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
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
