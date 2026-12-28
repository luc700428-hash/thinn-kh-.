package io.atmos.weather.sky

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import kotlin.math.acos

/** 26.1.016: 播放今晚 turns the sky with every picture of the display between two moments that are worked out in full. */
class SkyTurnedTest {
    private fun apart(a: DoubleArray, b: DoubleArray) = Math.toDegrees(acos((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]).coerceIn(-1.0, 1.0)))

    @Test fun tenMinutesOnEverythingStandsWhereItIsWorkedOutToStand() {
        for (hour in listOf(9, 13, 18)) {
            val at = Instant.parse("2026-12-26T00:00:00Z").plusSeconds(hour * 3600L); val sky = SkyMoment.of(at, 23.56, 120.47); val to = at.plusSeconds(600)
            val now = sky.turned(to); val exact = SkyMoment.of(to, 23.56, 120.47); val star = StarSky.vec(83.8, -5.4).map { it.toDouble() }.toDoubleArray()
            assertEquals("a star", 0.0, apart(now.horizon(star), exact.horizon(star)), .02)
            // The Moon goes its own way by a tenth of a degree meanwhile, the Sun by far less: a point or two of the screen.
            assertEquals("the Moon", 0.0, apart(now.moon, exact.moon), .15); assertEquals("the Sun", 0.0, apart(now.sun, exact.sun), .05); assertEquals("its height", exact.sunAlt, now.sunAlt, .05)
            // And it does move meanwhile: a hundred and fiftieth of the way round.
            assertTrue(apart(sky.horizon(star), now.horizon(star)) in 2.0..3.0)
        }
    }
}
