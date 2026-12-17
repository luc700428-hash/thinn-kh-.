package io.atmos.weather.support

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.assertEquals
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

/** The Google Play sponsorship page: six ways to support, Play as the payer, nothing unlocked. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SponsorPageRenderingTest {
    private fun nodes(view: View): List<SemanticsNode> {
        fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
        if (view is RootForTest) return walk(view.semanticsOwner.unmergedRootSemanticsNode)
        return if (view is ViewGroup) (0 until view.childCount).flatMap { nodes(view.getChildAt(it)) } else emptyList()
    }

    @Test fun tiersMatchTheEarlierPlansAndPlayIds() {
        assertEquals(listOf(100, 200, 299, 500, 1000, 2000), Sponsor.tiers.map { it.amount })
        assertEquals(1, Sponsor.tiers.count { it.monthly })
        assertTrue(Sponsor.tiers.all { it.productId.matches(Regex("[a-z0-9_]+")) })
        assertEquals("NT$299／月", Sponsor.price(Sponsor.tiers.first { it.monthly }))
        // Play writes Taiwan dollars as "$100.00"; the page says NT$100.
        assertEquals("NT$100", Sponsor.tidy(100_000_000, "TWD", "$100.00"))
        assertEquals("NT$2,000", Sponsor.tidy(2_000_000_000, "TWD", "$2,000.00"))
        assertEquals("HK$38.50", Sponsor.tidy(38_500_000, "HKD", "HK$38.50"))
        assertEquals("US$3.99", Sponsor.tidy(3_990_000, "USD", "US$3.99"))
    }

    @Test fun pageRendersWithoutPlay() = render(1f, "sponsor.png")

    /** The biggest system font: the cards grow and nothing is cut off. */
    @Test fun pageRendersWithBigFont() = render(1.6f, "sponsor-bigfont.png")

    private fun render(scale: Float, name: String) {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        io.atmos.weather.stillAnimations(a)
        // Still frames: the breathing buddy and card entrances otherwise keep the looper busy, and on
        // the CI runner that ran the test JVM out of memory.
        a.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", true).commit()
        val view = ComposeView(a)
        view.setContent { ThinnAppTheme {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, scale)) { SponsorPage {} }
        } }
        val w = 822; val h = 2600
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(4) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/life-pages").apply { mkdirs() }.let { File(it, name).outputStream().use { s -> bmp.compress(Bitmap.CompressFormat.PNG, 100, s) } }
        val text = nodes(parent).flatMap { n -> (if (n.config.contains(SemanticsProperties.Text)) n.config[SemanticsProperties.Text].map { it.text } else emptyList()) +
            (if (n.config.contains(SemanticsProperties.ContentDescription)) n.config[SemanticsProperties.ContentDescription] else emptyList()) }.joinToString("|")
        bmp.recycle(); view.disposeComposition()
        a.getSharedPreferences("thinn_settings", 0).edit().remove("reduce_motion").commit()
        c.pause().stop().destroy()
        assertTrue(text, text.contains("支持 thinn-khì") && text.contains("Google Play") && text.contains("定期餵食計畫") && !text.contains("綠界"))
    }
}
