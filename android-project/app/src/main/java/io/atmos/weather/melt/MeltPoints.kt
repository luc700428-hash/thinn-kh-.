package io.atmos.weather.melt

import io.atmos.weather.isle.Chance
import io.atmos.weather.isle.Island
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** One group of points, twelve numbers each: where it is on the island, four of its own, where it stands on the globe, how steep the ground is. */
internal class Dots(val data: FloatArray) { val count get() = data.size / WIDE; companion object { const val WIDE = 12 } }

/** All points of the canvas, dealt out once. Worked out beside the painting thread. */
internal class MeltPoints(val land: Island, globe: ByteArray) {
    val ground: Dots; /** Half of it, for a phone that is slow. */ val less: Dots; val sea: Dots; val air: Dots
    private val coast: List<FloatArray>
    init {
        val r = Chance(7); val onLand = ArrayList<FloatArray>(); val onSea = ArrayList<FloatArray>(); val g = (1 + sqrt(5.0)) / 2
        for (i in 0 until GLOBE) { val y = 1 - 2 * (i + .5) / GLOBE; val w = sqrt(1 - y * y); val lo = (2 * PI * i / g + PI) % (2 * PI) - PI; (if ((globe[i shr 3].toInt() shr (7 - i % 8)) and 1 == 1) onLand else onSea) += floatArrayOf((w * sin(lo)).toFloat(), y.toFloat(), (w * cos(lo)).toFloat()) }
        coast = onSea
        // The places on the sheet are dealt at random, so a melting picture streams instead of sliding.
        val n = land.count; val rows = n / COLS; val deal = shuffled(COLS * rows, r); val d = FloatArray(n * Dots.WIDE)
        for (i in 0 until n) { val o = i * Dots.WIDE; val x = land.points[i * 3]; val z = land.points[i * 3 + 2]; d[o] = x; d[o + 1] = land.points[i * 3 + 1]; d[o + 2] = z; d[o + 3] = land.shade[i * 3]; d[o + 4] = r.next()
            if (i < deal.size) { d[o + 5] = (deal[i] % COLS) / (COLS - 1f); d[o + 6] = (deal[i] / COLS) / (rows - 1f) } else d[o + 5] = -1f
            onto(d, o + 7, onLand[i % onLand.size], r); val s = land.step; d[o + 10] = (land.height(x + s, z) - land.height(x - s, z)) / (2 * s) * Island.EX; d[o + 11] = (land.height(x, z + s) - land.height(x, z - s)) / (2 * s) * Island.EX }
        ground = Dots(d); val some = (0 until n).filter { r.next() < .55f }; less = Dots(FloatArray(some.size * Dots.WIDE).also { q -> some.forEachIndexed { k, i -> d.copyInto(q, k * Dots.WIDE, i * Dots.WIDE, (i + 1) * Dots.WIDE) } })
        val at = ArrayList<Float>(); var j = -46; while (j < land.nz + 60) { var i = -110; while (i < land.nx + 110) { val x = land.x0 + (i + (if ((j + 50) / 5 % 2 == 1) 2.5f else 0f)) * land.step; val z = land.z0 + j * land.step; if (land.height(x, z) <= 0f && land.height(x + 2, z) <= 0f && land.height(x - 2, z) <= 0f) { at += x; at += z }; i += 5 }; j += 5 }
        val m = at.size / 2; sea = Dots(FloatArray(m * Dots.WIDE).also { q -> for (i in 0 until m) { val o = i * Dots.WIDE; q[o] = at[i * 2]; q[o + 2] = at[i * 2 + 1]; q[o + 4] = r.next(); val s = onSea[(i.toLong() * onSea.size / m).toInt()]; q[o + 7] = s[0]; q[o + 8] = s[1]; q[o + 9] = s[2] } })
        val mixed = shuffled(AIR_X * AIR_Z, r); air = Dots(FloatArray(mixed.size * Dots.WIDE).also { q -> mixed.forEachIndexed { k, i -> val o = k * Dots.WIDE; q[o + 3] = k.toFloat(); q[o + 4] = r.next(); q[o + 5] = (i % AIR_X + (if (i / AIR_X % 2 == 1) .5f else 0f)) / AIR_X * 2 - 1; q[o + 6] = (i / AIR_X) / AIR_Z.toFloat() * 2 - 1
            val y = 1 - 2 * r.next(); val w = sqrt(1 - y * y); val lo = r.next() * 2 * PI.toFloat(); q[o + 7] = w * sin(lo); q[o + 8] = y; q[o + 9] = w * cos(lo) } })
    }
    private fun onto(d: FloatArray, o: Int, v: FloatArray, r: Chance) { val x = v[0] + (r.next() - .5f) * .012f; val y = v[1] + (r.next() - .5f) * .012f; val z = v[2] + (r.next() - .5f) * .012f; val l = sqrt(x * x + y * y + z * z); d[o] = x / l; d[o + 1] = y / l; d[o + 2] = z / l }
    private fun shuffled(n: Int, r: Chance): IntArray { val a = IntArray(n) { it }; for (i in n - 1 downTo 1) { val j = (r.next() * (i + 1)).toInt().coerceAtMost(i); val t = a[i]; a[i] = a[j]; a[j] = t }; return a }

    /** Finer ground round one's own place, for the look from near by: the same terrain, more than twice as many points a side. */
    fun near(lat: Double, lon: Double): Dots { val r = Chance(31); val cx = land.x(lon); val cz = land.z(lat); val sp = .38f; val v = ArrayList<Float>(300_000)
        fun on(i: Int, j: Int) = if (i < 0 || j < 0 || i >= land.nx || j >= land.nz || land.high[j * land.nx + i] <= 0f) 0f else 1f
            fun up(i: Int, j: Int) = if (i < 0 || j < 0 || i >= land.nx || j >= land.nz) 0f else land.high[j * land.nx + i]
        fun smooth(x: Float, z: Float): Float { val u = (x - land.x0) / land.step - .5f; val w = (z - land.z0) / land.step - .5f; val a = floor(u).toInt(); val b = floor(w).toInt(); val p = u - a; val q = w - b; return (up(a, b) * (1 - p) + up(a + 1, b) * p) * (1 - q) + (up(a, b + 1) * (1 - p) + up(a + 1, b + 1) * p) * q }
        for (j in -96..96) for (i in -96..96) { val x = cx + (i + (if (abs(j) % 2 == 1) .5f else 0f)) * sp; val z = cz + j * sp; if (hypot(x - cx, z - cz) > 36f) continue; val u = (x - land.x0) / land.step - .5f; val w = (z - land.z0) / land.step - .5f; val a = floor(u).toInt(); val b = floor(w).toInt(); val p = u - a; val q = w - b
            if (on(a, b) * (1 - p) * (1 - q) + on(a + 1, b) * p * (1 - q) + on(a, b + 1) * (1 - p) * q + on(a + 1, b + 1) * p * q <= .5f) continue
            v += x; v += smooth(x, z); v += z; v += .5f; v += r.next(); v += 0f; v += 0f; v += 0f; v += 1f; v += 0f; v += (smooth(x + .9f, z) - smooth(x - .9f, z)) / 1.8f * Island.EX; v += (smooth(x, z + .9f) - smooth(x, z - .9f)) / 1.8f * Island.EX }
        return Dots(v.toFloatArray()) }
    /** The freeways within reach of one's own place, a point every three hundred metres. */
    fun roads(lines: List<FloatArray>, lat: Double, lon: Double): Dots { val r = Chance(37); val v = ArrayList<Float>(); val seen = HashSet<Long>()
        for (l in lines) for (k in 0 until l.size / 2 - 1) { val a = l[k * 2]; val b = l[k * 2 + 1]; val c = l[k * 2 + 2]; val d = l[k * 2 + 3]; if (abs(a - lat) > .5 || abs(b - lon) > .5) continue; val far = hypot((c - a) * 111f, (d - b) * 102f); val n = (far / .28f).toInt().coerceAtLeast(1)
            for (i in 0 until n) { val la = a + (c - a) * i / n; val lo = b + (d - b) * i / n; if (abs(la - lat) > .42 || abs(lo - lon) > .42 || !seen.add((la * 1000).toLong() * 1_000_000 + (lo * 1000).toLong())) continue; v += land.x(lo.toDouble()); v += 0f; v += land.z(la.toDouble()); v += 0f; v += r.next(); repeat(7) { v += 0f } } }
        return Dots(v.toFloatArray()) }

    /** How high the ground is, as a picture, for what flies over it. */
    fun heights(): ByteArray = ByteArray(land.high.size) { (land.high[it] / 4f * 255f).toInt().coerceIn(0, 255).toByte() }

    companion object { const val GLOBE = 30000; const val COLS = 283; const val AIR_X = 220; const val AIR_Z = 236 }
}
