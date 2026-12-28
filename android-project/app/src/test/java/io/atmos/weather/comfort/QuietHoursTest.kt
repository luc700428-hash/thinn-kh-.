package io.atmos.weather.comfort

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

/** 26.1.007: quiet hours are only for who wants them, and rain that has begun unannounced is told of, once. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], application = Application::class)
class QuietHoursTest {
    private val c: Context get() = ApplicationProvider.getApplicationContext()
    @Before fun fresh() { c.getSharedPreferences("thinn_comfort", 0).edit().clear().commit(); c.getSharedPreferences("comfort", 0).edit().clear().commit() }
    /** 26.1.015: it poured at 01:47 and nothing was said, because quiet hours nobody had asked for were on. */
    @Test fun midnightIsNotQuietUnlessSomebodyWantsIt() {
        val night = LocalTime.of(1, 47); assertFalse(ComfortStore.quietOn(c)); assertFalse(ComfortStore.quietNow(c, night))
        ComfortStore.setQuietOn(c, true); assertTrue(ComfortStore.quietNow(c, night)); assertFalse(ComfortStore.quietNow(c, LocalTime.NOON)); ComfortStore.setQuietOn(c, false); assertFalse(ComfortStore.quietNow(c, night))
    }
    @Test fun hoursSetByHandStillHold() {
        ComfortStore.setQuiet(c, 23, 6)
        assertTrue(ComfortStore.quietNow(c, LocalTime.of(1, 47))); assertFalse(ComfortStore.quietNow(c, LocalTime.of(6, 30))); ComfortStore.setQuietOn(c, false); assertFalse(ComfortStore.quietNow(c, LocalTime.of(1, 47)))
    }
    @Test fun rainThatFallsIsToldOncePerSpell() {
        val t = 1_800_000_000_000L; val m = 60_000L
        assertTrue(ComfortStore.claimRainNow(c, t)); for (k in 1..8) assertFalse("$k", ComfortStore.claimRainNow(c, t + k * 15 * m))
        // Dry for hours, then the next rain.
        assertTrue(ComfortStore.claimRainNow(c, t + 400 * m))
    }
    @Test fun notTwiceWhenItWasAnnounced() { val t = 1_800_000_000_000L; assertTrue(ComfortStore.claimRain(c, t)); assertFalse(ComfortStore.claimRainNow(c, t + 20 * 60_000L)); assertFalse(ComfortStore.claimRainNow(c, t + 35 * 60_000L)) }
}
