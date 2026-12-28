package io.atmos.weather.comfort

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import io.atmos.weather.comfort.rain.RainNowcast
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalTime
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RainWatchTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun t(s: String) = ZonedDateTime.parse("2026-12-26T$s:00+08:00[Asia/Taipei]")
    @Test fun looksEveryTenMinutesJustAfterNewMeasurementsAndSleepsInTheQuietHours() {
        assertEquals(t("14:07").plusSeconds(30), RainWatch.next(t("14:00"), null)); assertEquals("not twice within five minutes", t("14:17").plusSeconds(30), RainWatch.next(t("14:06"), null))
        var at = t("14:07").plusSeconds(33); repeat(6) { val n = RainWatch.next(at, null); assertEquals(t("14:17").plusSeconds(30).plusMinutes(it * 10L), n); at = n.plusSeconds(3) }
        val quiet = LocalTime.of(22, 0) to LocalTime.of(7, 0); assertEquals(t("14:07").plusSeconds(30), RainWatch.next(t("14:00"), quiet))
        assertEquals("over midnight", t("07:00").plusDays(1), RainWatch.next(t("21:55"), quiet)); assertEquals(t("07:00"), RainWatch.next(t("03:00"), quiet))
    }
    @Test fun everyPartOfTheLookHasAPaceOfItsOwn() { val n = 1_800_000_000_000L; assertTrue(RainWatch.claim(app, "warnings", 8, n)); assertTrue(RainWatch.claim(app, "widgets", 28, n)); assertFalse(RainWatch.claim(app, "warnings", 8, n + 7 * 60_000)); assertTrue(RainWatch.claim(app, "warnings", 8, n + 600_000)); assertFalse(RainWatch.claim(app, "widgets", 28, n + 1_200_000)); assertTrue(RainWatch.claim(app, "widgets", 28, n + 1_800_000)) }
    @Test fun oneLookAtATime() { val n = 1_800_000_000_000L; assertTrue(RainWatch.claim(app, n)); assertFalse(RainWatch.claim(app, n + 60_000)); assertTrue(RainWatch.claim(app, n + 5 * 60_000)); assertTrue("a clock put back must not stop it", RainWatch.claim(app, n - 3_600_000)); assertEquals(n - 3_600_000, RainWatch.lastAt(app)) }
    @Test fun echoesNearbyCountAndFarOnesDoNot() {
        val d = ByteArray(RainNowcast.W * RainNowcast.H); assertFalse(RainWatch.echo(d, 25.03, 121.54))
        fun rain(lat: Double, lon: Double) { val x = RainNowcast.cellX(lon).toInt(); val y = RainNowcast.cellY(lat).toInt(); for (j in -1..1) for (i in -1..1) d[(y + j) * RainNowcast.W + x + i] = 25 }
        rain(22.63, 120.3); assertFalse("Kaohsiung is not Taipei", RainWatch.echo(d, 25.03, 121.54)); assertTrue(RainWatch.echo(d, 22.7, 120.35)); rain(24.75, 121.75); assertTrue("Yilan is near enough", RainWatch.echo(d, 25.03, 121.54))
    }
    @Test fun theClockAlsoGoesInThePhonesSleep() { RainWatch.near = false; RainWatch.arm(app); val a = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms; assertEquals(1, a.size); assertTrue(a[0].isAllowWhileIdle); RainWatch.arm(app); assertEquals("never two", 1, shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.size) }
    @Test fun withTheAppOpenTheRainIsLookedAtEveryThreeMinutesOrFive() {
        val n = 1_800_000_000_000L
        fun due(min: Int, about: Boolean) = io.atmos.weather.alerts.rainBeatDue(n, n + min * 60_000L, about)
        assertFalse(due(2, true)); assertTrue(due(3, true)); assertFalse(due(4, false)); assertTrue(due(5, false)); assertTrue("a clock put back", due(-60, false))
    }
    @Test fun aForecastIsCalledOne() { val s = RainSoon.likelyText(); assertEquals("可能正在下雨", s.title); assertTrue("預報" in s.body) }
}
