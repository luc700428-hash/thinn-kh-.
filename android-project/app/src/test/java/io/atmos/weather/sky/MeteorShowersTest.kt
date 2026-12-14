package io.atmos.weather.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MeteorShowersTest {
    private fun s(id: String) = MeteorShowers.all.first { it.id == id }

    @Test fun geminidsPeakMidDecember() {
        val d = LocalDate.of(2026, 12, 14)
        assertEquals(0, MeteorShowers.daysFromPeak(s("GEM"), d))
        assertTrue(MeteorShowers.active(d).any { it.id == "GEM" })
        assertEquals(150, MeteorShowers.hourlyRate(s("GEM"), 90.0, 0))
        assertEquals(0, MeteorShowers.hourlyRate(s("GEM"), -5.0, 0))
    }

    @Test fun quadrantidsCrossTheNewYear() {
        assertEquals(-5, MeteorShowers.daysFromPeak(s("QUA"), LocalDate.of(2026, 12, 29)))
        assertEquals(2, MeteorShowers.daysFromPeak(s("QUA"), LocalDate.of(2027, 1, 5)))
        assertNull(MeteorShowers.daysFromPeak(s("PER"), LocalDate.of(2026, 12, 14)))
        assertEquals("QUA", MeteorShowers.upcoming(LocalDate.of(2026, 12, 25)).first { it.first.id != "URS" }.first.id)
    }
}
