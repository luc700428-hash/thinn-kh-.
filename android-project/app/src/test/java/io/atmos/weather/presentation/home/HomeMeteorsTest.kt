package io.atmos.weather.presentation.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class HomeMeteorsTest {
    @Test fun meteorsOnlyOnShowerNights() {
        assertEquals("GEM", HomeMeteors.tonight(LocalDate.of(2026, 12, 14))?.shower?.id)
        assertEquals("GEM", HomeMeteors.tonight(LocalDate.of(2026, 12, 15))?.shower?.id)
        assertEquals("PER", HomeMeteors.tonight(LocalDate.of(2026, 8, 12))?.shower?.id)
        assertEquals("QUA", HomeMeteors.tonight(LocalDate.of(2027, 1, 3))?.shower?.id)
        // Weak showers (a few an hour) and ordinary nights keep the home sky calm.
        assertNull(HomeMeteors.tonight(LocalDate.of(2026, 12, 1)))
        assertNull(HomeMeteors.tonight(LocalDate.of(2026, 11, 12)))
        assertNull(HomeMeteors.tonight(LocalDate.of(2026, 3, 1)))
    }

    @Test fun busyNightsShowMoreButNeverTooMany() {
        val r = Random(1)
        val busy = (0 until 50).map { HomeMeteors.gapMs(150.0, r) }
        val quiet = (0 until 50).map { HomeMeteors.gapMs(12.0, r) }
        assertTrue(busy.average() < quiet.average())
        assertTrue((busy + quiet).all { it >= 2500 })
    }
}
