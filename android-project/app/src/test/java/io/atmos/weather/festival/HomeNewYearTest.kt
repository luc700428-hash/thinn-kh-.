package io.atmos.weather.festival

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import io.atmos.weather.domain.model.*
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.set
import org.junit.After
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
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-xhdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@LooperMode(LooperMode.Mode.PAUSED)
class HomeNewYearTest {
    private fun at(y: Int, m: Int, d: Int, hh: Int, mm: Int, ss: Int) = LocalDateTime.of(y, m, d, hh, mm, ss).atZone(FestivalCalendar.zone).toInstant().toEpochMilli()
    private val midnight = at(2027, 1, 1, 0, 0, 0)

    @After fun back() = I18n.set(RuntimeEnvironment.getApplication(), I18n.Lang.ZH_TW)

    @Test fun itIsThereForTheLastDayAndAnHourLonger() {
        assertNull(NewYearEve.at(at(2026, 12, 30, 23, 59, 59))); assertNull(NewYearEve.at(at(2026, 7, 1, 12, 0, 0))); assertNull(NewYearEve.at(midnight + 28 * 3600_000L))
        val e = NewYearEve.at(at(2026, 12, 31, 0, 0, 0))!!
        assertEquals(midnight, e.target); assertEquals(2027, e.year); assertEquals(24 * 3600L, e.left(at(2026, 12, 31, 0, 0, 0)))
        // Never a second too early: one is left until the very moment.
        assertEquals(1L, e.left(midnight - 1)); assertFalse(e.over(midnight - 1)); assertEquals(0L, e.left(midnight)); assertTrue(e.over(midnight))
        assertEquals(2027, NewYearEve.at(midnight + 1000)!!.year); assertEquals(2028, NewYearEve.at(at(2027, 12, 31, 12, 0, 0))!!.year)
        // The lunar new year is not this one.
        assertNull(NewYearEve.at(FestivalCalendar.midnights(2027)[1].first - 1000))
    }

    @Test fun theWeatherIsThatOfTheVeryHourOrNothing() {
        val w = NewYearEve.weather(weather(midnight), midnight)!!; assertEquals(16, w.temp); assertEquals(20, w.rain)
        assertNull(NewYearEve.weather(weather(midnight - 5 * 3600_000), midnight)); assertNull(NewYearEve.weather(null, midnight))
    }

    /** Compared with JPL-based times (PyEphem 4, sun's upper edge, 34′ of refraction). */
    @Test fun theFirstSunriseIsTheRealOne() {
        val e = NewYearEve.at(midnight)!!; fun utc(s: String) = Instant.parse(s).toEpochMilli()
        for ((name, at, real) in listOf(Triple("台北", GeoPoint(25.04, 121.56), utc("2026-12-31T22:38:41Z")), Triple("台中", GeoPoint(24.15, 120.65), utc("2026-12-31T22:40:30Z")), Triple("高雄", GeoPoint(22.63, 120.30), utc("2026-12-31T22:38:50Z")),
            Triple("台東", GeoPoint(22.75, 121.15), utc("2026-12-31T22:35:40Z")), Triple("蘭嶼", GeoPoint(22.05, 121.55), utc("2026-12-31T22:32:41Z")), Triple("東京", GeoPoint(35.68, 139.77), utc("2026-12-31T21:50:32Z")),
            Triple("香港", GeoPoint(22.30, 114.17), utc("2026-12-31T23:02:42Z")), Triple("紐約", GeoPoint(40.71, -74.0), utc("2027-01-01T12:19:59Z")), Triple("倫敦", GeoPoint(51.5, -.12), utc("2027-01-01T08:06:05Z")))) {
            val got = NewYearEve.sunrise(WeatherCity("x", name, at), e); println("RISE $name ${got?.let { (it - real) / 1000 }} s"); assertNotNull(name, got); assertTrue("$name ${(got!! - real) / 1000} s", kotlin.math.abs(got - real) <= 20_000)
        }
        // Where the sun does not rise in January there is nothing to count down to.
        assertNull(NewYearEve.sunrise(WeatherCity("x", "Tromsø", GeoPoint(69.65, 18.96)), e))
    }

    @Test fun oneThingAfterTheOther() {
        val e = NewYearEve.at(midnight)!!; val rise = midnight + 397 * 60_000L; val p = NewYearEve.Phase.entries
        assertEquals(p[0], e.phase(midnight - 1, rise)); assertEquals(p[1], e.phase(midnight, rise)); assertEquals(p[1], e.phase(midnight + 179_000, rise)); assertEquals(p[2], e.phase(midnight + 180_000, rise)); assertEquals(p[2], e.phase(rise - 1, rise))
        assertEquals(p[3], e.phase(rise, rise)); assertEquals(p[3], e.phase(rise + 3599_000, rise)); assertEquals(p[4], e.phase(rise + 3600_000, rise)); assertEquals(p[1], e.phase(midnight + 3599_000, null)); assertEquals(p[4], e.phase(midnight + 3600_000, null))
        assertEquals(NewYearEve.NIGHT, NewYearEve.sky(-400f)); assertNotEquals(NewYearEve.NIGHT, NewYearEve.sky(-10f)); assertEquals(NewYearEve.sky(45f), NewYearEve.sky(60f))
    }

    @Test fun moreFireworksOnceTheYearHasBegun() {
        for (ms in 0L..60_000L step 777) { val a = NewYearEve.shells(ms, false); val b = NewYearEve.shells(ms, true); assertTrue(a.size in 1..6); assertTrue(b.size > a.size && b.size <= 16); (a + b).forEach { (sh, s) -> assertTrue(s >= 0 && s <= sh.end) } }
    }

    private fun weather(hour: Long) = WeatherSnapshot(WeatherCity("taipei", "台北市", GeoPoint(25.04, 121.56)), Instant.now(), Instant.now(), "t", 18.0, 17.0, 70, 8.0, 1015.0, WeatherCondition.CLOUDY, false, null, null,
        listOf(HourlyWeather(Instant.ofEpochMilli(hour), 16.2, 20, 0.0), HourlyWeather(Instant.ofEpochMilli(hour + 7 * 3600_000), 14.8, 10, 0.0, weatherCode = 1)))

    private fun nodes(view: View): List<SemanticsNode> { fun walk(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { walk(it) }
        if (view is RootForTest) return walk(view.semanticsOwner.rootSemanticsNode); return if (view is ViewGroup) (0 until view.childCount).flatMap { nodes(view.getChildAt(it)) } else emptyList() }

    @Test fun everyWordFitsInEveryLanguageAndMoment() {
        val app = RuntimeEnvironment.getApplication(); val times = listOf("day" to midnight - 13 * 3600_000 - 1_236_700, "last" to midnight - 299_000, "party" to midnight + 20_000, "sun" to midnight + 2 * 3600_000, "dawn" to midnight + 380 * 60_000, "morning" to midnight + 412 * 60_000)
        for (lang in I18n.Lang.entries.filter { it != I18n.Lang.SYSTEM }) for (wide in listOf(320, 412, 840)) for ((name, t) in times) {
            if (wide == 840 && lang != I18n.Lang.ZH_TW) continue
            I18n.set(app, lang); val w = wide * 2; val h = 420 * 2
            val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val view = ComposeView(c.get())
            try {
                view.setContent { Column(Modifier.fillMaxWidth().background(Color(0xFF26345C)).padding(horizontal = 16.dp, vertical = 12.dp)) { HomeNewYearCountdown(weather(midnight), true, t) } }
                val parent = FrameLayout(c.get()).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; c.get().setContentView(parent)
                repeat(6) { Thread.sleep(if (lang == I18n.Lang.ZH_TW) 60 else 5); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120)); parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h) }
                val all = nodes(parent); val card = all.first { it.config.getOrNull(SemanticsProperties.TestTag) == "home-new-year" }.boundsInRoot
                val words = all.filter { it.config.contains(SemanticsProperties.Text) }; assertTrue(words.isNotEmpty())
                words.forEach { n -> val b = n.boundsInRoot; assertTrue("$lang $wide $name ${n.config[SemanticsProperties.Text]} $b in $card", b.left >= card.left && b.right <= card.right && b.top >= card.top && b.bottom <= card.bottom)
                    val got = ArrayList<androidx.compose.ui.text.TextLayoutResult>(); n.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(got); got.forEach { r -> assertFalse("$lang $wide $name cut: ${r.layoutInput.text}", (0 until r.lineCount).any(r::isLineEllipsized)) } }
                assertTrue("$lang $wide $name height ${card.height / 2}", card.height / 2 < 420)
                if (lang == I18n.Lang.ZH_TW || lang == I18n.Lang.DE) { val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); parent.draw(Canvas(b)); File("build/new-year").apply { mkdirs() }.let { File(it, "$lang-$wide-$name.png").outputStream().use { s -> b.compress(Bitmap.CompressFormat.PNG, 100, s) } } }
            } finally { view.disposeComposition(); c.pause().stop().destroy() }
        }
    }
}
