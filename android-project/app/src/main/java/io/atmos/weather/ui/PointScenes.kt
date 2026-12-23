package io.atmos.weather.ui

import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private const val TAU = (2 * PI).toFloat()
private fun smooth(a: Float, b: Float, x: Float) = PointGrid.smooth(a, b, x)
private fun bell(x: Float) = PointGrid.bell(x)

/** The stories the fields tell. Each is a formula of time, so it looks the same on every phone and at every refresh rate. */
internal object PointScenes {

    /** How far every point is from a place of the screen, along the ground. */
    private fun distances(g: PointGrid, u: Float, v: Float): FloatArray { val cx = g.groundX(u, v); val cy = g.groundY(v); return FloatArray(g.size) { i -> val dx = g.x[i] - cx; val dy = g.y[i] - cy; sqrt(dx * dx + dy * dy) } }

    /**
     * Signs that rise out of the sheet one after another: a wave leaves the middle, the old sign
     * sinks as it passes and the next one stands behind it.
     */
    class Signs(g: PointGrid, masks: List<PointMask>, private val inks: List<Color>, private val each: Float, private val cu: Float = .5f, private val cv: Float = .54f, tall: Float = .60f, private val first: Float = .15f) : PointScene {
        private val on = masks.map { it.on(g, cu, cv, tall) }; private val far = distances(g, cu, cv); private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        private val n = masks.size
        override fun PointFrame.frame(t: Float) {
            val s = max(0f, t - first) / each; val at = floor(s).toInt(); val u = (s - at) * each; val now = at % n; val before = (at + n - 1) % n; val started = t > first
            val front = u * .78f; val ink = inks[now % inks.size]; val old = inks[before % inks.size]
            if (started) {
                pool(cu, cv + .04f, .34f, .75f, ink)
                wave(cx, cy, front, .085f, .75f * exp(-u * 1.1f) * smooth(.10f, .22f, front), ink, up = .55f)
                wave(cx, cy, front - .20f, .06f, .36f * exp(-u * 1.0f) * smooth(.12f, .24f, front - .20f), ink, up = .4f)
            }
            val new = on[now]; val gone = on[before]
            for (i in 0 until grid.size) {
                val a = new[i]; val b = gone[i]; if (a <= 0f && b <= 0f) continue
                // The front opens the new sign and closes the one before it.
                val open = if (started) smooth(0f, .16f, front - far[i] * .62f + .02f) else 0f
                val breathe = 1f + .10f * sin(t * 1.9f - far[i] * 9f)
                if (a > 0f) add(i, a * open, a * open * (.62f + .26f * exp(-u * 2.2f)) * breathe, ink)
                if (b > 0f && (at > 0)) { val left = b * (1f - open); if (left > 0f) add(i, left, left * .62f * breathe, old) }
            }
        }
    }

    /** One sign that stays, with soft rings leaving it every [every] seconds; [beat] knocks it a little higher each time. */
    class Sign(g: PointGrid, mask: PointMask, private val ink: () -> Color, private val every: Float = 2.6f, private val cu: Float = .5f, private val cv: Float = .54f, tall: Float = .60f, private val beat: Float = .35f, private val rings: Float = .55f) : PointScene {
        private val on = mask.on(g, cu, cv, tall); private val far = distances(g, cu, cv); private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        override fun PointFrame.frame(t: Float) {
            val c = ink(); val u = t % every; val open = min(1f, t * 1.4f); pool(cu, cv + .04f, .34f, .7f * open, c)
            // The rings are born at the edge of the sign, so they never blur it.
            wave(cx, cy, .19f + u * .46f, .075f, rings * exp(-u * 1.2f) * smooth(0f, .25f, u), c, up = .6f); wave(cx, cy, .19f + (u + every) * .46f, .075f, rings * exp(-(u + every) * 1.2f), c, up = .6f)
            for (i in 0 until grid.size) { val a = on[i]; if (a > 0f) { val k = a * smooth(0f, .2f, t * .7f - far[i] * .6f + .05f); add(i, k, k * (.60f + beat * exp(-u * 4.2f) + .06f * sin(t * 1.9f - far[i] * 9f)), c) } }
        }
    }

    /** Colours sweeping out in rings, one after another: choosing a theme. */
    class Palette(g: PointGrid, private val inks: List<Color>, private val mine: Color) : PointScene {
        private val far = distances(g, .5f, .60f)
        override fun PointFrame.frame(t: Float) {
            val step = .235f; val front = t * .25f; pool(.5f, .60f, .5f, .5f, inks[floor(max(0f, front) / step).toInt() % inks.size])
            for (i in 0 until grid.size) {
                val u = front - far[i]; if (u <= 0f) continue
                val band = floor(u / step).toInt(); val f = u / step - band
                // Near the middle the chosen colour comes through between the others.
                val c = if (band % inks.size == 0) mine else inks[band % inks.size]
                val crest = bell((f - .16f) / .20f) + bell((f - 1.16f) / .20f)
                add(i, .30f + .70f * crest, crest * .85f, c)
            }
        }
    }

    /** Sound as land: every row is what was heard a moment before the one in front of it. */
    class Music(g: PointGrid, private val low: Color, private val mid: Color, private val high: Color, private val loud: () -> Float = { 1f }) : PointScene {
        private val at = floatArrayOf(-.40f, -.26f, -.12f, .02f, .16f, .30f, .42f); private val rate = floatArrayOf(1.66f, 2.5f, 3.33f, 1.66f, 4.1f, 5.0f, 6.6f)
        private val bumps = Array(at.size) { b -> FloatArray(g.size) { i -> bell((g.x[i] * .92f - at[b]) / .075f) } }
        private val level = FloatArray(at.size)
        override fun PointFrame.frame(t: Float) {
            val on = loud() * min(1f, t); pool(.24f, .66f, .34f, .5f, low); pool(.76f, .60f, .34f, .45f, high)
            val rows = grid.rows; val cols = grid.cols
            for (r in 0 until rows) {
                val gy = grid.y[r * cols]; val then = t - gy * 1.5f; val fade = 1f - .55f * smooth(0f, 1.1f, gy)
                for (b in at.indices) {
                    val p = then * rate[b] * .5f; val hit = p - floor(p); val beat = exp(-hit * 3.4f) * (.55f + .45f * sin(then * .7f + b * 1.9f)); level[b] = (.16f + .84f * abs(beat)) * fade * on
                }
                for (c in 0 until cols) {
                    val i = r * cols + c; if (grid.shown[i] <= .01f) continue
                    var h = 0f; for (b in at.indices) h += bumps[b][i] * level[b]
                    if (h < .02f) continue
                    val x = (grid.x[i] + .5f).coerceIn(0f, 1f); val a = if (x < .5f) low else mid; val z = if (x < .5f) mid else high; val f = if (x < .5f) x * 2f else x * 2f - 1f
                    val k = min(1f, h * 1.15f); add(i, k, h * 1.25f, a.red + (z.red - a.red) * f, a.green + (z.green - a.green) * f, a.blue + (z.blue - a.blue) * f)
                }
            }
        }
    }

    /** Swell coming in, higher with [height] (metres); its crests catch the light. */
    class Sea(private val g: PointGrid, private val deep: Color, private val crest: Color, private val height: () -> Float) : PointScene {
        override fun PointFrame.frame(t: Float) {
            val m = (.35f + height() * .22f).coerceIn(.35f, 1.15f); val open = min(1f, t * 1.2f)
            for (i in 0 until g.size) {
                if (g.shown[i] <= .01f) continue
                val x = g.x[i]; val y = g.y[i]
                val a = sin(y * 13f + t * 1.7f + x * 2.2f); val b = sin(y * 22f + t * 2.6f - x * 5f + 1.3f); val c = sin(x * 9f - t * .9f + y * 4f)
                val h = (.5f + .5f * (a * .62f + b * .22f + c * .16f)); val top = h * h
                add(i, .16f + .84f * top, top * m * open, deep.red + (crest.red - deep.red) * top, deep.green + (crest.green - deep.green) * top, deep.blue + (crest.blue - deep.blue) * top)
            }
        }
    }

    /** Arms of cloud turning round an eye. */
    class Storm(private val g: PointGrid, private val ink: Color, private val cu: Float, private val cv: Float, private val speed: Float = 1f) : PointScene {
        private val far = distances(g, cu, cv); private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        private val turn = FloatArray(g.size) { atan2(g.y[it] - cy, g.x[it] - cx) }
        override fun PointFrame.frame(t: Float) {
            val open = min(1f, t * .9f); pool(cu, cv, .30f, .8f, ink)
            for (i in 0 until g.size) {
                val d = far[i]; if (d > .62f) continue
                val arm = .5f + .5f * cos(2f * (turn[i] + 5.2f * d * 1.6f) - t * 1.5f * speed); val body = smooth(.62f, .16f, d) * smooth(.025f, .075f, d)
                val wall = bell((d - .095f) / .035f); val k = min(1f, arm * arm * body + wall * .9f) * open; add(i, k, k * (.35f + .65f * smooth(.5f, .08f, d)), ink)
            }
        }
    }

    /** Shells opening one after another over the sheet: a bright heart, rays running outwards, sparks that fall back. */
    class Fireworks(private val g: PointGrid, private val inks: List<Color>) : PointScene {
        private val spots = arrayOf(floatArrayOf(.28f, .62f, .30f), floatArrayOf(.72f, .52f, .34f), floatArrayOf(.50f, .80f, .32f), floatArrayOf(.16f, .40f, .36f), floatArrayOf(.86f, .76f, .28f), floatArrayOf(.48f, .42f, .36f))
        private val far = Array(spots.size) { distances(g, spots[it][0], spots[it][1]) }
        private val rays = Array(spots.size) { k -> val cx = g.groundX(spots[k][0], spots[k][1]); val cy = g.groundY(spots[k][1]); FloatArray(g.size) { i -> val c = .5f + .5f * cos(atan2(g.y[i] - cy, g.x[i] - cx) * 12f + k); c * c } }
        override fun PointFrame.frame(t: Float) {
            val gap = .78f; val life = 2.3f; val now = floor(t / gap).toInt()
            for (n in max(0, now - 3)..now) {
                val k = n % spots.size; val s = spots[k]; val c = inks[n % inks.size]; val u = t - n * gap; if (u > life) continue
                val reach = s[2] * (1f - exp(-3.2f * u)); val fade = (1f - u / life).let { it * it }; val d = far[k]; val ray = rays[k]
                pool(s[0], s[1], s[2] * 1.05f, 1.2f * exp(-u * 2.4f), c)
                for (i in 0 until g.size) {
                    val r = d[i]; if (r > reach + .06f) continue
                    val head = bell((r - reach) / .030f); val tail = smooth(reach * .15f, reach, r) * (if (r < reach) 1f else 0f) * ray[i]; val heart = bell(r / .045f) * exp(-u * 5f)
                    val spark = .78f + .22f * sin(i * 12.9f + u * 22f); val lit = min(1f, head * (.45f + .55f * ray[i]) + .85f * tail + heart) * fade * spark
                    add(i, lit, lit * (.35f + 1.1f * exp(-u * 1.6f)), c)
                }
            }
        }
    }

    /** A ring that fills like a clock face round a sign; when it is full a wave leaves it and it starts again. */
    class Round(private val g: PointGrid, mask: PointMask?, private val ink: Color, private val done: Color, private val loop: Float, private val cu: Float = .5f, private val cv: Float = .52f, private val radius: Float = .36f, private val progress: (() -> Float)? = null) : PointScene {
        private val aspect = g.height / g.width; private val on = mask?.on(g, cu, cv, .34f, .30f); private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        private val away = FloatArray(g.size); private val turn = FloatArray(g.size)
        init { for (i in 0 until g.size) { val dx = g.u[i] - cu; val dy = (g.v[i] - cv) * aspect; away[i] = sqrt(dx * dx + dy * dy) / (radius * aspect); val a = atan2(dx, -dy) / TAU; turn[i] = if (a < 0f) a + 1f else a } }
        override fun PointFrame.frame(t: Float) {
            val s = t / loop; val u = s - floor(s); val share = progress?.invoke() ?: smooth(0f, .86f, u); val flash = if (progress == null && t > loop) exp(-u * loop * 1.6f) else 0f
            pool(cu, cv + .02f, .26f, .6f, ink); if (flash > .01f) wave(cx, cy, .22f + u * loop * .55f, .09f, flash * .9f, done, up = .6f)
            for (i in 0 until g.size) {
                val d = away[i]; if (d < 1.35f) {
                    val band = smooth(.30f, .62f, bell((d - 1f) / .115f))
                    if (band > .02f) { val full = turn[i] <= share || flash > .5f; val head = bell((turn[i] - share) / .035f) * (if (share in .01f..0.99f) 1f else 0f); add(i, band * (if (full) 1f else .20f), band * (if (full) .42f + .5f * head else 0f), if (flash > .25f) done else ink) }
                }
                val a = on?.get(i) ?: 0f; if (a > 0f) add(i, a, a * .55f * (1f + .10f * sin(t * 1.9f - d * 3f)), ink)
            }
        }
    }

    /** A sign checked by a line of light that passes from side to side, turning it from [ink] to [good]. */
    class Scan(private val g: PointGrid, mask: PointMask, private val ink: Color, private val good: Color) : PointScene {
        private val on = mask.on(g, .5f, .54f, .62f); private val cx = g.groundX(.5f, .54f); private val cy = g.groundY(.54f)
        override fun PointFrame.frame(t: Float) {
            val loop = 4.4f; val u = t % loop; val line = -.06f + u / 1.5f * 1.12f; val after = u - 1.45f; pool(.5f, .58f, .34f, .7f, if (after > 0f) good else ink)
            if (after > 0f) wave(cx, cy, .14f + after * .52f, .085f, .75f * exp(-after * 1.1f) * smooth(0f, .2f, after), good, up = .55f)
            for (i in 0 until g.size) {
                val x = g.u[i]; val beam = bell((x - line) / .030f) * (if (u < 1.6f) 1f else 0f); if (beam > .02f) add(i, beam * .8f, beam * .5f, good)
                val a = on[i]; if (a > 0f) { val past = smooth(0f, .04f, line - x); add(i, a * (.55f + .45f * past), a * (.40f + .30f * past), if (past > .5f) good else ink) }
            }
        }
    }

    /** Waves that lie down as [calm] goes to 1: what 減少動態效果 does. */
    class Calm(private val g: PointGrid, private val ink: Color, private val calm: () -> Float) : PointScene {
        private val far = distances(g, .30f, .58f)
        override fun PointFrame.frame(t: Float) {
            val live = 1f - calm(); pool(.30f, .58f, .36f, .6f, ink)
            for (i in 0 until g.size) { val d = far[i]; val h = (.5f + .5f * cos(d * 26f - t * 3.4f * live)) * smooth(1.05f, .1f, d); add(i, h * h * (.35f + .55f * live), h * h * .8f * live, ink) }
        }
    }

    /** A tablet lying on the sheet, its dock of four icons sliding in from [side]. */
    class Dock(private val g: PointGrid, private val side: String) : PointScene {
        private val aspect = g.height / g.width; private val cv = .5f
        // As large as fits the board with room around it: on a wide, low board (a tablet's page) its height decides.
        private val hh = min(.205f, aspect * .5f - .035f); private val k0 = hh / .205f; private val hw = .30f * k0; private val edge0 = max(.014f, 1.1f * g.cell)
        private val tiles = listOf(PointInk.blue, PointInk.orange, PointInk.green, PointInk.violet)
        override fun PointFrame.frame(t: Float) {
            val u = t % 4.6f; val k = arrive((u - .35f) / .7f) * (1f - smooth(4.15f, 4.5f, u)); pool(.5f, cv, .4f, .5f, PointInk.blue)
            for (i in 0 until g.size) {
                val x = g.u[i] - .5f; val y = (g.v[i] - cv) * aspect
                val round = .03f * k0; val qx = abs(x) - hw + round; val qy = abs(y) - hh + round; val out = sqrt(max(qx, 0f) * max(qx, 0f) + max(qy, 0f) * max(qy, 0f)) + min(max(qx, qy), 0f) - round
                val edge = smooth(.25f, .6f, bell(out / edge0)); if (edge > .04f) add(i, edge * .55f, edge * .35f, .52f, .56f, .64f)
                for (n in 0 until 4) {
                    val along = (n - 1.5f) * .082f * k0; val slide = (1f - k) * .16f * k0
                    val tx = when (side) { "left" -> -hw + .052f * k0 - slide; "right" -> hw - .052f * k0 + slide; else -> along * 1.15f }; val ty = when (side) { "top" -> -hh + .050f * k0 - slide; "bottom" -> hh - .050f * k0 + slide; else -> along }
                    val dx = abs(x - tx); val dy = abs(y - ty); val inside = (if (max(dx, dy) < .031f * k0) 1f else 0f) * k.coerceIn(0f, 1f)
                    if (inside > .02f) add(i, inside * (.90f + .10f * sin(t * 2.4f - n * .9f)), 0f, tiles[n])
                }
            }
        }
    }

    /** What an update is doing: rings while it works, the number filling as it downloads, a wave when it is done. */
    class Update(private val g: PointGrid, number: PointMask, private val ink: () -> Color, private val busy: () -> Float, private val share: () -> Float) : PointScene {
        private val on = number.on(g, .5f, .53f, .50f, .66f); private val far = distances(g, .5f, .53f); private val cx = g.groundX(.5f, .53f); private val cy = g.groundY(.53f)
        override fun PointFrame.frame(t: Float) {
            val c = ink(); val b = busy(); val p = share(); pool(.5f, .57f, .36f, .75f, c)
            val gap = 1.15f; val u = t % gap; for (n in 0..2) { val a = u + n * gap; wave(cx, cy, .27f + a * .36f, .06f, (.16f + .50f * b) * exp(-a * .95f) * smooth(0f, .3f, a), c, up = .5f) }
            for (i in 0 until g.size) {
                val a = on[i]; if (a <= 0f) continue
                val open = smooth(0f, .2f, t * .8f - far[i] * .6f + .05f); val x = (g.u[i] - .17f) / .66f
                val full = if (p < 0f) 1f else smooth(.05f, -.02f, x - p); val head = if (p in 0f..1f) bell((x - p) / .06f) else 0f
                add(i, a * open * (.26f + .74f * full), a * open * (.22f + .42f * full + .4f * head + .05f * sin(t * 2f - far[i] * 9f)), c)
            }
        }
    }

    /** A sun coming over the far edge, its light running down the sheet. */
    class Dawn(private val g: PointGrid, private val warm: Color, private val cool: Color, private val cu: Float = .86f, private val cv: Float = .24f) : PointScene {
        private val far = distances(g, cu, cv); private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        override fun PointFrame.frame(t: Float) {
            val open = smooth(0f, 1.6f, t); pool(cu, cv, .42f, .9f * open, warm); pool(cu - .3f, cv + .5f, .4f, .35f * open, cool)
            val gap = 2.2f; val u = t % gap; for (n in 0..2) { val a = u + n * gap; wave(cx, cy, .08f + a * .26f, .11f, .62f * exp(-a * .5f), if (n == 2) cool else warm, up = .6f) }
            for (i in 0 until g.size) { val d = far[i]; val k = smooth(.17f, .09f, d) * open; if (k > .01f) add(i, k, k * (.65f + .05f * sin(t * 1.7f)), warm) }
        }
    }

    /** Two beats and a rest, running out from ([cu], [cv]). */
    class Heartbeat(private val g: PointGrid, private val ink: () -> Color, private val cu: Float = .5f, private val cv: Float = .6f, private val every: Float = 1.7f, private val power: Float = .85f, private val from: Float = .06f) : PointScene {
        private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        override fun PointFrame.frame(t: Float) {
            val c = ink(); val u = t % every; val beat = exp(-u * 5f) + .6f * (if (u > .2f) exp(-(u - .2f) * 5f) else 0f); pool(cu, cv, .40f, .55f + .45f * min(1f, beat), c)
            for (n in 0..2) { val a = u + n * every; wave(cx, cy, from + a * .40f, .085f, power * exp(-a * .95f), c, up = .8f); if (a > .2f) wave(cx, cy, from + (a - .2f) * .40f, .06f, power * .55f * exp(-(a - .2f) * .95f), c, up = .6f) }
        }
    }

    /** Water in a tank filled to [level]: light in the upper water, nothing above the surface, and calm behind [words] in the middle. */
    class Tank(private val g: PointGrid, words: Boolean, private val level: () -> Float) : PointScene {
        private val shown = FloatArray(g.size) { g.shown[it] * (if (words) 1f - .88f * bell((g.v[it] - .5f) / .24f) * bell((g.u[it] - .5f) / .42f) else 1f) }
        override fun PointFrame.frame(t: Float) {
            val top = 1f - level()
            for (i in 0 until g.size) {
                val under = g.v[i] - top - .02f * sin(g.u[i] * 6.28f + t * 1.96f); g.shown[i] = shown[i] * PointGrid.smooth(0f, .06f, under)
                if (g.shown[i] <= .01f) continue
                val run = .5f + .5f * sin(g.u[i] * 5.2f - g.v[i] * 6.5f + t * 1.7f + 1.3f * sin(g.u[i] * 3.1f + t * .8f)); val a = run * run * exp(-max(0f, under) * 2.4f)
                add(i, .85f * a, 0f, 1f, 1f, 1f)
            }
        }
    }

    /** A crest that sits where [at] says (0..1 across): a ball seen by the points under it. */
    class Runner(private val g: PointGrid, private val ink: Color, private val at: () -> Float) : PointScene {
        private var before = 0f
        override fun PointFrame.frame(t: Float) {
            val x = at(); val fast = (x - before).coerceIn(-.05f, .05f); before = x; val cu = .10f + .80f * x
            for (i in 0 until g.size) {
                val dx = g.u[i] - cu; val dy = (g.v[i] - .56f) * .42f
                // Longer behind than ahead while it flies.
                val w = .070f + (if (dx * fast < 0f) abs(fast) * 3.2f else 0f); val h = bell(dx / w) * bell(dy / .075f); add(i, h, h * 1.1f, ink)
                val lane = bell((g.v[i] - .56f) / .055f) * (if (g.u[i] in .06f..0.94f) .16f else 0f); add(i, lane, 0f, ink)
            }
        }
    }

    /** Quiet rings from a corner, for a card whose words matter more than its picture. */
    class Drift(private val g: PointGrid, private val ink: () -> Color, private val cu: Float = .90f, private val cv: Float = .16f) : PointScene {
        private val cx = g.groundX(cu, cv); private val cy = g.groundY(cv)
        override fun PointFrame.frame(t: Float) {
            val c = ink(); pool(cu, cv, .42f, .9f, c)
            val gap = 2.8f; val u = t % gap; for (n in 0..2) { val a = u + n * gap; wave(cx, cy, .05f + a * .20f, .10f, .70f * exp(-a * .42f), c, up = .7f) }
        }
    }
}
