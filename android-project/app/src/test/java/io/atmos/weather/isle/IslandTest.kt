package io.atmos.weather.isle

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [35], application = android.app.Application::class)
class IslandTest {
    private val land = Island(ByteBuffer.wrap(File("src/main/assets/isle/land.bin").readBytes()))
    @Test fun theLandIsWhereItIs() { assertEquals(42481, land.count); assertTrue(land.height(land.x(120.957), land.z(23.47)) > 3.0f); assertTrue(land.height(land.x(120.68), land.z(24.15)) in .02f..0.25f); assertEquals(0f, land.height(land.x(122.6), land.z(23.5))); assertEquals(121.5, land.lon(land.x(121.5)), .001); assertEquals(25.0, land.lat(land.z(25.0)), .001) }
    @Test fun measurementsShowWhereTheyWereMade() { val m = Measured(listOf(Spot("臺北", 25.04, 121.51, 6.0, 14.0, 4.0, 0), Spot("玉山", 23.49, 120.95, 3845.0, 0.0, 6.0, 0), Spot("恆春", 22.0, 120.74, 22.0, 24.0, 10.0, 90)), 0, listOf(Wet("頭城", 24.86, 121.8, 8.0), Wet("臺中", 24.15, 120.68, 0.0)), 0); val w = Weather(land, m)
        assertEquals(24.0, w.sea(land.x(120.74), land.z(22.0)).toDouble(), .8); val y = land.z(23.49); val x = land.x(120.95); assertEquals(0.0, w.sea(x, y) - 3.845 * Weather.LAPSE, 1.0); assertTrue(w.rain(land.x(121.8), land.z(24.86)) > 5f); assertEquals(0f, w.rain(land.x(120.68), land.z(24.15)), .05f); assertEquals(0f, w.rain(land.x(120.4), land.z(22.8)), .001f)
        // A north wind blows to the south, an east wind to the west.
        assertTrue(w.south(land.x(121.51), land.z(25.04)) > 2f); assertTrue(w.east(land.x(120.74), land.z(22.0)) < -5f)
        val s = IslePainter.sky(land, w); assertEquals(land.count * 3, s.own.size); assertTrue(s.drops.size >= 120 * 5); assertTrue(s.flow.isNotEmpty() && s.flow.all { it.isFinite() }) }
    @Test fun aFingerFindsTheGroundUnderIt() { for (layer in Layer.entries) { val o = Orbit(); repeat(300) { o.update(1 / 60f, 0f, layer, 1080, 2340, 0f, .2f, false) }; for ((lat, lon) in listOf(25.0 to 121.5, 23.5 to 120.3, 22.7 to 121.0)) { val x = land.x(lon); val z = land.z(lat); val p = FloatArray(3); o.at(x, land.height(x, z) * Island.EX, z, p); if (layer != Layer.DEEP) { assertTrue("$layer $lat ${p.toList()}", p[0] in 0f..1f && p[1] in 0f..1f); val g = Orbit.ground(land, o.matrix, o.shift, p[0], p[1], 1080f, 2340f)!!; assertTrue("$layer $lat,$lon ${g.toList()} $x $z", abs(g[0] - x) < 6f && abs(g[1] - z) < 6f) } }; assertNull(Orbit.ground(land, o.matrix, o.shift, .5f, .99f, 1080f, 2340f)) } }
    @Test fun aYearOfEarthquakesIsRead() { val q = IsleData.parse("""{"features":[{"properties":{"mag":4.6,"time":1798000000000},"geometry":{"coordinates":[121.9,23.9,12.5]}},{"properties":{"mag":null,"time":1},"geometry":{"coordinates":[121,23,1]}}]}"""); assertEquals(1, q.size); assertEquals(12.5, q[0].depth, .001); assertEquals(1798000000L, q[0].at); assertTrue(IsleData.parse("<html>").isEmpty()) }
    @Test fun windsHaveNames() { assertEquals("北", windFrom(0)); assertEquals("北", windFrom(359)); assertEquals("東北", windFrom(45)); assertEquals("西", windFrom(268)) }
}
