package io.atmos.weather.support

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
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

/** The thank-you surprise, held at a few moments: confetti, fireworks for the big gifts, the calm end. */
@RunWith(RobolectricTestRunner::class)
// Small and single-frame: CI runs tests in a 768 MB heap, and a full-size render of every frame ran it out of memory.
@Config(sdk = [35], qualifiers = "zh-rTW-w360dp-h780dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SponsorCelebrationRenderingTest {
    @Test fun celebrationFrames() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        // Reduced motion stops the buddy's endless breathing: in Robolectric, endless animations at
        // CI's 768 MB heap run out of memory (as the sponsor page test did). The frame is held anyway.
        a.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", true).commit()
        val out = File("build/life-pages").apply { mkdirs() }
        for ((tierId, at) in listOf("big" to 2.0f)) {
            val tier = Sponsor.tiers.first { it.id == tierId }
            val view = ComposeView(a)
            view.setContent { ThinnAppTheme { SponsorCelebration(tier, frozenAt = at) {} } }
            val w = 360; val h = 780
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(3) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
            // Something is drawn over the page: not a blank frame.
            var colored = 0
            for (y in 0 until h step 20) for (x in 0 until w step 20) { val p = bmp.getPixel(x, y); if (((p shr 16) and 255) > 120 || ((p shr 8) and 255) > 120) colored++ }
            assertTrue("$tierId@$at blank", colored > 10)
            File(out, "sponsor-thanks-$tierId-${(at * 10).toInt()}.png").outputStream().use { s -> bmp.compress(Bitmap.CompressFormat.PNG, 100, s) }
            bmp.recycle(); view.disposeComposition()
        }
        a.getSharedPreferences("thinn_settings", 0).edit().remove("reduce_motion").commit()
        c.pause().stop().destroy()
    }
}
