package io.atmos.weather.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import io.atmos.weather.domain.model.WeatherCondition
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
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The logo follows the weather, and looks like the artwork at every weather. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class BrandLogoTest {
    private val noon = Instant.parse("2026-12-22T04:00:00Z"); private val rise = Instant.parse("2026-12-21T22:33:00Z"); private val set = Instant.parse("2026-12-22T09:10:00Z")
    private fun look(c: WeatherCondition, code: Int? = null, day: Boolean = true, now: Instant = noon) = LogoLook.of(c, code, day, rise, set, now)

    @Test fun moreCloudCoversMoreOfTheSun() {
        val order = listOf(look(WeatherCondition.CLEAR, 0), look(WeatherCondition.PARTLY_CLOUDY, 1), look(WeatherCondition.PARTLY_CLOUDY, 2), look(WeatherCondition.CLOUDY), look(WeatherCondition.RAIN), look(WeatherCondition.FOG))
        for ((a, b) in order.zipWithNext()) assertTrue("$a $b", a.cover < b.cover)
        assertEquals(listOf(LogoLook.Sky.DAY, LogoLook.Sky.DAY, LogoLook.Sky.DAY, LogoLook.Sky.GREY, LogoLook.Sky.GREY, LogoLook.Sky.FOG), order.map { it.sky })
        assertEquals(LogoLook.brand, look(WeatherCondition.PARTLY_CLOUDY, 2))
        for (c in WeatherCondition.entries) for (d in listOf(true, false)) assertTrue(look(c, day = d).cover in 0f..1f)
    }
    @Test fun dawnDuskAndNightHaveTheirOwnSky() {
        assertEquals(LogoLook.Sky.DUSK, look(WeatherCondition.CLEAR, now = set.minus(20, ChronoUnit.MINUTES)).sky)
        assertEquals(LogoLook.Sky.DUSK, look(WeatherCondition.CLEAR, day = false, now = set.plus(20, ChronoUnit.MINUTES)).sky)
        assertEquals(LogoLook.Sky.DUSK, look(WeatherCondition.PARTLY_CLOUDY, now = rise.plus(20, ChronoUnit.MINUTES)).sky)
        // No colours in an overcast sky.
        assertEquals(LogoLook.Sky.GREY, look(WeatherCondition.RAIN, now = set.minus(20, ChronoUnit.MINUTES)).sky)
        assertEquals(LogoLook.Sky.NIGHT, look(WeatherCondition.CLEAR, day = false, now = set.plus(3, ChronoUnit.HOURS)).sky)
        assertEquals(LogoLook.Sky.NIGHT, look(WeatherCondition.RAIN, day = false, now = set.plus(3, ChronoUnit.HOURS)).sky)
        assertEquals(LogoLook.brand, LogoLook.of(null))
        assertEquals(LogoLook.Sky.DAY, LogoLook.of(WeatherCondition.CLEAR, 0, true, null, null, noon).sky)
    }
    @Test fun theGlassCoversTheShareItSays() {
        assertEquals(0f, LogoLook.edgeFor(.5f), .001f); assertTrue(LogoLook.edgeFor(1f) > 1f)
        for (s in listOf(.08f, .22f, .56f, .87f, .92f)) { val h = LogoLook.edgeFor(s); var n = 0; var under = 0
            for (x in -100..100) for (y in -100..100) if (x * x + y * y <= 10_000) { n++; if (y / 100f < h) under++ }
            assertEquals(s, under / n.toFloat(), .01f) }
    }
    @Test fun drawnLikeTheArtwork() {
        val c = RuntimeEnvironment.getApplication(); c.getSharedPreferences("thinn_settings", 0).edit().putBoolean("reduce_motion", true).commit()
        val out = File("build/brand").apply { mkdirs() }
        // The covers of the six drawings in branding/.
        val looks = listOf("icon-clear" to LogoLook(LogoLook.Sky.DAY, .078f), "icon" to LogoLook(LogoLook.Sky.DAY, .5566f), "icon-overcast" to LogoLook(LogoLook.Sky.GREY, .876f), "icon-fog" to LogoLook(LogoLook.Sky.FOG, 1f), "icon-dusk" to LogoLook(LogoLook.Sky.DUSK, .651f), "icon-night" to LogoLook(LogoLook.Sky.NIGHT, .4565f))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = controller.get(); val view = ComposeView(a)
        try {
            view.setContent { ThinnAppTheme { Column(Modifier.background(Color.White)) {
                Row { looks.forEach { BrandLogo(it.second, Modifier.size(256.dp)) } }
                Row(Modifier.padding(8.dp)) { BrandName(Color(0xFF134D3A), false, Modifier.width(400.dp)); Spacer(Modifier.width(20.dp)); Box(Modifier.background(Color(0xFF161C1A)).padding(10.dp)) { BrandName(Color(0xFFF2F6F3), true, Modifier.width(400.dp)) } }
                Row(Modifier.padding(8.dp)) { looks.forEach { Column(Modifier.padding(end = 20.dp)) { BrandLogo(it.second, Modifier.size(36.dp)); Spacer(Modifier.height(6.dp)); BrandName(Color(0xFF23312F), false, Modifier.width(64.dp)) } } }
            } } }
            val w = 1536; val h = 480; val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
            repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)); parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h) }
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); parent.draw(Canvas(b)); File(out, "logo.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // Clear sky top right, glass bottom left, and a different picture for every weather.
            val seen = looks.indices.map { b.getPixel(it * 256 + 128, 128) }.toSet(); assertEquals(6, seen.size)
            assertNotEquals(b.getPixel(256 + 200, 40), b.getPixel(256 + 40, 200))
        } finally { view.disposeComposition(); controller.pause().stop().destroy() }
    }
}
