package io.atmos.weather.santa

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Speed, height and position on the smallest phone, at the fastest and the farthest he gets (build/santa/instruments.png). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w320dp-h640dp-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SantaInstrumentsTest {
    @Test fun theFiguresFit() {
        val zone = ZoneId.of("Asia/Taipei"); val from = SantaRoute.takeoff(2026); val to = SantaRoute.landing(2026)
        val all = (0..4000).map { from.plusMillis(Duration.between(from, to).toMillis() * it / 4000) }
        val fast = all.maxBy { SantaRoute.fix(it, zone).let { f -> if (f.delivering) 0.0 else f.speedKmh.toDouble() } }; val west = all.minBy { SantaRoute.fix(it, zone).lon }; val roof = all.first { SantaRoute.fix(it, zone).delivering }
        println("fastest ${SantaRoute.fix(fast, zone).speedKmh} km/h")
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get(); io.atmos.weather.stillAnimations(a)
        val view = ComposeView(a); view.setContent { ThinnAppTheme { Column(Modifier.padding(26.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { for (t in listOf(fast, west, roof, from.minusSeconds(600))) Instruments(Modifier, zone) { t } } } }
        val w = 640; val h = 960; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)); setBackgroundColor(0xFF10204A.toInt()) }; a.setContentView(parent)
        repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(40)); parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h) }
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }; val f = File("build/santa/instruments.png").apply { parentFile?.mkdirs() }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }; assertTrue(f.length() > 5_000); c.pause().stop().destroy()
    }
}
