package io.atmos.weather.widgets.game.three

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What falls, rolls and knocks into things: coins, stones, balls, fruit, splinters. Round bodies with
 * weight, spin, bounce and friction; they lie on the land as it really is, roll down its slopes, push each
 * other apart, are kicked by whoever walks into them, float on water and come to rest. Steps of 1/120 s, so
 * nothing falls through anything, whatever the screen's rate.
 */
class Physics3(private val most: Int = 90) {
    class Body(val kind: Int, val r: Float, val mass: Float) { var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; /** Spin round the three axes, per second. */ var wx = 0f; var wy = 0f; var wz = 0f; var bounce = .45f; var grip = 5f; var life = 9f; var age = 0f; var asleep = 0f; var flat = 1f; var wet = false; val turn = floatArrayOf(0f, 0f, 0f, 1f); var hits = 0; val alive: Boolean get() = age < life; val speed: Float get() = sqrt(vx * vx + vy * vy + vz * vz) }
    /** Somebody in the way: an upright capsule that moves as it likes. */
    class Mover { var on = false; var x = 0f; var z = 0f; var y = 0f; var r = .2f; var high = 1f; internal var px = 0f; internal var pz = 0f; internal var fresh = true; fun at(nx: Float, ny: Float, nz: Float, radius: Float, tall: Float) { if (fresh) { px = nx; pz = nz; fresh = false }; x = nx; y = ny; z = nz; r = radius; high = tall; on = true } }
    val bodies = ArrayList<Body>(); val movers = Array(4) { Mover() }; /** The height of the land; and of the water, if there is any. */ var ground: (Float, Float) -> Float = { _, _ -> 0f }; var water = -99f; var gravity = 9.2f; /** Told when something lands: where and how hard. */ var landed: ((Body, Float) -> Unit)? = null; var splashed: ((Body, Float) -> Unit)? = null
    private var owed = 0f; private val dice = Random(23)
    fun clear() { bodies.clear(); movers.forEach { it.on = false; it.fresh = true } }
    fun add(b: Body): Body { if (bodies.size >= most) bodies.removeAt(0); bodies += b; return b }
    /** [n] thrown up from one point like a handful of coins. */
    fun toss(kind: Int, n: Int, x: Float, y: Float, z: Float, r: Float, out: Float, up: Float, life: Float = 6f, bounce: Float = .45f, flat: Float = 1f, mass: Float = 1f) = repeat(n) { val a = dice.nextFloat() * 6.2832f; val s = out * (.35f + .65f * dice.nextFloat()); add(Body(kind, r * (.82f + .36f * dice.nextFloat()), mass).also { it.x = x + cos(a) * r; it.y = y; it.z = z + sin(a) * r; it.vx = cos(a) * s; it.vz = sin(a) * s; it.vy = up * (.65f + .6f * dice.nextFloat()); it.wx = (dice.nextFloat() - .5f) * 26f; it.wz = (dice.nextFloat() - .5f) * 26f; it.wy = (dice.nextFloat() - .5f) * 16f; it.life = life * (.8f + .4f * dice.nextFloat()); it.bounce = bounce; it.flat = flat }) }
    fun update(dt: Float) { owed = min(owed + dt, .05f); while (owed >= STEP) { owed -= STEP; step(STEP) }; for (m in movers) { m.px = m.x; m.pz = m.z }; bodies.removeAll { !it.alive } }
    private fun step(h: Float) { val n = bodies.size
        for (i in 0 until n) { val b = bodies[i]; b.age += h; if (b.asleep > .6f) { var near = false; for (m in movers) if (m.on && (m.x - b.x) * (m.x - b.x) + (m.z - b.z) * (m.z - b.z) < (m.r + b.r + .05f) * (m.r + b.r + .05f)) near = true; if (!near) continue; b.asleep = 0f }
            val under = b.y < water; b.vy -= gravity * h; if (under) { val deep = ((water - b.y) / (2f * b.r) + .5f).coerceIn(0f, 1f); b.vy += gravity * h * deep * (if (b.mass < 1.6f) 1.55f else .55f); val drag = exp(-h * 3.2f); b.vx *= drag; b.vy *= drag; b.vz *= drag; if (!b.wet) { b.wet = true; splashed?.invoke(b, abs(b.vy)) } } else { b.wet = false; val air = exp(-h * .12f); b.vx *= air; b.vz *= air }
            b.x += b.vx * h; b.y += b.vy * h; b.z += b.vz * h
            // The land: its slope is the way out.
            val g = ground(b.x, b.z); val foot = b.r * b.flat; if (b.y - foot < g) { val e = .06f; var nx = ground(b.x - e, b.z) - ground(b.x + e, b.z); var nz = ground(b.x, b.z - e) - ground(b.x, b.z + e); var ny = 2f * e; val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l; b.y = g + foot; val into = b.vx * nx + b.vy * ny + b.vz * nz
                if (into < 0f) { val back = if (into < -.45f) -into * b.bounce else 0f; b.vx -= nx * (into - back); b.vy -= ny * (into - back); b.vz -= nz * (into - back); if (into < -.8f) { b.hits++; landed?.invoke(b, -into) }
                    // Friction turns sliding into rolling: the spin follows the way, the way loses a little to it.
                    val slow = exp(-h * b.grip * .55f); b.vx *= slow; b.vz *= slow; val k = 1f - exp(-h * 14f); b.wx += (b.vz / b.r - b.wx) * k; b.wz += (-b.vx / b.r - b.wz) * k; b.wy *= exp(-h * 3f) }
                if (b.vx * b.vx + b.vy * b.vy + b.vz * b.vz < .006f && ny > .96f) b.asleep += h else b.asleep = 0f }
            for (m in movers) if (m.on && b.y - b.r < m.y + m.high && b.y + b.r > m.y) { val dx = b.x - m.x; val dz = b.z - m.z; val d = sqrt(dx * dx + dz * dz); val rr = m.r + b.r; if (d < rr) { val qx = if (d > 1e-4f) dx / d else 1f; val qz = if (d > 1e-4f) dz / d else 0f; b.x = m.x + qx * rr; b.z = m.z + qz * rr; val mx = (m.x - m.px) / h * .12f; val mz = (m.z - m.pz) / h * .12f; val push = (mx * qx + mz * qz).coerceIn(0f, 3.5f); val vn = b.vx * qx + b.vz * qz; if (vn < push) { b.vx += qx * (push - vn) * 1.3f; b.vz += qz * (push - vn) * 1.3f; b.vy += push * .35f }; b.asleep = 0f } }
            spin(b, h) }
        // Each other: apart, and the blow passed on by weight.
        for (i in 0 until n) { val a = bodies[i]; for (j in 0 until i) { val b = bodies[j]; if (a.asleep > .6f && b.asleep > .6f) continue; val rr = a.r + b.r; val dx = a.x - b.x; if (dx > rr || dx < -rr) continue; val dz = a.z - b.z; if (dz > rr || dz < -rr) continue; val dy = a.y - b.y; val d2 = dx * dx + dy * dy + dz * dz; if (d2 >= rr * rr || d2 < 1e-9f) continue; val d = sqrt(d2); val nx = dx / d; val ny = dy / d; val nz = dz / d; val sum = a.mass + b.mass; val over = (rr - d) * .8f; a.x += nx * over * b.mass / sum; a.y += ny * over * b.mass / sum; a.z += nz * over * b.mass / sum; b.x -= nx * over * a.mass / sum; b.y -= ny * over * a.mass / sum; b.z -= nz * over * a.mass / sum
            val v = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny + (a.vz - b.vz) * nz; if (v < 0f) { val q = -(1f + min(a.bounce, b.bounce)) * v / sum; a.vx += nx * q * b.mass; a.vy += ny * q * b.mass; a.vz += nz * q * b.mass; b.vx -= nx * q * a.mass; b.vy -= ny * q * a.mass; b.vz -= nz * q * a.mass; if (v < -.25f) { a.asleep = 0f; b.asleep = 0f } } } } }
    private fun spin(b: Body, h: Float) { val q = b.turn; val x = b.wx * h * .5f; val y = b.wy * h * .5f; val z = b.wz * h * .5f; val qx = q[0]; val qy = q[1]; val qz = q[2]; val qw = q[3]; q[0] += x * qw + y * qz - z * qy; q[1] += y * qw + z * qx - x * qz; q[2] += z * qw + x * qy - y * qx; q[3] -= x * qx + y * qy + z * qz; val l = 1f / sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]).coerceAtLeast(1e-6f); for (i in 0..3) q[i] *= l }
    companion object { const val STEP = 1f / 120f
        /** Where the body is, turned as it is turned, into the matrix of a figure; it shrinks away in its last moment. */
        fun place(b: Body, m: FloatArray, size: Float) { val q = b.turn; val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]; val k = size * smooth((b.life - b.age) / .35f) * smooth(b.age / .08f + .2f); m[0] = (1 - 2 * (y * y + z * z)) * k; m[1] = 2 * (x * y + z * w) * k; m[2] = 2 * (x * z - y * w) * k; m[3] = 0f; m[4] = 2 * (x * y - z * w) * k; m[5] = (1 - 2 * (x * x + z * z)) * k; m[6] = 2 * (y * z + x * w) * k; m[7] = 0f; m[8] = 2 * (x * z + y * w) * k; m[9] = 2 * (y * z - x * w) * k; m[10] = (1 - 2 * (x * x + y * y)) * k; m[11] = 0f; m[12] = b.x; m[13] = b.y; m[14] = b.z; m[15] = 1f } }
}

/** A weight on a spring: what is soft gives way, swings past and settles. */
class Jelly(private val stiff: Float = 210f, private val calm: Float = 11f) { var at = 0f; private var v = 0f
    fun kick(by: Float) { v += by }
    fun update(dt: Float, want: Float = 0f): Float { var left = dt.coerceAtMost(.05f); while (left > 1e-5f) { val h = min(left, 1 / 120f); v += ((want - at) * stiff - v * calm) * h; at += v * h; left -= h }; return at } }

/** Grass and flowers give way to feet, stay down for a moment and spring back past upright before they stand still. */
class Trodden { private class Step(var x: Float, var z: Float, var r: Float, var t: Float); private val steps = ArrayList<Step>(); private val lastX = FloatArray(4); private val lastZ = FloatArray(4); private val seen = BooleanArray(4)
    /** Fills [push]: six places, each x, z, reach, strength (below 0: leaning the other way). */
    fun update(dt: Float, movers: Array<Physics3.Mover>, push: FloatArray) { push.fill(0f); var n = 0
        for (i in movers.indices) { val m = movers[i]; if (!m.on) { seen[i] = false; continue }; if (n < 3) { push[n * 4] = m.x; push[n * 4 + 1] = m.z; push[n * 4 + 2] = m.r * 2.1f; push[n * 4 + 3] = if (m.y < .3f) 1f else (1f - (m.y - .3f) * 1.4f).coerceIn(0f, 1f); n++ }
            if (!seen[i]) { seen[i] = true; lastX[i] = m.x; lastZ[i] = m.z } else { val dx = m.x - lastX[i]; val dz = m.z - lastZ[i]; if (dx * dx + dz * dz > .20f * .20f) { if (m.y < .3f) { steps += Step(lastX[i], lastZ[i], m.r * 1.9f, 0f); if (steps.size > 9) steps.removeAt(0) }; lastX[i] = m.x; lastZ[i] = m.z } } }
        steps.forEach { it.t += dt }; steps.removeAll { it.t > 1.6f }; for (i in steps.indices.reversed()) { if (n >= 6) break; val s = steps[i]; push[n * 4] = s.x; push[n * 4 + 1] = s.z; push[n * 4 + 2] = s.r; push[n * 4 + 3] = exp(-s.t * 2.6f) * cos(s.t * 9f); n++ } } }

/** Rings on water: each runs outwards and dies. */
class Ripples { private val at = FloatArray(6 * 4) { -99f }; private var next = 0; fun drop(x: Float, z: Float, now: Float, strong: Float) { val o = next * 4; next = (next + 1) % 6; at[o] = x; at[o + 1] = z; at[o + 2] = now; at[o + 3] = strong }; val data: FloatArray get() = at; fun clear() = at.fill(-99f) }
