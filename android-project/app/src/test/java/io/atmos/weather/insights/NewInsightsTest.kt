package io.atmos.weather.insights

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.domain.model.*
import io.atmos.weather.presentation.home.HomeCardLayout
import io.atmos.weather.presentation.home.HomeInk
import io.atmos.weather.presentation.home.TodayNext
import io.atmos.weather.presentation.home.rememberTodayExtras
import io.atmos.weather.ui.ThinnAppTheme
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** 熱傷害指數, 跟昨天去年比 and 接下來 2 小時降雨: the logic, and the three home cards drawn. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rTW-w411dp-h891dp-mdpi", application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NewInsightsTest {
    private val now = Instant.parse("2026-07-15T05:00:00Z") // 13:00 in Taipei

    private fun hot(t: Double = 34.0, rh: Int = 65, uv: Double = 9.0) = WeatherSnapshot(WeatherCity("t", "臺南", GeoPoint(23.0, 120.2)), now, now, "test",
        t, t + 4, rh, 8.0, null, WeatherCondition.CLEAR, true, null, null,
        (0..14).map { i -> HourlyWeather(now.plusSeconds(i * 3600L), t - i * .4, 10, (uv - i).coerceAtLeast(0.0), humidityPct = rh, windKmh = 8.0, weatherCode = 0) },
        currentUv = uv, timeZoneId = "Asia/Taipei")

    @Test fun heatStressFollowsTheScaleAndTheWeather() {
        assertEquals(13.7, HeatStress.wetBulb(20.0, 50.0), .2) // Stull's own check value
        assertEquals(HeatStress.Level.LOW, HeatStress.level(26.9)); assertEquals(HeatStress.Level.CAUTION, HeatStress.level(27.0))
        assertEquals(HeatStress.Level.WARNING, HeatStress.level(31.0)); assertEquals(HeatStress.Level.DANGER, HeatStress.level(33.0))
        val sunny = HeatStress.wbgt(34.0, 65.0, 8.0, 9.0)!!; val shade = HeatStress.wbgt(34.0, 65.0, 8.0, null)!!
        val breezy = HeatStress.wbgt(34.0, 65.0, 30.0, 9.0)!!; val dry = HeatStress.wbgt(34.0, 35.0, 8.0, 9.0)!!
        assertTrue(sunny > shade); assertTrue(breezy < sunny); assertTrue(dry < sunny)
        assertTrue("a hot humid sunny noon is at least 警戒: $sunny", sunny >= 31.0)
        assertTrue("a mild night is low", HeatStress.level(HeatStress.wbgt(22.0, 70.0, 5.0, null)!!) == HeatStress.Level.LOW)
        assertNull(HeatStress.wbgt(null, 50.0, 5.0, 1.0))
        assertTrue(LifeIndex.build(hot(), now).any { it.title == "熱傷害" && it.level == LifeIndex.Level.POOR })
    }

    @Test fun comparisonsReadPlainlyAndParseTheModel() {
        assertEquals("比昨天這時候冷 5°", WeatherCompare.phrase(-5.2, "昨天這時候"))
        assertEquals("比昨天這時候暖 2°", WeatherCompare.phrase(2.4, "昨天這時候"))
        assertEquals("跟昨天這時候差不多", WeatherCompare.phrase(.6, "昨天這時候"))
        val raw = """{"hourly":{"time":["2026-07-14T13:00","2026-07-15T13:00"],"temperature_2m":[29.0,33.5]},
            "daily":{"time":["2026-07-14","2026-07-15"],"temperature_2m_max":[31.0,34.2],"temperature_2m_min":[25.0,26.1]}}"""
        val r = WeatherCompare.parseForecast(raw, LocalDateTime.of(2026, 7, 15, 13, 20))
        assertEquals(4.5, r.vsYesterdayNow!!, 1e-9); assertEquals(3.2, r.vsYesterdayHigh!!, 1e-9)
        assertEquals("比昨天這時候暖 5°", WeatherCompare.headline(r))
        assertEquals("今天最高比昨天低 3°", WeatherCompare.headline(r.copy(nowC = null, highTodayC = 28.0)))
        assertEquals(30.5, WeatherCompare.parseArchiveHigh("""{"daily":{"time":["2025-07-15"],"temperature_2m_max":[30.5]}}""")!!, 1e-9)
    }

    private fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> RainSoon.Slot(now.plusSeconds(i * 900L), v, null) }

    @Test fun theNextTwoHoursSayWhenHowLongAndHowHard() {
        assertEquals("接下來兩小時不會下雨", RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now)!!.sentence())
        assertEquals("約 30 分鐘後開始下小雨，持續約 45 分鐘", RainSoon.outlook(slots(0.0, 0.0, .5, .6, .4, 0.0, 0.0, 0.0, 0.0), now)!!.sentence())
        assertEquals("正在下明顯的雨，約 30 分鐘後停", RainSoon.outlook(slots(1.5, 1.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now)!!.sentence())
        assertEquals("正在下大雨，接下來兩小時都會持續", RainSoon.outlook(slots(4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0), now)!!.sentence())
        assertNull(RainSoon.outlook(slots(0.0, 0.0), now))
    }

    @Test fun newCardsJoinBesideTheirNeighboursNotAtTheBottom() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("thinn_settings", 0)
        p.edit().putString("home_card_order_v19", """["radar","outing","forecast","daily","details","commute","key"]""").commit()
        val order = HomeCardLayout.order(RuntimeEnvironment.getApplication())
        assertEquals(listOf("radar", "outing", "forecast", "daily", "details", "commute", "key"), order)
    }

    @Test fun theThreeCardsDraw() {
        val c = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val a = c.get()
        // Real motion: these cards have no endless animations, and their bars rise once.
        val view = ComposeView(a)
        val cmp = WeatherCompare.Result(33.5, 29.0, 34.2, 31.0, 32.1, 26.1, 25.0)
        view.setContent {
            ThinnAppTheme {
                Column(Modifier.fillMaxSize().background(Color(0xFF3C6E9E)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 接下來 in 今日概況 with rain due, a hot day and the comparison folded in…
                    val wet = rememberTodayExtras(hot(), slots(0.0, 0.0, .5, 1.6, 4.2, 1.0, .2, 0.0, 0.0), cmp)
                    TodayNext(hot(), wet, HomeInk.primary, HomeInk.secondary) {}
                    // …and a dry, mild evening: nothing extra but the comparison.
                    val dry = rememberTodayExtras(hot(22.0, 60, 0.0), slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), cmp)
                    TodayNext(hot(22.0, 60, 0.0), dry, HomeInk.primary, HomeInk.secondary) {}
                }
            }
        }
        val w = 411; val h = 1300
        val parent = FrameLayout(a).apply { addView(view, ViewGroup.LayoutParams(w, h)) }; a.setContentView(parent)
        repeat(8) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            parent.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); parent.layout(0, 0, w, h)
        }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { parent.draw(Canvas(it)) }
        File("build/card-renders").mkdirs()
        File("build/card-renders/home-insights.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        c.pause().stop().destroy()
    }
}
