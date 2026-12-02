package io.atmos.weather.satellite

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

/** The redesigned 衛星雲圖: full-bleed map, floating top bar with channels, side zoom, timeline card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SatelliteViewerRenderingTest {
    private fun nodes(view: View): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
        if (view is RootForTest) return walk(view.semanticsOwner.unmergedRootSemanticsNode)
        return if (view is ViewGroup) (0 until view.childCount).flatMap { nodes(view.getChildAt(it)) } else emptyList()
    }

    private fun render(name: String, content: @androidx.compose.runtime.Composable () -> Unit): String {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        val view = ComposeView(a)
        view.setContent { ThinnAppTheme { content() } }
        val w = 822; val h = 1782
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(12) {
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

    @Test fun radarUsesTheSameMapDesign() {
        val text = render("radar") { io.atmos.weather.radar.NativeRadarViewer(25.03, 121.56, onClose = {}) {
            io.atmos.weather.ui.MapPills(listOf("降雨雷達", "衛星雲圖"), 0, {}) } }
        assertTrue(text, text.contains("降雨雷達") && text.contains("臺灣高解析") && text.contains("全球雷達") && text.contains("重新讀取") && text.contains("圖層") && text.contains("放大"))
    }

    @Test fun controlsFloatOverTheFullMap() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        val view = ComposeView(a)
        view.setContent { ThinnAppTheme { SatelliteViewer(25.03, 121.56, onClose = {}) } }
        val w = 822; val h = 1782
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(12) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/life-pages").apply { mkdirs() }.let { File(it, "satellite.png").outputStream().use { s -> bmp.compress(Bitmap.CompressFormat.PNG, 100, s) } }
        val text = nodes(parent).flatMap { n -> (if (n.config.contains(SemanticsProperties.Text)) n.config[SemanticsProperties.Text].map { it.text } else emptyList()) +
            (if (n.config.contains(SemanticsProperties.ContentDescription)) n.config[SemanticsProperties.ContentDescription] else emptyList()) }.joinToString("|")
        assertTrue(text, text.contains("衛星雲圖") && text.contains("紅外線") && text.contains("可見光") && text.contains("圖層") && text.contains("現在") && text.contains("放大"))
        c.pause().stop().destroy()
    }
}
