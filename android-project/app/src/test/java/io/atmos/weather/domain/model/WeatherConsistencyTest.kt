package io.atmos.weather.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The 24-hour forecast starts from what the page shows now and leaves it smoothly. */
class WeatherConsistencyTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val now = Instant.parse("2026-12-15T08:40:00Z") // 16:40 in Taipei
    private fun hour(h: Int, t: Double, code: Int) = HourlyWeather(Instant.parse("2026-12-15T00:00:00Z").plusSeconds(h * 3600L), t, 10, 1.0, weatherCode = code, feelsLikeC = t + 1)
    private val snapshot = WeatherSnapshot(WeatherCity("t", "臺南", GeoPoint(23.0, 120.2)), now, now, "cwa-observation+open-meteo", 21.0, 21.5, 70, 10.0, null,
        WeatherCondition.CLEAR, true, null, null, (0..30).map { hour(it, 24.0 - it * .1, 61) }, maxTempC = 20.5, minTempC = 17.0, weatherCode = 0,
        timeZoneId = "Asia/Taipei", daily = listOf(DailyWeather(LocalDate.of(2026, 12, 15), 20.5, 17.0, 30, 61)))

    @Test fun nowInTheForecastIsWhatThePageShows() {
        val w = WeatherConsistency.align(snapshot)
        val first = w.nextHours.first()
        assertEquals(now, first.at)
        assertEquals(21.0, first.temperatureC!!, 1e-9)
        assertEquals(21.5, first.feelsLikeC!!, 1e-9)
        assertEquals(0, first.weatherCode)
        // The model hour at 17:00 (20 minutes on) would repeat 「現在」 with other numbers.
        assertTrue(w.nextHours.none { it.at == Instant.parse("2026-12-15T09:00:00Z") })
    }

    @Test fun theCurveLeavesTheReadingSmoothlyAndRejoinsTheModel() {
        val w = WeatherConsistency.align(snapshot)
        val modelAt = { i: Int -> 24.0 - i * .1 }
        val h10 = w.hourly.first { it.at == Instant.parse("2026-12-15T10:00:00Z") } // 1h20 on: most of the error still applied
        assertTrue(kotlin.math.abs(h10.temperatureC!! - 21.0) < kotlin.math.abs(modelAt(10) - 21.0))
        val h16 = w.hourly.first { it.at == Instant.parse("2026-12-15T16:00:00Z") } // past six hours: the model as it is
        assertEquals(modelAt(16), h16.temperatureC!!, 1e-9)
    }

    @Test fun todaysRangeIncludesNowAndAligningTwiceChangesNothing() {
        val w = WeatherConsistency.align(snapshot)
        assertEquals(21.0, w.maxTempC!!, 1e-9)
        assertEquals(21.0, w.daily.first().highC!!, 1e-9)
        assertEquals(w, WeatherConsistency.align(w))
    }
}
