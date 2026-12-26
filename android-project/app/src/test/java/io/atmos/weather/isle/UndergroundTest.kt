package io.atmos.weather.isle

import io.atmos.weather.earthquake.EewIncident
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class UndergroundTest {
    private val land = Island(ByteBuffer.wrap(File("src/main/assets/isle/land.bin").readBytes())); private val g = Underground(File("src/main/assets/isle/deep.txt").readText()); private val all = g.cloud(land)
    @Test fun theTwoPlatesGoDownTheRightWay() { val sea = g.slab(Plate.SEA); val eu = g.slab(Plate.EURASIA); assertTrue("northward", sea.depth(24.4, 122.4)!! < sea.depth(24.9, 122.4)!! && sea.depth(24.9, 122.4)!! < sea.depth(25.4, 122.4)!!); assertTrue("eastward", eu.depth(22.0, 120.9)!! < eu.depth(22.0, 121.4)!!); assertNull("none under Taichung", sea.depth(24.15, 120.68)); assertNull(eu.depth(24.15, 120.68)) }
    @Test fun theFaultsAreWhereTheyAreAndLeanTheRightWay() { assertEquals(38, g.faults.size); val c = g.faults.first { it.name == "車籠埔斷層" }; assertTrue(c.side in 60.0..130.0 && c.dip < 30); assertTrue(c.trace.any { abs(it.first - 24.1) < .1 && abs(it.second - 120.72) < .1 }); assertTrue(g.faults.first { it.name == "中央山脈構造" }.side in 250.0..320.0); assertTrue(g.faults.all { it.trace.size >= 2 && it.deep in 0.0..25.0 && it.dip in 10.0..90.0 })
        val who = g.faults.indexOf(c); val low = (0 until all.count).filter { all.who[it] == who && all.of[it * 3 + 1] > .95f }; val up = (0 until all.count).filter { all.who[it] == who && all.of[it * 3 + 1] == 0f }; assertTrue("deeper to the east", low.map { all.at[it * 3] }.average() - up.map { all.at[it * 3] }.average() > 30) }
    @Test fun aCutGoesThroughTheEarthquake() { for (q in listOf(Quake(23.9, 121.72, 18.0, 4.8, 0), Quake(22.4, 120.7, 45.0, 5.1, 0), Quake(24.8, 122.2, 118.0, 5.5, 0), Quake(23.2, 120.4, 11.0, 4.0, 0))) { val c = Underground.best(land, q); assertEquals(0f, c.off(land.x(q.lon), land.z(q.lat)), .01f); assertTrue(c.deep > q.depth + 15); val (at, of) = g.face(land, c, all); assertEquals(at.size, of.size); assertTrue(at.size / 3 in 2500..9000); assertTrue((0 until at.size / 3).all { abs(c.off(at[it * 3], at[it * 3 + 2])) < .01f && at[it * 3 + 1] >= -(c.deep + 1) * Island.DEEP }) }
        assertTrue(Underground.best(land, Quake(24.2, 121.9, 20.0, 5.0, 0)).ns); assertFalse(Underground.best(land, Quake(22.4, 120.7, 45.0, 5.0, 0)).ns) }
    @Test fun anEarthquakeIsPlacedAmongThem() { fun at(la: Double, lo: Double, d: Double) = g.standing(land, all, Quake(la, lo, d, 5.0, 0))
        val top = g.slab(Plate.SEA).depth(24.8, 122.2)!!; assertEquals(Underground.Kind.FACE, at(24.8, 122.2, top + 3.0).kind); assertEquals(Underground.Kind.INSIDE, at(24.8, 122.2, top + 30.0).kind); assertEquals(Plate.SEA, at(24.8, 122.2, top + 30.0).plate); assertEquals(Underground.Kind.ABOVE, at(24.8, 122.2, top - 30.0).kind); assertEquals(Underground.Kind.SHALLOW, at(24.0, 120.6, 12.0).kind)
        val c0 = g.faults.first { it.name == "車籠埔斷層" }; val c = c0.trace[c0.trace.size / 2].let { at(it.first, it.second, .5) }; assertEquals("車籠埔斷層", c.fault?.name); assertNull("too deep for any known fault", at(24.0, 120.8, 60.0).fault) }
    @Test fun theEyeTurnsToTheFaceTheShortWay() { val c = Cut(true, land.x(121.7), land.z(23.9)); val o = Orbit(); repeat(120) { o.update(1 / 60f, 0f, Layer.DEEP, 1080, 2340, 0f, .2f, false) }; o.spin = 13f; o.cut = c; var most = 0f; repeat(400) { val a = o.spin; o.update(1 / 60f, 0f, Layer.DEEP, 1080, 2340, 0f, .2f, false); if (it > 0) most = maxOf(most, abs(o.spin - a)) }; assertEquals(1f, o.open, .001f); val p = FloatArray(3); o.at(c.x(c.middle - 90), 0f, c.z(c.middle - 90), p); val left = p[0]; o.at(c.x(c.middle + 90), 0f, c.z(c.middle + 90), p); assertTrue("south left, north right: $left ${p[0]}", left in 0f..0.35f && p[0] in .65f..1f)
        o.cut = null; repeat(200) { o.update(1 / 60f, 0f, Layer.DEEP, 1080, 2340, 0f, .2f, false) }; assertEquals(0f, o.open, .001f) }
    @Test fun aWarningIsAnEarthquakeOnlyWhileItIsFresh() { val n = 1_800_000_000_000L; val i = EewIncident("a", 1, "CWA", n, "花蓮縣近海", 5.8, 20.0, 23.9, 121.7, false, false, originAtMs = n - 8000); assertEquals(5.8, liveQuake(i, n + 5000)!!.size, .0); assertNull(liveQuake(i, n + 200_000)); assertNull(liveQuake(i.copy(test = true), n)); assertNull(liveQuake(i.copy(cancelled = true), n)); assertNull("Japan", liveQuake(i.copy(latitude = 35.0, longitude = 139.0), n)); assertNull(liveQuake(i.copy(depthKm = null), n)) }
}
