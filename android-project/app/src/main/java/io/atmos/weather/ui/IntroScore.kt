package io.atmos.weather.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The opening film as numbers: where the dot, the daylight, the glass and every letter are at a
 * moment, for a window of any size. assets/intro/opening.frag turns them into the picture.
 *
 * thinn-khì holds its own weather: the dot of the i is the sun and the accent of the ì the edge of
 * a frosted pane. The dot rises as the sun (.5 s), one stroke crosses it (1.1 s) and opens into
 * glass that frosts over (1.2 s), then both fold back into the name (2–3 s).
 *
 * Nothing is a fixed frame: the same score fits a phone, an open foldable, a tablet either way up
 * and any split window, and carries on when the window changes shape half way.
 */
internal class IntroScore {
    /** x, y, radius, flatness of the sun, then glow, reach, softness, strength of its light. */
    val sun = FloatArray(4); val light = FloatArray(4)
    /** Along the stroke: middle, half length; across it: top edge, bottom edge. */
    val pane = FloatArray(4)
    /** Presence, solid mint, blur, refraction; then unit, lit edge, contact shade, corner; then flash, its head, frost. */
    val glass = FloatArray(4); val edge = FloatArray(4); val stroke = FloatArray(4)
    /** Origin x, y, scale and presence of the name, and the strokes of it that are drawn so far. */
    val word = FloatArray(4)
    val segments = FloatArray(SEGMENTS * 4); val segmentInk = FloatArray(SEGMENTS)
    val arcs = FloatArray(ARCS * 4); val arcOpenings = FloatArray(ARCS * 4)
    var segmentCount = 0; private set
    var arcCount = 0; private set

    /** Works out second [t] of the film for a window of [w] by [h] pixels. */
    fun at(t: Double, w: Int, h: Int) {
        val small = min(w, h).coerceAtLeast(1).toDouble(); val hd = .5 * hypot(w.toDouble(), h.toDouble()).coerceAtLeast(1.0)
        val k = sunRadius(w, h) / SUN; val ws = nameWidth(w, h) / NAME_WIDTH
        val r1 = SUN * k; val wx = -417.5 * ws; val wy = 74.0 * ws
        val dotX = wx + DOT_AT * ws; val dotY = wy - 132.5 * ws; val dotR = 15.5 * ws
        val markX = wx + (MARK_AT - 5) * ws; val markU = markX * CA + dotY * SA; val markN = markX * SA - dotY * CA
        val g = GATHER_EASE(seg(t, GATHER, LAND)); val ga = GATHER_EASE(seg(t, GATHER + .03, LAND + .07))

        // The dot, then the sun, then the dot of the i again.
        val dot = dotR * 1.9 * spring(t - DOT, 2.7, .58); val up = SWELL(seg(t, RISE, 1.18))
        var r = if (up > 0) glide(max(dot, .01), r1, up) else dot
        r *= 1 + .018 * sin(PI * seg(t, STROKE + .10, STROKE + .62)); r *= 1 + .022 * seg(t, 1.2, GATHER)
        var sx = 0.0; var sy = 0.0
        if (g > 0) {
            r = glide(r, dotR, g); sx = dotX * g; sy = dotY * g - sin(PI * g) * .07 * small
            val b = t - LAND
            if (b > 0) { sy -= 14 * ws * exp(-7.5 * b) * abs(sin(2 * PI * 1.9 * b)); r *= 1 + .10 * exp(-9 * b) * sin(2 * PI * 2.8 * b) }
        }
        sy += lerp(.055 * small, 0.0, out(seg(t, RISE, 1.25))) * (1 - g); r = max(r, 0.0)
        sun.set(sx, sy, r, if (g > 0) max(1 - up * 1.15, g.pow(1.6)) else max(0.0, 1 - up * 1.15))
        val reach = if (g > 0) glide(2.25 * hd, .4 * dotR, GATHER_EASE(seg(t, GATHER, LAND - .04))) else lerp(-.1, 2.25, SWELL(seg(t, RISE + .02, 1.30))) * hd
        light.set(lerp(.95 * ((t - DOT) / .3).coerceIn(0.0, 1.0), .30, g), reach, max(if (g > 0) .75 * min(reach, hd) else .95 * hd, 8.0),
            if (t < RISE) 0.0 else if (g > 0) 1 - seg(g, .80, 1.0) else 1.0)

        // One stroke: a line, a pane of glass, the accent of the ì.
        val far = 1.25 * hd; val off = 26 * k; val long = 1.3 * hd
        val s = inOut(seg(t, STROKE, STROKE + .26)); val open = OPEN(seg(t, GLASS, GLASS + .66)); val drift = lerp(0.0, 10 * k, seg(t, 1.7, 2.3))
        val head = lerp(-long, long, s)
        var top = if (t > GLASS) off + drift + lerp(-14 * k, 0.0, spring(t - GLASS, 1.7, .6)) else off - 14 * k
        var deep = lerp(4.2 * k * min(1.0, s * 1.5), far, open); var mid = (head - long) / 2; var half = (head + long) / 2
        if (ga > 0) {
            half = glide(long, 25.5 * ws, ga); mid = markU * ga; val thin = 10.5 * ws
            deep = glide(far, thin, ga); top = lerp(off + drift, markN + thin, ga)
            val lift = sin(PI * ga) * .055 * small; top += lift * CA; mid -= lift * SA
            val b = t - LAND - .07
            if (b > 0) { val hop = 11 * ws * exp(-7.5 * b) * abs(sin(2 * PI * 1.9 * b)); top += hop * CA; mid -= hop * SA }
        }
        pane.set(mid, half, top, top - 2 * deep)
        val round = if (ga > 0) ((1.18 * hd - deep) / (.95 * hd)).coerceIn(0.0, 1.0) else 0.0
        val frost = out(seg(t, GLASS + .10, GLASS + .95))
        glass.set(if (s > 0) 1.0 else 0.0, seg(ga, .40, .88), 88 * k * frost * max(r / r1, .02), 26 * k * frost * (r / r1))
        edge.set(lerp(k, k * .12, ga), 1 - seg(ga, .55, .92), out(seg(t, GLASS, GLASS + .5)) * (1 - seg(ga, 0.0, .35)), round * round * (3 - 2 * round))
        stroke.set(if (s > 0) 1 - seg(t, STROKE + .24, STROKE + .75) else 0.0, head, frost, 0.0)

        // The letters grow outward from the two i's.
        word.set(wx, wy, ws, 1.0); segmentCount = 0; arcCount = 0
        for (i in LETTERS.indices) { val from = GATHER + .56 + ORDER[i] * .07; write(LETTERS[i], out(seg(t, from, from + .52))) }
    }

    private fun write(letter: Array<Array<DoubleArray>>, progress: Double) {
        val ink = min(1.0, progress * 5).toFloat()
        for ((n, line) in letter.withIndex()) {
            val q = ((progress - n * .16) / (1 - .16 * (letter.size - 1))).coerceIn(0.0, 1.0); if (q <= 0) continue
            var left = 0.0; for (p in line) left += length(p); left *= q
            for (p in line) {
                val l = length(p); val f = (left / l).coerceIn(0.0, 1.0); if (f <= 0) break
                if (p.size == 4) {
                    val o = segmentCount * 4; segments[o] = p[0].toFloat(); segments[o + 1] = p[1].toFloat(); segments[o + 2] = lerp(p[0], p[2], f).toFloat(); segments[o + 3] = lerp(p[1], p[3], f).toFloat()
                    segmentInk[segmentCount++] = ink
                } else {
                    val end = lerp(p[3], p[4], f); val m = (p[3] + end) / 2; val a = abs(end - p[3]) / 2; val o = arcCount++ * 4
                    arcs[o] = p[0].toFloat(); arcs[o + 1] = p[1].toFloat(); arcs[o + 2] = cos(m).toFloat(); arcs[o + 3] = sin(m).toFloat()
                    arcOpenings[o] = sin(a).toFloat(); arcOpenings[o + 1] = cos(a).toFloat(); arcOpenings[o + 2] = ink; arcOpenings[o + 3] = p[2].toFloat()
                }
                left -= l
            }
        }
    }

    companion object {
        const val DOT = .10; const val RISE = .48; const val STROKE = 1.08; const val GLASS = 1.24; const val GATHER = 2.00; const val LAND = 2.98
        /** The name stands complete and still from here: the app may do its first drawing underneath. */
        const val STANDING = 3.30
        /** The picture is over and the app comes in; the sound rings on over it. */
        const val END = 3.90
        const val SEGMENTS = 19; const val ARCS = 5
        private const val SUN = 292.0; private const val NAME_WIDTH = 835.0
        private val CA = cos(Math.toRadians(40.0)); private val SA = sin(Math.toRadians(40.0))
        private val GATHER_EASE = Bezier(.46, .02, .30, 1.0); private val SWELL = Bezier(.55, .0, .15, 1.0); private val OPEN = Bezier(.50, .0, .18, 1.0)
        private val ORDER = doubleArrayOf(1.6, .8, 0.0, .5, 1.2, 2.2, 2.0, 1.0, .2)

        /** 0 for a square window, 1 for one as long as a phone (20:9) or longer. */
        private fun longness(w: Int, h: Int): Double = ((max(w, h).toDouble() / min(w, h).coerceAtLeast(1) - 1) / (2400.0 / 1080 - 1)).coerceIn(0.0, 1.0)
        /** The sun and the name keep their share of the short side, more of it the longer the window is. */
        fun sunRadius(w: Int, h: Int): Double = min(w, h).coerceAtLeast(1) * lerp(292 * 1.34 / 1600, 292 * (if (h >= w) 1.11 else 1.02) / 1080, longness(w, h))
        fun nameWidth(w: Int, h: Int): Double = min(w, h).coerceAtLeast(1) * lerp(.50, if (h >= w) .72 else 800.0 / 1080, longness(w, h))

        private val DOT_AT: Double; private val MARK_AT: Double
        /** The name as strokes of a round pen: lines (x, y, x, y) and arcs (x, y, radius, from, to). */
        private val LETTERS: List<Array<Array<DoubleArray>>>
        init {
            val top = -89.5; val bottom = -10.5; val r = 36.0; val tall = -137.5
            fun l(a: Double, b: Double, c: Double, d: Double) = doubleArrayOf(a, b, c, d)
            fun arch(x: Double) = arrayOf(l(x, bottom, x, top + r), doubleArrayOf(x + r, top + r, r, PI, 2 * PI), l(x + 2 * r, top + r, x + 2 * r, bottom))
            val out = ArrayList<Array<Array<DoubleArray>>>(); var x = 34.5
            out += arrayOf(arrayOf(l(x, -128.0, x, bottom - 26), doubleArrayOf(x + 26, bottom - 26, 26.0, PI, PI / 2), l(x + 26, bottom, x + 31, bottom)), arrayOf(l(x - 23, top, x + 31, top))); x += 75
            out += arrayOf(arrayOf(l(x, tall, x, bottom)), arch(x)); x += 122
            DOT_AT = x; out += arrayOf(arrayOf(l(x, bottom, x, top))); x += 50
            out += arrayOf(arch(x)); x += 122
            out += arrayOf(arch(x)); x += 114
            out += arrayOf(arrayOf(l(x, -47.0, x + 26, -47.0))); x += 68
            out += arrayOf(arrayOf(l(x, tall, x, bottom)), arrayOf(l(x + 58, top, x, -39.0)), arrayOf(l(x + 23, -58.0, x + 62, bottom))); x += 108
            out += arrayOf(arrayOf(l(x, tall, x, bottom)), arch(x)); x += 122
            MARK_AT = x; out += arrayOf(arrayOf(l(x, bottom, x, top)))
            LETTERS = out
        }
        private fun length(p: DoubleArray) = if (p.size == 4) hypot(p[2] - p[0], p[3] - p[1]) else abs(p[4] - p[3]) * p[2]

        private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t
        /** From [a] to [b] by even ratios, as sizes change to the eye. */
        private fun glide(a: Double, b: Double, t: Double) = a * (b / a).pow(t)
        private fun seg(t: Double, a: Double, b: Double) = ((t - a) / (b - a)).coerceIn(0.0, 1.0)
        private fun out(x: Double) = 1 - (1 - x).pow(3)
        private fun inOut(x: Double) = if (x < .5) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
        /** 0 to 1 with one soft overshoot. */
        private fun spring(t: Double, f: Double, z: Double): Double {
            if (t <= 0) return 0.0
            val w = 2 * PI * f; val wd = w * sqrt(1 - z * z); return 1 - exp(-z * w * t) * (cos(wd * t) + z * w / wd * sin(wd * t))
        }
        private fun FloatArray.set(a: Double, b: Double, c: Double, d: Double) { this[0] = a.toFloat(); this[1] = b.toFloat(); this[2] = c.toFloat(); this[3] = d.toFloat() }
    }

    private class Bezier(private val x1: Double, private val y1: Double, private val x2: Double, private val y2: Double) {
        operator fun invoke(x: Double): Double {
            if (x <= 0) return 0.0; if (x >= 1) return 1.0
            var lo = 0.0; var hi = 1.0
            repeat(30) { val m = (lo + hi) / 2; if (3 * (1 - m) * (1 - m) * m * x1 + 3 * (1 - m) * m * m * x2 + m * m * m < x) lo = m else hi = m }
            val m = (lo + hi) / 2; return 3 * (1 - m) * (1 - m) * m * y1 + 3 * (1 - m) * m * m * y2 + m * m * m
        }
    }
}
