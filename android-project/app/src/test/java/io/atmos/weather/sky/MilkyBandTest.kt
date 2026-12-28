package io.atmos.weather.sky

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** 26.1.016: the Milky Way is a picture that lies on the sky; it is bent to the view and stays where the sky is. */
class MilkyBandTest {
    private val w = 1080f; private val h = 2340f
    private fun camera(az: Double, alt: Double, fov: Double): SkyCamera {
        val a = Math.toRadians(az); val q = Math.toRadians(alt); val o = floatArrayOf((cos(q) * sin(a)).toFloat(), (cos(q) * cos(a)).toFloat(), sin(q).toFloat()); val r = floatArrayOf(cos(a).toFloat(), (-sin(a)).toFloat(), 0f)
        val u = floatArrayOf(r[1] * o[2] - r[2] * o[1], r[2] * o[0] - r[0] * o[2], r[0] * o[1] - r[1] * o[0]); val c = SkyCamera(); c.set(r, u, o, (w / 2f) / (2f * tan(Math.toRadians(fov / 4)).toFloat()), w, h); return c
    }
    /** A band round the sky, thick enough to be seen everywhere on it. */
    private val way = StarSky.MilkyWay(ByteArray(720) { (1 + it % 5).toByte() }, FloatArray(720 * 3).also { x -> for (i in 0 until 720) { val v = StarSky.vec(i * .5, 20 * sin(i * .05)); v.copyInto(x, i * 3) } })

    @Test fun aDirectionIsSeenWhereItIsLookedAt() { val c = camera(140.0, 35.0, 80.0); val d = FloatArray(3); val p = FloatArray(2); for (x in listOf(0f, 300f, 1080f)) for (y in listOf(0f, 900f, 2340f)) { c.look(x, y, d); c.see(d, p); assertEquals(x, p[0], .05f); assertEquals(y, p[1], .05f) } }

    @Test fun thePictureStaysOnTheSkyWhileTheViewTurns() {
        for (fov in listOf(110.0, 80.0, 30.0)) {
            val b = MilkyBand(); val from = camera(100.0, 30.0, fov); b.paint(way, from); assertEquals(1f, b.room(from), .01f); var t = 0.0; var worst = 0f; val d = FloatArray(3); val p = FloatArray(2)
            while (true) { t += .2; val c = camera(100.0 + t, 30.0 + t * .3, fov); if (b.room(c) <= 0f) break; b.place(c)
                for (i in 0..40) for (j in 0..60) { val x = i / 40f; val y = j / 60f; b.from.look(w * ((1 + 2 * MilkyBand.MARGIN) * x - MilkyBand.MARGIN), h * ((1 + 2 * MilkyBand.MARGIN) * y - MilkyBand.MARGIN), d); c.see(d, p); if (p[0] !in 0f..w || p[1] !in 0f..h) continue
                    val gx = (x * MilkyBand.COLS).coerceAtMost(MilkyBand.COLS - .001f); val gy = (y * MilkyBand.ROWS).coerceAtMost(MilkyBand.ROWS - .001f); val a = gx.toInt(); val e = gy.toInt(); val fx = gx - a; val fy = gy - e
                    for (q in 0..1) { fun at(m: Int, n: Int): Float { return b.mesh[((e + n) * (MilkyBand.COLS + 1) + a + m) * 2 + q] }
                        worst = maxOf(worst, abs((at(0, 0) * (1 - fx) + at(1, 0) * fx) * (1 - fy) + (at(0, 1) * (1 - fx) + at(1, 1) * fx) * fy - p[q])) } } }
            // Turning a good way costs no new picture, and nowhere is it a whole point off.
            assertTrue("$fov: $t", t > fov * .08); assertTrue("$fov: $worst", worst < 1f)
        }
    }

    @Test fun itIsPaintedAnewWhenTheViewHasLeftIt() { val b = MilkyBand(); assertTrue(b.room(camera(0.0, 0.0, 80.0)) < 0f); b.paint(way, camera(100.0, 30.0, 80.0)); assertTrue(b.room(camera(160.0, 30.0, 80.0)) <= 0f); assertTrue(b.room(camera(100.0, 30.0, 110.0)) <= 0f); assertTrue(b.room(camera(100.0, 30.0, 35.0)) <= 0f); assertTrue(b.room(camera(103.0, 31.0, 80.0)) > 0f) }
    @Test fun itShowsTheBand() { val b = MilkyBand(); b.paint(way, camera(90.0, 0.0, 80.0)); assertEquals(b.across * b.down, b.pixels.size); assertTrue(b.pixels.any { (it ushr 24) > 0 }); assertTrue(b.pixels.any { (it ushr 24) == 0 }) }
}
