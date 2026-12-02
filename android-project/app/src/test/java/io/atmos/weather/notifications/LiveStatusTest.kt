package io.atmos.weather.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class LiveStatusTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private val now = 1_780_000_000_000L

    @Test fun aWarningInEffectFillsItsBarAndCountsTheOthers() {
        val h = 3600_000L
        val s = LiveStatus.warningStatus(listOf(Triple("豪雨特報", now - h, now + 3 * h), Triple("陸上強風特報", now - h, now + h)), "北投區", now, zone)!!
        assertEquals("豪雨", s.chip)
        assertEquals(240, s.segments.sumOf { it.first }); assertEquals(60, s.progress)
        assertTrue(s.text.contains("另有 1 則"))
        assertEquals(SurfacePreferences.Group.WARNINGS, s.group)
        // Only announced, not yet in effect: no status.
        assertNull(LiveStatus.warningStatus(listOf(Triple("豪雨特報", now + h, now + 3 * h)), "", now, zone))
    }

    @Test fun rainSoonShowsTheNextHoursAndDryDaysShowNothing() {
        val h = 3600_000L
        val wet = LiveStatus.rainStatus((0 until 6).map { now + it * h to listOf(10, 30, 70, 90, 50, 20)[it] }, "北投區", now, zone)!!
        assertEquals("雨 90%", wet.chip); assertEquals(6, wet.segments.size); assertEquals(listOf(120), wet.points)
        assertNull(LiveStatus.rainStatus((0 until 6).map { now + it * h to 20 }, "", now, zone))
        // Rain only later in the day is not followed yet.
        assertNull(LiveStatus.rainStatus((0 until 6).map { now + it * h to if (it == 5) 90 else 10 }, "", now, zone))
    }
}

class RidingFeelTest {
    @Test fun windAtRidingSpeedFeelsColderAndNeverWarmerThanStandingStill() {
        val m = io.atmos.weather.transit.DrivingMode
        // Winter morning, 8 °C at 60 km/h: wind chill, a few degrees colder.
        val winter = m.ridingFeel(8.0, 80, 0.0, 60)
        assertTrue("winter $winter", winter in 1.0..5.0)
        // A humid 26 °C at 60 km/h feels clearly cooler than at a stop.
        val stop = m.ridingFeel(26.0, 75, 0.0, 0); val ride = m.ridingFeel(26.0, 75, 0.0, 60)
        assertTrue("stop $stop ride $ride", ride < stop - 5)
        // Faster is never warmer.
        assertTrue(m.ridingFeel(15.0, 60, 2.0, 100) <= m.ridingFeel(15.0, 60, 2.0, 40))
    }
}
