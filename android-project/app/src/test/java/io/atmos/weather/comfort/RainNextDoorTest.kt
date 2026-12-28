package io.atmos.weather.comfort

import io.atmos.weather.comfort.rain.RainNowcast
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.zip.GZIPInputStream

/**
 * 26.1.015: 2026-12-27, 01:47. It rained hard on 三興村 (嘉義縣); the app wrote 陰 and said nothing. The data
 * are CWA's own of 01:40: hardly an echo on the radar, but the two gauges next door had both just tipped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RainNextDoorTest {
    private fun open(n: String) = GZIPInputStream(javaClass.classLoader!!.getResourceAsStream("rain/$n")!!)
    private val at = Instant.parse("2026-12-26T17:40:00Z")
    private val now = at.plusSeconds(420)
    private val lat = 23.5635
    private val lon = 120.4743
    private val frames: List<ByteArray> by lazy { val b = open("sanxing-radar.gz").use { it.readBytes() }; val n = RainNowcast.W * RainNowcast.H; assertEquals(4 * n, b.size); List(4) { b.copyOfRange(it * n, (it + 1) * n) } }
    private val gauges by lazy { open("sanxing-gauges.csv.gz").bufferedReader().readLines().map { l -> val f = l.split(','); RainGauges.Gauge(f[0], f[0], f[1].toDouble(), f[2].toDouble(), at, f[3].toDouble(), f[4].toDouble()) } }

    @Test fun theRainOverTheVillageIsCalledRain() {
        val o = RainNow.answer(frames, at, gauges, lat, lon, now, null)
        assertTrue("chance ${o.chance}", o.chance!! in 35..50)
        assertTrue(o.rainingNow); assertTrue(o.peakMmPerHour >= 3.0); assertTrue(o.slots[0].mm >= .2)
        // Nobody can tell from so faint an echo when it stops, so nothing is promised.
        assertTrue(o.stopUnknown); assertNull(o.stopsInMin); assertNull(o.startsInMin)
    }

    @Test fun oneGaugeAloneIsNotEnough() {
        val byKm = gauges.sortedBy { RainGauges.distanceKm(lat, lon, it.lat, it.lon) }; val door = byKm.first(); assertTrue(door.past10MinMm >= .5)
        val alone = gauges.map { if (it.id != door.id && RainGauges.distanceKm(lat, lon, it.lat, it.lon) <= 5) it.copy(past10MinMm = 0.0, pastHourMm = 0.0) else it }
        assertFalse(RainGauges.agree(alone, lat, lon, now)); assertFalse(RainNow.answer(frames, at, alone, lat, lon, now, null).rainingNow)
    }

    @Test fun twoGaugesHaveToBeNearFreshAndWetAtOnce() {
        fun g(km: Double, mm: Double, t: Instant = at) = RainGauges.Gauge("$km", "$km", lat + km / 111.2, lon, t, mm, mm)
        assertTrue(RainGauges.agree(listOf(g(1.5, .5), g(3.5, .5)), lat, lon, now))
        assertTrue("a dry one between them does not matter", RainGauges.agree(listOf(g(1.5, .5), g(2.5, 0.0), g(-3.5, .5)), lat, lon, now))
        assertFalse("the nearest is dry", RainGauges.agree(listOf(g(1.5, 0.0), g(3.5, 5.0), g(-3.6, 5.0)), lat, lon, now))
        assertFalse("only one", RainGauges.agree(listOf(g(1.5, 5.0)), lat, lon, now))
        assertFalse("the nearest is too far away", RainGauges.agree(listOf(g(3.4, 5.0), g(-3.5, 5.0)), lat, lon, now))
        assertFalse("the second is too far away", RainGauges.agree(listOf(g(1.5, 5.0), g(6.0, 5.0)), lat, lon, now))
        assertFalse("half an hour old", RainGauges.agree(listOf(g(1.5, 5.0, now.minusSeconds(3600)), g(3.5, 5.0, now.minusSeconds(3600))), lat, lon, now))
    }

    @Test fun whereNeitherRadarNorGaugesSeeRainNothingIsSaid() {
        val dry = gauges.map { it.copy(past10MinMm = 0.0, pastHourMm = 0.0) }
        assertFalse(RainNow.answer(frames, at, dry, lat, lon, now, null).rainingNow)
    }

    /** 26.1.016: on mobile data with the app closed, all gauges are loaded only when the radar or a gauge next door gives reason to. This night both did. */
    @Test fun savingMobileDataWouldNotHaveMissedIt() {
        assertTrue(RainWatch.echo(frames[0], lat, lon, within = 30.0))
        assertTrue(gauges.sortedBy { RainGauges.distanceKm(lat, lon, it.lat, it.lon) }.take(3).any { it.past10MinMm >= .5 })
        assertFalse(RainWatch.echo(ByteArray(RainNowcast.W * RainNowcast.H), lat, lon, within = 160.0))
    }
}
