package io.atmos.weather.widgets.game.three

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * Everything that shines lights what is round it. Fires and lamps burn on, a skill or a blow throws a
 * light that dies away, fireflies carry one along; of all of them the strongest where one looks are handed
 * to the painter each moment, and they glide in and out, so none ever switches on or off.
 */
class Lights3 {
    private class Glow(var x: Float, var y: Float, var z: Float, var reach: Float, val r: Float, val g: Float, val b: Float, val power: Float, val life: Float, val rise: Float) { var t = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var now = 0f }
    private val glows = ArrayList<Glow>(); private val shown = arrayOfNulls<Glow>(LAMPS); private var clock = 0f
    /** Lamps of the place itself, set when it is built. */
    val standing = ArrayList<Lamp>()
    fun clear() { glows.clear(); shown.fill(null) }
    /** A light of [rgb] that flares up within [rise] seconds and is gone after [life]. */
    fun flash(x: Float, y: Float, z: Float, rgb: Int, power: Float, reach: Float, life: Float, rise: Float = .03f, vx: Float = 0f, vy: Float = 0f, vz: Float = 0f) { if (glows.size > 40) glows.removeAt(0); glows += Glow(x, y, z, reach, ((rgb shr 16) and 255) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f, power, life, rise).also { it.vx = vx; it.vy = vy; it.vz = vz } }
    fun update(dt: Float, s: Scene3) { clock += dt; val it0 = glows.iterator(); while (it0.hasNext()) { val g = it0.next(); g.t += dt; if (g.t >= g.life) { it0.remove(); continue }; g.x += g.vx * dt; g.y += g.vy * dt; g.z += g.vz * dt; val fall = 1f - g.t / g.life; g.now = g.power * (if (g.t < g.rise) g.t / g.rise else 1f) * fall * fall }
        // Fires flicker, each in its own way; lamps hardly.
        var n = 0; for ((i, l) in standing.withIndex()) { if (n >= LAMPS - 2) break; val q = s.lamps[n++]; val warm = l.r > l.b * 1.6f; val f = if (warm) 1f + .10f * sin(clock * 11f + i * 2f) + .07f * sin(clock * 23f + i * 5f) + .05f * sin(clock * 5.3f + i) else 1f + .05f * sin(clock * 1.7f + i * 2f); q.x = l.x; q.y = l.y; q.z = l.z; q.reach = l.reach * (.97f + .03f * f); q.r = l.r; q.g = l.g; q.b = l.b; q.power = l.power * f }
        glows.sortByDescending { it.now * it.reach / (1f + .06f * ((it.x - s.focus[0]) * (it.x - s.focus[0]) + (it.z - s.focus[2]) * (it.z - s.focus[2]))) }
        for (g in glows) { if (n >= LAMPS) break; if (g.now < .02f) continue; val q = s.lamps[n++]; q.x = g.x; q.y = g.y; q.z = g.z; q.reach = g.reach; q.r = g.r; q.g = g.g; q.b = g.b; q.power = g.now }
        while (n < LAMPS) s.lamps[n++].power = 0f }
    companion object { const val LAMPS = 8 }
}
