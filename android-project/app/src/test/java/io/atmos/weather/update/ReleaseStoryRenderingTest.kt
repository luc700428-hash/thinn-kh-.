package io.atmos.weather.update

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import io.atmos.weather.next.NextOtaState
import io.atmos.weather.ui.IOS27AppearanceMode
import io.atmos.weather.ui.ThinnAppTheme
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
import java.io.File
import java.time.Duration

/** What this version brought, in picture cards (build/update-center/story-*.png). A class of its own: Compose keeps one dispatcher per process. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w360dp-h800dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class ReleaseStoryRenderingTest {
    /** Every picture of the story is there and drawn, and the cards fit a phone and a tablet, light and dark. */
    @Test fun theStoryOfThisVersionHasItsPictures() {
        val ctx = RuntimeEnvironment.getApplication(); val story = ReleaseStory.of("26.1.007")!!
        for (p in story.cards.flatMap { it.parts }.mapNotNull { it.picture }) ctx.assets.open("story/$p.webp").use { val b = android.graphics.BitmapFactory.decodeStream(it); assertTrue(p, b != null && b.width == 1200 && b.height == 660) }
        assertTrue("the owner's order: movement and looks first", story.cards.map { it.title } == listOf("動效與外觀", "天氣", "追蹤聖誕老人", "立體冒險", "更貼近在地語言", "更細膩的修正"))
        assertTrue(ReleaseStory.of("26.2.000") == null)
        val out = File("build/update-center").apply { mkdirs() }
        for ((name, w, mode) in listOf(Triple("story-dark", 360, "dark"), Triple("story-light", 360, "light"), Triple("story-tablet", 800, "dark"))) {
            IOS27AppearanceMode.update(ctx, mode)
            io.atmos.weather.steadyFrames(); val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get(); io.atmos.weather.stillAnimations(a)
            a.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", true).commit()
            val view = ComposeView(a); view.setContent { ThinnAppTheme { UpdateCenterContent(NextOtaState.UpToDate, "26.1.007", null, 1L, true, {}, {}, {}, {}, {}, false, emptyList(), "6c8fb3c0ab", {}) } }
            val h = 4600; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(8) {
                Thread.sleep(120); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // The first picture of the page (the green logo picture) is really painted, not an empty frame.
            if (name == "story-dark") assertTrue((640 until 860 step 4).any { y -> val p = bmp.getPixel(60, y); android.graphics.Color.green(p) > android.graphics.Color.red(p) + 25 })
            c.pause().stop().destroy()
        }
        ctx.getSharedPreferences("thinn_settings", 0).edit().remove("reduce_motion").commit()
    }
}
