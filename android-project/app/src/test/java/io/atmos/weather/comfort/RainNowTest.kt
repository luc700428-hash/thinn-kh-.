package io.atmos.weather.comfort

import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherDescriptions
import io.atmos.weather.domain.model.WeatherSnapshot
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** r120: rain gauges correct the 15-minute forecast, and every screen reads the same answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RainNowTest {
    private val now = Instant.parse("2026-12-19T03:15:00Z")
    private val obsTime = "2026-12-19T11:10:00+08:00"
    private fun slots(vararg mm: Double) = mm.mapIndexed { i, v -> RainSoon.Slot(now.plusSeconds(i * 900L), v, null) }
    private fun station(id: String, lat: Double, lon: Double, past10: String) = """
        {"StationName":"$id","StationId":"$id","ObsTime":{"DateTime":"$obsTime"},
         "GeoInfo":{"Coordinates":[{"CoordinateName":"TWD67","StationLatitude":0,"StationLongitude":0},
                                   {"CoordinateName":"WGS84","StationLatitude":$lat,"StationLongitude":$lon}]},
         "RainfallElement":{"Now":{"Precipitation":12.0},"Past10Min":{"Precipitation":$past10},"Past1hr":{"Precipitation":8.5}}}"""
    private fun file(vararg stations: String) = """{"cwaopendata":{"dataset":{"Station":[${stations.joinToString(",")}]}}}"""

    @Test fun parsesTheTenMinuteRainOfEachGauge() {
        val g = RainGauges.parse(file(station("A", 23.47, 120.30, "1.5"), station("B", 23.50, 120.33, "-998.00"),
            station("C", 23.52, 120.35, "-99")))
        assertEquals(listOf("A", "B"), g.map { it.id })
        assertEquals(1.5, g[0].past10MinMm, 0.0)
        assertEquals("-998 is no rain", 0.0, g[1].past10MinMm, 0.0)
        assertEquals(Instant.parse("2026-12-19T03:10:00Z"), g[0].at)
        assertTrue(RainGauges.parse("{}").isEmpty())
    }

    @Test fun theNearestFreshGaugeDecides() {
        val g = RainGauges.parse(file(station("near", 23.471, 120.301, "2.0"), station("far", 23.60, 120.50, "0.0")))
        val o = RainGauges.observe(g, 23.47, 120.30, now)!!
        assertTrue(o.raining); assertEquals("near", o.station); assertEquals(12.0, o.mmPerHour, 1e-9)
        assertNull("nothing within 6 km", RainGauges.observe(g, 24.2, 120.9, now))
        assertNull("too old", RainGauges.observe(g, 23.47, 120.30, now.plusSeconds(3600)))
        val dry = RainGauges.parse(file(station("d", 23.471, 120.301, "0.0")))
        assertFalse(RainGauges.observe(dry, 23.47, 120.30, now)!!.raining)
    }

    @Test fun measuredRainTurnsTheCountdownIntoRainNow() {
        val forecast = RainSoon.outlook(slots(0.0, 0.4, 0.5, 0.4, 0.0, 0.0, 0.0, 0.0, 0.0), now)!!
        assertEquals(15, forecast.startsInMin)
        val wet = RainGauges.Observed(true, 6.0, "三興", 1.2, now)
        val o = RainSoon.blend(forecast, wet, now)!!
        assertTrue(o.rainingNow); assertNull(o.startsInMin)
        assertEquals(60, o.stopsInMin)                    // where the forecast's rainy stretch ends
        assertEquals(1.5, o.slots.first().mm, 1e-9)       // the chart's "now" shows what fell
        assertEquals("正在下明顯的雨，約 60 分鐘後停", o.sentence())
        val notice = io.atmos.weather.alerts.LiveNotices.rain(o, now, now)!!
        assertEquals("正在下雨", io.atmos.weather.alerts.LiveNotices.headline(notice, now))
        assertTrue(notice.measured)
    }

    @Test fun rainTheForecastNeverExpectedSaysItCannotTellWhenItStops() {
        val forecast = RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now)!!
        val o = RainSoon.blend(forecast, RainGauges.Observed(true, 3.0, "x", 2.0, now), now)!!
        assertTrue(o.rainingNow && o.stopUnknown)
        assertEquals("正在下小雨，預報還看不出什麼時候停", o.sentence())
        assertEquals("小雨，預報還看不出什麼時候停", io.atmos.weather.alerts.LiveNotices.rain(o, now, now)!!.sentence)
    }

    @Test fun aDryGaugeNeverCancelsForecastRain() {
        val forecast = RainSoon.outlook(slots(0.5, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now)!!
        val o = RainSoon.blend(forecast, RainGauges.Observed(false, 0.0, "x", 2.0, now), now)!!
        assertTrue(o.rainingNow)
        assertSame(forecast, RainSoon.blend(forecast, null, now))
    }

    @Test fun theSkyShowsTheRainTooButNeverOverAWetOrFrozenSky() {
        val w = WeatherSnapshot(WeatherCity("gps", "台灣 · 嘉義縣 · 三興村", GeoPoint(23.47, 120.30)), now, now, "cwa", 22.0, 23.0, 90, 10.0, 1008.0,
            WeatherCondition.CLOUDY, true, null, null, emptyList(), observationDescription = "陰")
        val raining = RainSoon.blend(RainSoon.outlook(slots(0.0, 0.4, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now),
            RainGauges.Observed(true, 6.0, "x", 1.0, now), now)
        val shown = RainNow.applyTo(w, raining)
        assertEquals(WeatherCondition.RAIN, shown.condition)
        assertEquals("中雨", WeatherDescriptions.current(shown))
        assertEquals(22.0, shown.temperatureC, 0.0)
        assertSame("dry stays as it was", w, RainNow.applyTo(w, RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now)))
        val storm = w.copy(condition = WeatherCondition.THUNDERSTORM)
        assertSame(storm, RainNow.applyTo(storm, raining))
        val cold = w.copy(temperatureC = 1.0)
        assertSame(cold, RainNow.applyTo(cold, raining))
    }

    // ---- r121: rain bands moving this way (第一波、第二波…) ----
    private val home = 23.47 to 120.30
    /** A gauge [x] km east and [y] km north of home. */
    private fun at(x: Double, y: Double, mm: Double, time: Instant = now.minusSeconds(300)): RainGauges.Gauge {
        val lat = home.first + y / 110.57
        val lon = home.second + x / (111.32 * Math.cos(Math.toRadians(home.first)))
        return RainGauges.Gauge("g$x,$y", "g", lat, lon, time, mm)
    }
    /** Gauges every 5 km; rain at the columns [wetX] (km east of home). */
    private fun network(wetX: Set<Int>, time: Instant) = (-90..30 step 5).flatMap { x -> (-15..15 step 5).map { y ->
        at(x.toDouble(), y.toDouble(), if (x in wetX) 2.0 else 0.0, time) } }

    @Test fun twoBandsMovingEastAreTheFirstAndSecondWave() {
        val before = RainGauges.fieldOf(network(setOf(-30, -60), now.minusSeconds(300 + 900)))!!
        val current = network(setOf(-20, -50), now.minusSeconds(300))
        val nowAt = now.minusSeconds(300)
        val v = RainGauges.motion(before, current, nowAt, home.first, home.second)!!
        assertEquals(40.0, v[0], 0.01); assertEquals(0.0, v[1], 0.01)       // 10 km in 15 minutes, eastward
        val waves = RainGauges.approach(current, nowAt, v, home.first, home.second)
        assertEquals(2, waves.size)
        assertEquals(30, waves[0].minutes); assertEquals(1, waves[0].wave); assertEquals(40, waves[0].untilMinutes)
        assertEquals(75, waves[1].minutes); assertEquals(2, waves[1].wave)
        assertEquals("from the west", 270, waves[0].fromDeg)
        assertEquals(12.0, waves[0].mmPerHour, 1e-9)

        val o = RainSoon.blend(RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now), null, now, waves)!!
        assertTrue(o.waveLed); assertEquals(30, o.startsInMin); assertEquals(40, o.stopsInMin)
        assertEquals("第一波雨帶約 30 分鐘後到，下明顯的雨；第二波雨帶約 75 分鐘後到", o.sentence())
        val first = io.atmos.weather.alerts.LiveNotices.rain(o, now, now)!!
        assertEquals("即時降雨 · 第一波", first.title)
        assertEquals("30 分鐘後開始下雨", io.atmos.weather.alerts.LiveNotices.headline(first, now))
        val second = io.atmos.weather.alerts.LiveNotices.waves(o, now, now).single()
        assertEquals("即時降雨 · 第二波", second.title)
        assertEquals(now.plusSeconds(75 * 60), second.startsAt)
        assertTrue(second.approaching)
    }

    @Test fun oneBandIsNotNumberedAndRainStandingStillIsNotComing() {
        val nowAt = now.minusSeconds(300)
        val before = RainGauges.fieldOf(network(setOf(-30), nowAt.minusSeconds(900)))!!
        val current = network(setOf(-20), nowAt)
        val waves = RainGauges.approach(current, nowAt, RainGauges.motion(before, current, nowAt, home.first, home.second)!!, home.first, home.second)
        val o = RainSoon.blend(RainSoon.outlook(slots(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now), null, now, waves)!!
        assertEquals("雨帶正朝你這裡移動，約 30 分鐘後開始下明顯的雨", o.sentence())
        assertEquals("即時降雨", io.atmos.weather.alerts.LiveNotices.rain(o, now, now)!!.title)
        // The same rain in the same place a quarter hour later: not moving, so nothing is coming.
        val still = RainGauges.fieldOf(network(setOf(-20), nowAt.minusSeconds(900)))!!
        assertNull(RainGauges.motion(still, current, nowAt, home.first, home.second))
    }

    @Test fun whileItRainsHereTheNextBandIsTheSecondWave() {
        val wet = RainGauges.Observed(true, 6.0, "x", 1.0, now)
        val next = RainGauges.Approach(50, 12.0, 40.0, 270, wave = 1, untilMinutes = 60)
        val o = RainSoon.blend(RainSoon.outlook(slots(0.5, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), now), wet, now, listOf(next))!!
        assertTrue(o.rainingNow)
        assertEquals("正在下小雨，約 30 分鐘後停；第二波雨帶約 50 分鐘後到", o.sentence())
        assertEquals("正在下雨 · 第一波", io.atmos.weather.alerts.LiveNotices.rain(o, now, now)!!.title)
        assertEquals("即時降雨 · 第二波", io.atmos.weather.alerts.LiveNotices.waves(o, now, now).single().title)
    }

    @Test fun aBandNoticeSaysWhichWaveItIs() {
        val t = RainSoon.Alert(30, 12.0, null).bandText("第二波")
        assertEquals("雨來了 · 第二波", t.title)
        assertTrue(t.summary.startsWith("大約 30 分鐘後 雨帶會移到你這裡"))
        assertEquals("雨來了", RainSoon.Alert(4, 2.0, null).bandText(null).title)
    }
}
