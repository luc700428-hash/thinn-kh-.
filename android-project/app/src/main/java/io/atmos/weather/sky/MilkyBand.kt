package io.atmos.weather.sky

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How the sky is looked at: three rows that turn a direction of the sky into right, up and forward, the scale [f] and the size of the screen. */
internal class SkyCamera {
    val r = FloatArray(3); val u = FloatArray(3); val o = FloatArray(3); var f = 1f; var w = 1f; var h = 1f
    fun set(r: FloatArray, u: FloatArray, o: FloatArray, f: Float, w: Float, h: Float) { r.copyInto(this.r); u.copyInto(this.u); o.copyInto(this.o); this.f = f; this.w = w; this.h = h }
    fun set(c: SkyCamera) = set(c.r, c.u, c.o, c.f, c.w, c.h)
    /** The direction seen at ([x], [y]) of the screen. */
    fun look(x: Float, y: Float, to: FloatArray) {
        val a = (x - w / 2f) / f; val b = (h / 2f - y) / f; val q = a * a + b * b; val k = 4f / (4f + q); val px = a * k; val py = b * k; val pz = (4f - q) / (4f + q)
        for (i in 0..2) to[i] = r[i] * px + u[i] * py + o[i] * pz
    }
    /** Where the direction [d] stands on the screen. */
    fun see(d: FloatArray, to: FloatArray, at: Int = 0) {
        val z = (o[0] * d[0] + o[1] * d[1] + o[2] * d[2]).coerceAtLeast(-.97f); val k = 2f / (1f + z) * f
        to[at] = w / 2f + k * (r[0] * d[0] + r[1] * d[1] + r[2] * d[2]); to[at + 1] = h / 2f - k * (u[0] * d[0] + u[1] * d[1] + u[2] * d[2])
    }
}

/**
 * The band of the Milky Way as a picture that lies on the sky. Every sample is laid down as a soft spot, which is
 * too much work for every picture of a fast display; so the band is painted a little larger than the screen, and while
 * the view turns that picture is bent to where the sky is now ([place]). It is painted anew only when the view has
 * nearly reached its edge, or looks much closer or wider. Until 26.1.015 it was painted for every small movement.
 */
internal class MilkyBand {
    /** The picture, in dots of [GRAIN] screen points, [across] × [down]. */
    var across = 0; private set
    var down = 0; private set
    var pixels = IntArray(0); private set
    private var acc = FloatArray(0); private var kernel = FloatArray(0); 
    /** What it was painted for. */ val from = SkyCamera()
    val painted: Boolean get() = across > 0
    /** The corners of the mesh on the screen, x and y in turn. */ val mesh = FloatArray((COLS + 1) * (ROWS + 1) * 2)

    /** Painted as on a dark night; by dusk it is laid on the sky the fainter. */
    fun paint(way: StarSky.MilkyWay, c: SkyCamera) {
        from.set(c); val w = c.w * (1f + 2f * MARGIN); val h = c.h * (1f + 2f * MARGIN); val gw = max(1, (w / GRAIN).toInt()); val gh = max(1, (h / GRAIN).toInt())
        if (gw != across || gh != down) { acc = FloatArray(gw * gh); pixels = IntArray(gw * gh); across = gw; down = gh } else acc.fill(0f)
        val sx = gw / w; val sy = gh / h; val cx = w / 2f; val cy = h / 2f; val f = c.f
        // A soft spot of 1.1 degrees for every sample.
        val sigma = (f * 2f * kotlin.math.tan(Math.toRadians(.5)).toFloat() * 1.1f * sx).coerceIn(.8f, 14f); val rad = (sigma * 2.4f).toInt().coerceAtLeast(1); val kw = rad * 2 + 1
        if (kernel.size < kw * kw) kernel = FloatArray(kw * kw)
        for (ky in -rad..rad) for (kx in -rad..rad) kernel[(ky + rad) * kw + kx + rad] = exp(-(kx * kx + ky * ky) / (2f * sigma * sigma))
        val xyz = way.xyz; val r = from.r; val u = from.u; val o = from.o
        for (i in way.level.indices) {
            val x = xyz[i * 3]; val y = xyz[i * 3 + 1]; val z = xyz[i * 3 + 2]; val lz = o[0] * x + o[1] * y + o[2] * z; if (lz < -.1f) continue
            val k = 2f / (1f + lz) * f
            val gx = ((cx + k * (r[0] * x + r[1] * y + r[2] * z)) * sx).roundToInt(); val gy = ((cy - k * (u[0] * x + u[1] * y + u[2] * z)) * sy).roundToInt()
            if (gx < -rad || gy < -rad || gx >= gw + rad || gy >= gh + rad) continue
            // Brighter star clouds stand out: a clearer core, darker gaps.
            val wt = WEIGHT[way.level[i] - 1] / (sigma * sigma * .9f); val a = max(-rad, -gx); val b = minOf(rad, gw - 1 - gx)
            for (ky in max(-rad, -gy)..minOf(rad, gh - 1 - gy)) { val row = (gy + ky) * gw + gx; val krow = (ky + rad) * kw + rad; for (kx in a..b) acc[row + kx] += wt * kernel[krow + kx] }
        }
        // A table turns brightness into colour, so nothing is worked out per dot.
        for (p in acc.indices) pixels[p] = table[(acc[p] * SCALE).toInt().coerceIn(0, LUT - 1)]
    }
    private val d = FloatArray(3); private val p = FloatArray(2)
    /** Lays the picture where the sky is for [c]. */
    fun place(c: SkyCamera) {
        val w = from.w * (1f + 2f * MARGIN); val h = from.h * (1f + 2f * MARGIN); val left = -from.w * MARGIN; val top = -from.h * MARGIN; var n = 0
        for (row in 0..ROWS) for (col in 0..COLS) { from.look(left + w * col / COLS, top + h * row / ROWS, d); c.see(d, mesh, n); n += 2 }
    }
    /** How much of its margin is left beyond the screen of [c]: 1 when just painted, 0 where the screen touches its edge, less when it no longer covers it (or looks far closer). */
    fun room(c: SkyCamera): Float {
        if (!painted || c.w != from.w || c.h != from.h) return -1f
        if (c.f > from.f * 1.6f) return -1f
        val mx = from.w * MARGIN; val my = from.h * MARGIN; var least = 1f
        // Eight places along the rim of the screen, seen with the eyes the picture was painted for.
        for (i in 0..8) { if (i == 4) continue; c.look(c.w * (i % 3) / 2f, c.h * (i / 3) / 2f, d); from.see(d, p)
            least = minOf(least, minOf(p[0], from.w - p[0]) / mx + 1f, minOf(p[1], from.h - p[1]) / my + 1f) }
        return least
    }
    companion object {
        const val GRAIN = 4f; const val MARGIN = .16f; const val COLS = 14; const val ROWS = 22
        private const val LUT = 2048; private const val SCALE = 512f
        private val WEIGHT = floatArrayOf(.10f, .24f, .42f, .64f, .9f)
        /** Brightness → colour: blue-white arms warming to pale gold toward the bright star clouds. */
        private val table = IntArray(LUT) { i ->
            val e = 1f - exp(-(i / SCALE) * 2.1f); val a = (e * e * (1.4f - .4f * e)) * 215f; val warm = (e * 1.25f - .35f).coerceIn(0f, 1f)
            (a.toInt().coerceIn(0, 255) shl 24) or ((196 + 52 * warm).toInt() shl 16) or ((210 + 22 * warm).toInt() shl 8) or (255 - 60 * warm).toInt()
        }
    }
}
