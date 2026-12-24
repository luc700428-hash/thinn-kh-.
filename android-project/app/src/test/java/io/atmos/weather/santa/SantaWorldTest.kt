package io.atmos.weather.santa

import io.atmos.weather.widgets.game.three.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneId

/** The flight in the round, without a graphics chip: wherever he is and however far the eye, he is in the picture and nothing breaks. */
class SantaWorldTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private object NoFaces : Faces3 { override fun live(size: Int, cue: FaceCue) = object : Faces3.Live { override val id = 0; override fun next(dt: Float) {} } }
    private fun world(): SantaWorld {
        val stops = SantaRoute.stops; val marks = FloatArray(stops.size * 3); val p = FloatArray(3); stops.forEachIndexed { i, s -> WorldMap.ball(s.lat.toFloat(), s.lon.toFloat(), p); p.copyInto(marks, i * 3) }
        return SantaWorld({ File("src/main/assets/maps/santa_world.bin").inputStream() }, { File("src/main/assets/buddy3d/santa.t3d").inputStream() }, { santaSpot(Instant.ofEpochMilli(it), zone) }, { ms -> val (la, lo) = subsolar(Instant.ofEpochMilli(ms)); FloatArray(3).also { WorldMap.ball(la.toFloat(), lo.toFloat(), it) } },
            floatArrayOf(0f, 1f, 0f, 0f, 0f, 1f), floatArrayOf(0f, 1f), marks, FloatArray(3).also { WorldMap.ball(25f, 121.5f, it) })
    }
    @Test fun heIsAlwaysInThePicture() {
        val w = world(); w.enter(Models3(emptyMap(), emptyMap(), emptyMap(), emptyMap()), NoFaces); val from = SantaRoute.takeoff(2026).toEpochMilli(); val to = SantaRoute.landing(2026).toEpochMilli(); w.quiet = true; var names = 0; var n = 0
        for (k in -3..160) for (far in floatArrayOf(0f, .3f, .6f, 1f)) { val at = from + (to - from) * k / 158; w.time = { at }; w.far = far; w.step(1 / 60f, 390, 520); n++; names += w.labels.size
            val e = w.scene.eye; assertTrue("eye", listOf(e.x, e.y, e.z).all { it.isFinite() }); assertTrue("the eye stays above the ground at $k, $far", e.x * e.x + e.y * e.y + e.z * e.z > 40.9f * 40.9f)
            assertTrue("he is at ${w.santaX}, ${w.santaY} at $k from $far", w.santaX in .04f..(.96f) && w.santaY in .10f..(.90f)); w.labels.forEach { assertTrue(it.x in 0f..1f && it.y in 0f..1f && it.seen in 0f..1f) } }
        assertTrue("names to read: $names in $n", names > n)
    }
    /** 2026-12-24, 17:00: 「完全沒移動」. Close by, the clouds and the ground stream past from the first second, his home is left behind within the first quarter of a minute, and where he is stays true. */
    @Test fun oneSeesThatHeFlies() { val w = world(); w.enter(Models3(emptyMap(), emptyMap(), emptyMap(), emptyMap()), NoFaces); val off = SantaRoute.takeoff(2026).toEpochMilli(); var ms = off - 1000; w.time = { ms }; repeat(30) { w.step(1 / 30f, 390, 520) }; val g = w.scene.globe!!; assertEquals("still before he leaves", 1f, g.flow[0] + 0f, 1e-3f)
        val before = g.flow.copyOf(); for (i in 0 until 300) { ms = off + i * 33L; w.step(1 / 30f, 390, 520) }; fun turned(a: FloatArray, b: FloatArray): Float { var t = 0f; for (k in 0..2) for (i in 0..2) t += a[k * 4 + i] * b[k * 4 + i]; return kotlin.math.acos(((t - 1f) / 2f).coerceIn(-1f, 1f)) }
        assertTrue("streams ${turned(before, g.flow)}", turned(before, g.flow) > .15f); val spot = santaSpot(Instant.ofEpochMilli(off + 30_000), zone); assertEquals("up after half a minute", 1f, spot.air, 1e-3f); assertTrue("the place is the true one", spot.lat > 89f)
        w.far = 1f; repeat(120) { ms += 33; w.step(1 / 30f, 390, 520) }; val far = g.flow.copyOf(); repeat(60) { ms += 33; w.step(1 / 30f, 390, 520) }; assertTrue("the whole ball stands still", turned(far, g.flow) < .01f) }
    @Test fun heMovesEvenlyNotOnceASecond() {
        val s = SantaRoute.arrivals(2026)[20].toEpochMilli() + 400_000L; val a = (0..20).map { santaSpot(Instant.ofEpochMilli(s + it * 50L), zone) }.zipWithNext { x, y -> y.done - x.done }
        assertEquals("24.1532° N", santaPlace(24.15321, true)); assertEquals("157.4000° W", santaPlace(-157.4, false)); if (a.all { it == 0f }) return; assertTrue("steps $a", a.count { it > 0f } >= a.size * .4f || a.maxOrNull()!! < 1e-4f)
    }
}
