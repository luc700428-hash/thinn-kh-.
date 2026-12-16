package io.atmos.weather.santa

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
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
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
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w380dp-h820dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class SantaTrackerTest {
    private val taipei = ZoneId.of("Asia/Taipei")
    private fun tp(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, taipei).toInstant()

    @Test fun appearsAtMidnightOnTheTwentyFourthAndLeavesAfterHeIsHome() {
        assertFalse(SantaRoute.visible(tp(23, 23, 59), taipei))
        assertTrue(SantaRoute.visible(tp(24, 0, 0), taipei))
        assertEquals(SantaRoute.Phase.PREPARING, SantaRoute.fix(tp(24, 16, 59), taipei).phase)
        // 17:00 in Taiwan: the sleigh leaves.
        assertEquals(SantaRoute.Phase.FLYING, SantaRoute.fix(tp(24, 17, 1), taipei).phase)
        assertEquals(SantaRoute.Phase.HOME, SantaRoute.fix(tp(25, 20, 45), taipei).phase)
        assertTrue(SantaRoute.visible(tp(25, 20, 59), taipei))
        assertFalse(SantaRoute.visible(tp(25, 21, 0), taipei))
        assertFalse(SantaRoute.visible(tp(26, 9, 0), taipei))
        // Elsewhere the card still appears at that place's own midnight.
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertTrue(SantaRoute.visible(ZonedDateTime.of(2026, 12, 24, 0, 0, 0, 0, tokyo).toInstant(), tokyo))
    }

    @Test fun everyStopIsReachedJustAfterItsOwnMidnightInOrder() {
        val arrivals = SantaRoute.arrivals(2026)
        assertEquals(SantaRoute.stops.size, arrivals.size)
        arrivals.zipWithNext().forEach { (a, b) -> assertFalse(b.isBefore(a)) }
        SantaRoute.stops.forEachIndexed { i, s ->
            val local = arrivals[i].atOffset(java.time.ZoneOffset.ofTotalSeconds(s.offsetMin * 60))
            assertEquals(s.name, 25, local.dayOfMonth)
            assertEquals(s.name, 0, local.hour)
        }
        // 嘉義 hears the bells a little after midnight.
        val (eta, stop) = SantaRoute.arrivalFor(23.48, 120.45, taipei, 2026)
        assertEquals("嘉義", stop)
        assertTrue(eta.atZone(taipei).let { it.dayOfMonth == 25 && it.hour == 0 })
    }

    @Test fun theSleighMovesForwardAndGiftsOnlyGrow() {
        var lastGifts = -1L; var lastKm = -1.0
        var t = tp(24, 17, 0)
        while (t.isBefore(tp(25, 20, 30))) {
            val f = SantaRoute.fix(t, taipei)
            assertTrue(f.gifts >= lastGifts); assertTrue(f.distanceKm >= lastKm - 1e-6)
            assertTrue(f.lat in -90.0..90.0 && f.lon in -180.0..180.0)
            lastGifts = f.gifts; lastKm = f.distanceKm
            t = t.plusSeconds(97)
        }
        assertEquals(SantaRoute.TOTAL_GIFTS, SantaRoute.fix(tp(25, 20, 40), taipei).gifts)
    }

    @Test fun closeUpMapNamesThePlaces() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        val view = ComposeView(a)
        val now = tp(25, 0, 12)
        view.setContent { ThinnAppTheme { SantaGlobe(androidx.compose.ui.Modifier.padding(0.dp), now, SantaRoute.fix(now, taipei), 23.8, 120.9, 23.48 to 120.45, 8f, 20f, 150f) } }
        val w = 380; val h = 380
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(2) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/santa").mkdirs()
        File("build/santa/closeup.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        c.pause().stop().destroy()
    }

    @Test fun pageRendersBeforeDuringAndAfterTheFlight() {
        val out = File("build/santa").apply { mkdirs() }
        // The home card at three moments of the day.
        for ((name, now) in listOf("banner-prep" to tp(24, 9, 0), "banner-fly" to tp(24, 23, 40), "banner-home" to tp(25, 20, 50))) {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
            io.atmos.weather.stillAnimations(a)
            val view = ComposeView(a)
            view.setContent { ThinnAppTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(16.dp)) { HomeSantaBanner(null, now, taipei) {} } } }
            val w = 380; val h = 140
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(3) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            c.pause().stop().destroy()
        }
        val moments = listOf("prep" to tp(24, 11, 20), "japan" to tp(24, 23, 12), "taiwan" to tp(25, 0, 12),
            "europe" to tp(25, 7, 30), "home" to tp(25, 20, 45))
        for ((name, now) in moments) {
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
            io.atmos.weather.stillAnimations(a)
            val view = ComposeView(a)
            view.setContent { ThinnAppTheme { SantaTrackerContent(now, 23.48 to 120.45, "嘉義市", taipei) {} } }
            val w = 380; val h = 1800
            val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(4) {
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
            File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            c.pause().stop().destroy()
        }
        assertTrue(File(out, "taiwan.png").length() > 0)
    }
}
