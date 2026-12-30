package io.atmos.weather.earthquake

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** The calculations of an early warning held against what really happened: official intensities and picked S waves. */
class ShakingAndTimingTest {
    private val grades = listOf("0") + SeismicAlertThreshold.grades
    private fun lines(name: String) = checkNotNull(javaClass.getResource("/cwa/$name")).readText().lines().filter { it.isNotBlank() }.map { it.split('\t') }

    @Test fun countiesAreCloseToTheOfficialReports() {
        var n = 0; var right = 0; var near = 0; var low = 0; var strong = 0; var strongLow = 0
        for (r in lines("official_county_grades.tsv")) {
            val old = r[0].split('-')[1].toInt() < 2020; val real = r[5].split(',').associate { it.dropLast(1) to it.last().digitToInt() }
            val told = SeismicCountyEstimate.estimate(r[1].toDouble(), r[2].toDouble(), r[3].toDouble(), r[4].toDouble()); assertTrue(told.estimated)
            for (c in SeismicCountyEstimate.towns.keys) { val a = real[c] ?: 0; var b = told.values[c]?.let(grades::indexOf) ?: 0; if (old && b == 6) b = 5; if (a == 0 && b == 0) continue
                n++; if (a == b) right++; if (abs(a - b) <= 1) near++; if (b <= a - 2) low++; if (a >= 4) { strong++; if (b <= a - 2) strongLow++ } }
        }
        val report = "counties $n right ${100 * right / n}% within one ${100 * near / n}% far too low ${100f * low / n}% strong ones $strong far too low ${100f * strongLow / strong}%"; File("build/shaking.txt").writeText(report); println(report)
        assertTrue(report, right >= n * .55 && near >= n * .95 && low <= n * .02 && strongLow <= strong * .06)
    }

    @Test fun theStrongWaveComesWhenTheCountdownSays() {
        val off = lines("s_arrivals.tsv").mapNotNull { (h, x, t) -> TaiwanWaves.s(h.toDouble(), x.toDouble())?.let { t.toDouble() - (it - TaiwanWaves.MARGIN_S) } }.filter { abs(it) < 13 }
        val size = off.map { abs(it - TaiwanWaves.MARGIN_S) }.sorted(); val late = off.count { it < -1 } * 100 / off.size
        val report = "S waves ${off.size}: half within ${size[size.size / 2]} s, nine in ten within ${size[size.size * 9 / 10]} s, more than a second earlier than told $late%"; File("build/timing.txt").writeText(report); println(report)
        assertTrue(report, size[size.size / 2] < 1.4 && size[size.size * 9 / 10] < 4 && late <= 12)
    }

    /** The ring on the map reaches the person at the very moment the table says, whatever the depth. */
    @Test fun ringAndCountdownAreOne() {
        for (depth in listOf(0.0, 8.0, 18.0, 45.0, 90.0, 160.0)) for (km in listOf(12.0, 69.0, 131.0, 260.0, 390.0, 520.0)) {
            val s = TaiwanWaves.s(depth, km)!!; val w = SeismicWavePhysics.wavefront(1_000L, 1_000L + (s * 1000).toLong() + 1, depth)!!
            assertEquals("depth $depth, $km km", km, w.sSurfaceRadiusKm, 1.5); assertTrue(w.pSurfaceRadiusKm > w.sSurfaceRadiusKm)
        }
        assertEquals(0.0, SeismicWavePhysics.wavefront(1_000L, 3_000L, 60.0)!!.sSurfaceRadiusKm, 0.0)
    }

    @Test fun nothingIsInventedWhereSomethingIsMissing() {
        assertNull(ShakingModel.Quake.of(null, 10.0, 24.0, 121.5)); assertNull(ShakingModel.Quake.of(6.0, null, 24.0, 121.5)); assertNull(ShakingModel.Quake.of(6.0, 10.0, null, 121.5)); assertNull(ShakingModel.Quake.of(Double.NaN, 10.0, 24.0, 121.5)); assertNull(ShakingModel.Quake.of(6.0, 10.0, 35.0, 139.0))
        assertTrue(SeismicCountyEstimate.estimate(null, 10.0, 24.0, 121.5).values.isEmpty()); assertTrue(SeismicCountyEstimate.estimate(6.0, 10.0, null, null).values.isEmpty())
        assertNull(TaiwanWaves.s(-1.0, 50.0)); assertNull(TaiwanWaves.s(10.0, 5000.0)); assertNull(TaiwanWaves.s(Double.NaN, 5.0))
        assertEquals(SeismicCountyEstimate.towns.keys, ShakingModel.counties)
    }

    /** The phone comes to the same numbers as the calculation that was tried on the official reports. */
    @Test fun theSameNumbersAsTheTriedCalculation() {
        assertTrue(ShakingModel.knowsThePast)
        for ((q, want) in listOf(ShakingModel.Quake.of(6.2, 18.0, 23.9, 121.75)!! to mapOf("花蓮縣" to 5.17, "臺北市" to 2.54, "南投縣" to 4.12, "高雄市" to 2.31), ShakingModel.Quake.of(7.3, 8.0, 23.85, 120.82)!! to mapOf("南投縣" to 6.81, "臺中市" to 6.19, "臺北市" to 4.14), ShakingModel.Quake.of(5.5, 45.0, 24.7, 121.9)!! to mapOf("宜蘭縣" to 3.82, "新北市" to 3.29)))
            { val got = ShakingModel.counties(q); for ((c, v) in want) assertEquals("$c", v, got[c]!!, .04) }
    }

    /** It never grows weaker with size, nor stronger with distance. */
    @Test fun strongerAndNearerIsNeverLess() {
        for (depth in listOf(5.0, 20.0, 60.0)) for (km in 0..400 step 20) { var last = -99.0; var m = 3.0; while (m <= 8.0) { val v = ShakingModel.ground(ShakingModel.Quake.of(m, depth, 23.9, 121.7)!!, km.toDouble()); assertTrue("M $m $km km depth $depth", v >= last - .001); last = v; m += .1 } }
        for (m in listOf(4.0, 5.5, 6.5, 7.3, 8.0)) { var last = 99.0; for (km in 0..400 step 5) { val v = ShakingModel.ground(ShakingModel.Quake.of(m, 15.0, 23.9, 121.7)!!, km.toDouble()); assertTrue("M $m $km km", v <= last + .001); last = v } }
    }

    private fun incident(m: Double = 6.2) = EewIncident("t-1", 3, "CWA", 1_000_000L, "花蓮近海", m, 18.0, 23.9, 121.75, false, false, originAtMs = 1_000_000L)
    private fun station(id: String, lat: Double, lon: Double, i: Double) = SeismicStation(id, id, lat, lon, i, null)
    @Test fun whatTheStationsMeasureCounts() {
        ShakingLive.clear(); val e = incident(); val calm = SeismicCountyEstimate.view(e); val near = (0 until 8).map { Triple("s$it", 23.85 + it * .03, 121.5 + it * .01) }; val q = ShakingModel.Quake.of(6.2, 18.0, 23.9, 121.75)!!
        // Before a wave can be there a reading says nothing about this earthquake.
        ShakingLive.observe(e, listOf(station("far", 22.6, 120.3, 5.0), station("far2", 22.61, 120.31, 5.0)), 1_005_000L) { "高雄市" }; assertTrue(ShakingLive.of(e)!!.measured.isEmpty())
        ShakingLive.observe(e, near.map { station(it.first, it.second, it.third, ShakingModel.at(q, it.second, it.third) + 1.2) }, 1_020_000L) { "花蓮縣" }
        val found = ShakingLive.of(e)!!; assertTrue("${found.more}", found.more in .6..1.2); val more = SeismicCountyEstimate.view(e)
        for ((c, g) in calm.values) assertTrue(c, grades.indexOf(more.values[c]!!) >= grades.indexOf(g)); assertTrue(grades.indexOf(more.values["臺北市"]!!) >= grades.indexOf(calm.values["臺北市"]!!))
        // One station alone is not believed, and a calm start never lowers it by more than a third of a grade.
        ShakingLive.clear(); ShakingLive.observe(e, listOf(station("x", 23.99, 121.6, 7.0)), 1_020_000L) { "花蓮縣" }; assertEquals(0.0, ShakingLive.of(e)!!.more, 0.0); assertTrue(ShakingLive.of(e)!!.measured.isEmpty())
        ShakingLive.clear(); ShakingLive.observe(e, near.map { station(it.first, it.second, it.third, 0.0) }, 1_020_000L) { "花蓮縣" }; assertEquals(-.3, ShakingLive.of(e)!!.more, 1e-9); ShakingLive.clear()
    }

    @Test fun theTimeServersAnswerIsRead() {
        val b = ByteArray(48); b[0] = 0x24; b[1] = 1; fun put(o: Int, ms: Long) { val s = ms / 1000 + 2_208_988_800L; val f = (ms % 1000 shl 32) / 1000; for (i in 0..3) { b[o + i] = (s shr (24 - 8 * i)).toByte(); b[o + 4 + i] = (f shr (24 - 8 * i)).toByte() } }
        put(32, 1_798_560_554_250L); put(40, 1_798_560_554_260L); assertEquals(1_798_560_554_260L + 25, SeismicClock.read(b, 60)!!, 2); b[1] = 0; assertNull(SeismicClock.read(b, 60)); b[1] = 1; b[0] = 0x23; assertNull(SeismicClock.read(b, 60))
    }
    private fun assertEquals(want: Long, got: Long, off: Long) = assertTrue("$got", abs(want - got) <= off)
}
