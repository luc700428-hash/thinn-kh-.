package io.atmos.weather.data

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

/** 26.1.016 (asked for by the owner on 2026-12-27): data every ten minutes, and just after there is any. */
class DataPaceTest {
    private fun t(s: String) = Instant.parse("2026-12-27T${s}Z").toEpochMilli()
    private val minute = DataPace.MINUTE

    @Test fun theAppAsksJustAfterNewMeasurementsAreOut() {
        assertEquals(t("06:17:30"), DataPace.next(t("06:07:40"), 10)); assertEquals(t("06:17:30"), DataPace.next(t("06:17:00"), 10)); assertEquals(t("06:27:30"), DataPace.next(t("06:17:30"), 10))
        assertEquals(t("06:37:30"), DataPace.next(t("06:07:40"), 30)); assertEquals("odd minutes go by themselves", t("06:22:40"), DataPace.next(t("06:07:40"), 15)); assertEquals(t("06:12:40"), DataPace.next(t("06:07:40"), 5))
    }
    @Test fun whateverWasReadIsGoodUntilThen() {
        assertFalse(DataPace.newer(t("06:07:31"), t("06:17:29"))); assertTrue(DataPace.newer(t("06:07:31"), t("06:17:31"))); assertTrue("read a moment too early", DataPace.newer(t("06:16:00"), t("06:17:31")))
        assertTrue("the clock was put back", DataPace.newer(t("09:00:00"), t("06:00:00")))
    }
    @Test fun withTheAppOpenNothingIsOlderThanTenMinutes() {
        for (start in 0 until 600 step 7) { var now = t("06:00:00") + start * 1000L; var shown = now; var most = 0L
            repeat(30) { val wait = DataPace.pause(shown, shown, now, DataPace.WEATHER); most = maxOf(most, wait); now += wait + 1500; shown = now }
            assertTrue("$start: $most", most <= 10 * minute) }
    }
    @Test fun comingBackAfterAWhileItIsAskedForAtOnce() { assertEquals(0L, DataPace.pause(t("04:00:00"), t("04:00:00"), t("06:00:00"), 10)); assertEquals(0L, DataPace.pause(null, 0L, t("06:00:00"), 10)) }
    @Test fun anAnswerThatDoesNotComeIsAskedForAgainButNotWithoutEnd() {
        val now = t("06:00:00"); assertEquals(2 * minute, DataPace.pause(t("04:00:00"), now, now, 10)); assertEquals(minute, DataPace.pause(null, now - minute, now, 10)); assertEquals(0L, DataPace.pause(t("04:00:00"), now - 3 * minute, now, 10))
        assertTrue("a clock put back must not stop it", DataPace.pause(now + 9_000 * minute, now + 9_000 * minute, now, 10) <= 2 * minute)
    }
}
