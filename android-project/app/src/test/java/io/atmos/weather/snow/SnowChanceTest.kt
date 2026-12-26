package io.atmos.weather.snow

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SnowChanceTest {
    @Test fun wetBulbMatchesTheKnownExample() { assertEquals(13.7, SnowChance.wetBulb(20.0, 50.0), .1) }
    @Test fun warmLowlandIsNoughtAndColdPeaksAreNot() {
        assertEquals(0, SnowChance.of(24.0, 80, 90)); assertEquals(0, SnowChance.of(8.0, 90, 100)); assertEquals(0, SnowChance.of(-3.0, 90, 0))
        assertEquals(80, SnowChance.of(-4.0, 95, 80)); assertNull(SnowChance.of(null, 90, 50)); assertNull(SnowChance.of(2.0, 90, null))
        val two = SnowChance.of(2.0, 95, 80)!!; val twoIce = SnowChance.ice(2.0, 95, 80)!!; assertTrue("$two", two in 5..25); assertTrue("$twoIce", twoIce > two)
        assertTrue("dry air cools what falls", SnowChance.of(2.0, 55, 80)!! > two); for (t in -10..15) assertTrue(SnowChance.of(t.toDouble(), 90, 70)!! >= SnowChance.of(t + 1.0, 90, 70)!!)
    }
    private val now = Instant.parse("2026-12-26T10:20:00Z")
    private fun place(t: Double, wet: Int): String { val start = LocalDateTime.parse("2026-12-26T00:00"); val n = 72
        return """{"hourly":{"time":[${(0 until n).joinToString(",") { "\"${start.plusHours(it.toLong())}\"" }}],"temperature_2m":[${(0 until n).joinToString(",") { if (it < 5 || it > 40) "-9" else if (it == 20) "$t" else "${t + 4}" }}],"relative_humidity_2m":[${(0 until n).joinToString(",") { "92" }}],"precipitation_probability":[${(0 until n).joinToString(",") { "$wet" }}],"snowfall":[${(0 until n).joinToString(",") { "null" }}]}}""" }
    @Test fun everyMountainAtItsOwnHeightForTheNextDayOnly() {
        val u = SnowPeaks.url(); assertTrue(u, "elevation=1092," in u && "precipitation_probability" in u && "timezone=GMT" in u)
        val all = SnowPeaks.parse("[" + Peak.entries.joinToString(",") { place(if (it == Peak.DATUN) 1.5 else -5.0, 60) } + "]", now); assertEquals(Peak.entries.size, all.size)
        val y = all.first { it.peak == Peak.DATUN }; assertEquals("not the cold hours outside the day", 1.5, y.low, .01); assertTrue("${y.snow} ${y.ice}", y.snow in 5..40 && y.ice > y.snow); assertEquals(Instant.parse("2026-12-26T20:00:00Z"), y.at)
        assertEquals(60, all.first { it.peak == Peak.HEHUAN }.snow); assertTrue(SnowPeaks.parse("[]", now).isEmpty())
        val dry = SnowPeaks.parse("[" + Peak.entries.joinToString(",") { place(-5.0, 0) } + "]", now); assertTrue(dry.all { it.snow == 0 && it.at == null })
    }
}
