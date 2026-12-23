package io.atmos.weather.widgets.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

internal fun argb(v: Long): Int = v.toInt()
internal fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
private fun mixPart(a: Int, b: Int, k: Float, s: Int): Int = mix(((a ushr s) and 255).toFloat(), ((b ushr s) and 255).toFloat(), k).toInt().coerceIn(0, 255) shl s
internal fun mixColor(a: Int, b: Int, k: Float): Int = mixPart(a, b, k, 24) or mixPart(a, b, k, 16) or mixPart(a, b, k, 8) or mixPart(a, b, k, 0)
internal fun ease(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
internal fun easeOut(v: Float): Float { val x = 1f - v.coerceIn(0f, 1f); return 1f - x * x * x }
internal fun easeIn(v: Float): Float { val x = v.coerceIn(0f, 1f); return x * x * x }
/** Past the mark and back. */
internal fun back(v: Float, by: Float = 1.7f): Float { val x = v.coerceIn(0f, 1f) - 1f; return 1f + (by + 1f) * x * x * x + by * x * x }
internal fun wave(t: Float, period: Float, phase: Float = 0f): Float = sin((t / period + phase) * 2f * PI.toFloat())
/** A value that goes through [keys] (time, value, time, value …), eased between each two. */
internal fun keys(t: Float, vararg keys: Float): Float {
    if (t <= keys[0]) return keys[1]
    var i = 0
    while (i + 3 < keys.size) { if (t < keys[i + 2]) return mix(keys[i + 1], keys[i + 3], ease((t - keys[i]) / (keys[i + 2] - keys[i]).coerceAtLeast(1e-4f))); i += 2 }
    return keys[keys.size - 1]
}
/** A repeatable random number 0…1 for step [i] of series [k]. */
internal fun chance(i: Int, k: Int = 0): Float { var h = i * 374761393 + k * 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777216f }

/** Where every part of the buddy is, in its own 100-unit box standing on y = 88. */
internal class Rig {
    var bx = 0f; var by = 0f; var turn = 0f; var sx = 1f; var sy = 1f
    var lx = 17f; var ly = 62f; var lr = 0f; var rx = 83f; var ry = 62f; var rr = 0f
    var flx = 39f; var fly = 86f; var flr = 0f; var frx = 61f; var fry = 86f; var frr = 0f
    var fist = 0f
    fun rest(): Rig { bx = 0f; by = 0f; turn = 0f; sx = 1f; sy = 1f; lx = 17f; ly = 62f; lr = 0f; rx = 83f; ry = 62f; rr = 0f; flx = 39f; fly = 86f; flr = 0f; frx = 61f; fry = 86f; frr = 0f; fist = 0f; return this }
    fun set(o: Rig): Rig = blend(o, o, 0f)
    fun blend(a: Rig, b: Rig, k: Float): Rig {
        bx = mix(a.bx, b.bx, k); by = mix(a.by, b.by, k); turn = mix(a.turn, b.turn, k); sx = mix(a.sx, b.sx, k); sy = mix(a.sy, b.sy, k)
        lx = mix(a.lx, b.lx, k); ly = mix(a.ly, b.ly, k); lr = mix(a.lr, b.lr, k); rx = mix(a.rx, b.rx, k); ry = mix(a.ry, b.ry, k); rr = mix(a.rr, b.rr, k)
        flx = mix(a.flx, b.flx, k); fly = mix(a.fly, b.fly, k); flr = mix(a.flr, b.flr, k); frx = mix(a.frx, b.frx, k); fry = mix(a.fry, b.fry, k); frr = mix(a.frr, b.frr, k); fist = mix(a.fist, b.fist, k); return this
    }
    /** Both hands on their way round a point. */
    fun hands(x0: Float, y0: Float, x1: Float, y1: Float) { lx = x0; ly = y0; rx = x1; ry = y1 }
}

/** What the buddy can do. [length]: seconds, 0 for something that goes on. [hit]: when a blow lands. */
internal enum class Act(val length: Float, val hit: Float = 0f) {
    IDLE(0f), WALK(0f), RUN(0f), JUMP(0f), FALL(0f), LAND(.34f), READY(0f), WINDUP(0f), DASH(0f), PUNCH(.42f, .10f), CROSS(.42f, .10f), UPPER(.62f, .16f), SLAM(.70f, .20f), CAST(.95f, .55f), THROW(.55f, .26f),
    GUARD(0f), PARRY(.45f), HURT(.55f), KO(1.4f), WIN(0f), EAT(1.7f), HUG(1.2f), WAVE(1.6f), SCRUB(0f), SLEEP(0f), PET(0f), SPIN(.75f), KICK(.6f, .18f), SHIVER(0f), SIT(0f), CHEER(1.3f), TALK(1.9f), THINK(0f), LAUGH(1.5f), CRY(0f), STARTLE(.9f), NOD(1.0f), SHY(0f), POINT(1.6f)
}

internal object Acts {
    /** The pose of [act] after [t] seconds. Pure, so every action can be looked at frame by frame. */
    fun pose(act: Act, t: Float, r: Rig) {
        r.rest(); val pi = PI.toFloat()
        when (act) {
            Act.IDLE -> { val b = wave(t, 2.4f); r.by = b * 1.1f; r.sy = 1f - b * .014f; r.sx = 1f + b * .012f; r.ly += wave(t, 2.4f, -.14f) * 1.8f; r.ry += wave(t, 2.4f, -.20f) * 1.8f; r.lx += b * .5f; r.rx -= b * .5f }
            Act.READY -> { val b = wave(t, .92f); r.by = 1.4f + b * 1.5f; r.sy = .965f - b * .022f; r.sx = 1.03f + b * .018f; r.turn = 3f; r.hands(27f, 63f + wave(t, .92f, -.12f) * 1.8f, 82f, 57f + wave(t, .92f, -.2f) * 2f); r.fist = 1f; r.flx = 34f; r.frx = 66f }
            Act.WALK -> { val c = t / .72f * 2f * pi; r.by = -abs(sin(c)) * 3.4f; r.turn = 3f + sin(c * 2f) * .8f; r.sy = 1f + abs(sin(c)) * .03f; r.sx = 2f - r.sy
                r.flx = 44f + cos(c) * 13f; r.fly = 86f - max(0f, -sin(c)) * 8f; r.flr = -max(0f, -sin(c)) * 22f; r.frx = 56f - cos(c) * 13f; r.fry = 86f - max(0f, sin(c)) * 8f; r.frr = -max(0f, sin(c)) * 22f
                r.lx = 18f - cos(c) * 8f; r.ly = 61f - abs(cos(c)) * 3f; r.rx = 82f + cos(c) * 6f; r.ry = 61f - abs(cos(c)) * 3f }
            Act.RUN -> { val c = t / .44f * 2f * pi; r.by = -abs(sin(c)) * 7f; r.turn = 11f; r.sy = .98f + abs(sin(c)) * .07f; r.sx = 2f - r.sy; r.fist = 1f
                r.flx = 46f + cos(c) * 21f; r.fly = 86f - max(0f, -sin(c)) * 17f; r.flr = -cos(c) * 26f - 8f; r.frx = 54f - cos(c) * 21f; r.fry = 86f - max(0f, sin(c)) * 17f; r.frr = cos(c) * 26f - 8f
                r.lx = 26f - cos(c) * 19f; r.ly = 60f - sin(c) * 6f; r.rx = 76f + cos(c) * 17f; r.ry = 58f + sin(c) * 6f }
            Act.JUMP -> { r.sy = 1.13f; r.sx = .90f; r.by = -2f; r.turn = 5f; r.hands(19f, 38f, 82f, 34f); r.flx = 37f; r.fly = 81f; r.flr = 24f; r.frx = 59f; r.fry = 76f; r.frr = 30f; r.fist = 1f }
            Act.FALL -> { r.sy = 1.06f; r.sx = .95f; r.turn = -3f; r.hands(11f, 40f + wave(t, .16f) * 3f, 89f, 38f - wave(t, .16f) * 3f); r.flx = 35f; r.fly = 78f; r.flr = -18f; r.frx = 64f; r.fry = 80f; r.frr = -10f }
            Act.LAND -> { val k = keys(t, 0f, 1f, .05f, 1.25f, .17f, -.35f, .26f, .12f, .34f, 0f); r.sy = 1f - .20f * k; r.sx = 1f + .17f * k; r.by = 7f * max(0f, k); r.lx = 17f - 7f * k; r.rx = 83f + 7f * k; r.ly = 62f + 7f * k; r.ry = 62f + 7f * k; r.flx = 39f - 5f * k; r.frx = 61f + 5f * k }
            Act.WINDUP -> { val k = back(t / .26f, 1.2f); val s = if (t > .2f) wave(t, .07f) * .7f else 0f; r.bx = -9f * k + s; r.by = 5f * k; r.turn = -13f * k; r.sy = 1f - .13f * k; r.sx = 1f + .09f * k; r.hands(mix(17f, 22f, k), mix(62f, 66f, k), mix(83f, 24f, k) + s, mix(62f, 50f, k)); r.rr = -40f * k; r.fist = 1f; r.flx = 39f - 7f * k; r.frx = 61f + 6f * k }
            Act.DASH -> { r.turn = 19f; r.sx = 1.20f; r.sy = .87f; r.by = -4f; r.hands(8f, 57f, 101f, 52f); r.fist = 1f; r.flx = 14f; r.fly = 79f + wave(t, .1f) * 2f; r.flr = 48f; r.frx = 26f; r.fry = 86f - wave(t, .1f) * 2f; r.frr = 40f }
            Act.PUNCH, Act.CROSS -> { val left = act == Act.CROSS; val out = keys(t, 0f, 0f, .07f, -.28f, .10f, 1f, .19f, .94f, .42f, 0f); r.bx = 8f * out; r.turn = (if (left) 15f else 11f) * out; r.sx = 1f + .09f * out; r.sy = 1f - .06f * out; r.fist = 1f
                val x = mix(80f, 112f, out); val y = mix(58f, 48f, out); if (left) { r.lx = mix(22f, 112f, max(0f, out)); r.ly = mix(62f, 49f, max(0f, out)); r.rx = mix(82f, 58f, out); r.ry = mix(58f, 64f, out) } else { r.rx = x; r.ry = y; r.lx = mix(27f, 14f, out); r.ly = 62f }
                r.flx = 34f - 5f * out; r.frx = 66f + 7f * out }
            Act.UPPER -> { val up = keys(t, 0f, 0f, .11f, -1f, .17f, 1f, .33f, .9f, .62f, 0f); val k = max(0f, up); val d = max(0f, -up); r.by = 9f * d - 24f * k; r.sy = 1f - .20f * d + .16f * k; r.sx = 1f + .15f * d - .09f * k; r.turn = -7f * d + 4f * k; r.rx = mix(82f, 88f, k) - 8f * d; r.ry = mix(58f, 13f, k) + 22f * d; r.lx = 22f - 5f * k; r.ly = 62f + 7f * k; r.fist = 1f; r.fly = 86f - 5f * k; r.fry = 86f - 11f * k; r.frr = 30f * k; r.flr = 20f * k }
            Act.SLAM -> { val a = keys(t, 0f, 0f, .15f, -1f, .205f, 1f, .36f, .95f, .70f, 0f); val u = max(0f, -a); val k = max(0f, a); r.by = -26f * u + 7f * k; r.sy = 1f + .13f * u - .18f * k; r.sx = 1f - .09f * u + .16f * k; r.turn = -17f * u + 16f * k
                r.hands(mix(24f, 34f, u) + 52f * k, mix(60f, 8f, u) + 22f * k, mix(82f, 58f, u) + 24f * k, mix(58f, 6f, u) + 22f * k); r.fist = 1f; r.fly = 86f - 15f * u; r.fry = 86f - 19f * u }
            Act.CAST -> { val k = keys(t, 0f, 0f, .30f, 1f, .52f, 1.1f, .58f, .25f, .95f, 0f); val go = keys(t, .50f, 0f, .56f, 1f, .72f, .9f, .95f, 0f); val c = t * 9f; r.by = -13f * k; r.sy = 1f + .05f * k; r.turn = -5f * k + 11f * go
                r.lx = mix(17f, 31f, k) + cos(c) * 7f * k + 62f * go; r.ly = mix(62f, 13f, k) + sin(c) * 5f * k + 38f * go; r.rx = mix(83f, 70f, k) - cos(c) * 7f * k + 36f * go; r.ry = mix(62f, 11f, k) - sin(c) * 5f * k + 34f * go; r.fly = 86f - 8f * k; r.fry = 86f - 5f * k; r.flr = 18f * k; r.frr = 12f * k }
            Act.THROW -> { val a = keys(t, 0f, 0f, .17f, -1f, .26f, 1f, .38f, .8f, .55f, 0f); val u = max(0f, -a); val k = max(0f, a); r.turn = -12f * u + 13f * k; r.bx = -4f * u + 6f * k; r.rx = mix(83f, 16f, u) + 24f * k; r.ry = mix(62f, 34f, u) - 18f * k; r.sy = 1f - .06f * u; r.lx = 17f + 12f * u; r.frx = 61f + 6f * k }
            Act.GUARD -> { val k = back(t / .13f, 2f); r.sy = 1f - .09f * k; r.sx = 1f + .05f * k; r.by = 4f * k; r.bx = -4f * k; r.turn = -5f * k; r.hands(mix(17f, 82f, k), mix(62f, 62f, k), mix(83f, 89f, k), mix(62f, 45f, k)); r.fist = 1f; r.flx = 39f - 6f * k; r.frx = 61f + 3f * k }
            Act.PARRY -> { val k = keys(t, 0f, 0f, .045f, 1f, .16f, .9f, .45f, 0f); r.turn = 9f * k; r.bx = 5f * k; r.sx = 1f + .06f * k; r.hands(mix(17f, 66f, k), mix(62f, 66f, k), mix(83f, 108f, k), mix(62f, 26f, k)); r.rr = 60f * k; r.fist = 1f }
            Act.HURT -> { val k = keys(t, 0f, 0f, .035f, 1f, .15f, .8f, .55f, 0f); r.bx = -13f * k; r.turn = -17f * k; r.sx = 1f - .13f * k; r.sy = 1f + .08f * k; r.hands(17f + 16f * k, 62f - 23f * k, 83f + 13f * k, 62f - 12f * k); r.flx = 39f + 7f * k; r.frx = 61f + 9f * k; r.frr = -28f * k; r.fry = 86f - 7f * k }
            Act.KO -> { val k = easeIn(t / .38f); val b = keys(t, .38f, 0f, .47f, 1f, .57f, 0f, .64f, .3f, .7f, 0f); r.turn = -84f * k; r.bx = -15f * k; r.by = 27f * k - 9f * b; r.sy = 1f - .06f * k; r.hands(17f + 13f * k, 62f - 2f * k, 83f - 22f * k, 62f - 7f * k); r.flx = 39f + 34f * k; r.fly = 86f - 6f * k; r.frx = 61f + 14f * k; r.fry = 86f }
            Act.WIN -> { val u = (t % .84f) / .84f; val h = if (u < .2f) 0f else sin((u - .2f) / .8f * pi); val q = if (u < .2f) sin(u / .2f * pi) else 0f; r.by = -23f * h + 6f * q; r.sy = 1f - .16f * q + .07f * h; r.sx = 1f + .13f * q - .04f * h; r.turn = wave(t, 1.68f) * 8f * h; r.hands(17f + 5f * h, 62f - 46f * h + 5f * q, 83f - 5f * h, 62f - 48f * h + 5f * q); r.fist = 1f; r.fly = 86f - 10f * h; r.fry = 86f - 14f * h; r.flr = 24f * h; r.frr = -22f * h }
            Act.CHEER -> { val k = keys(t, 0f, 0f, .12f, -.5f, .28f, 1f, 1.0f, 1f, 1.3f, 0f); val u = max(0f, k); r.by = 5f * max(0f, -k) - 9f * u * abs(wave(t, .5f)); r.hands(17f + 4f * u, 62f - 45f * u, 83f - 4f * u, 62f - 45f * u + wave(t, .25f) * 3f * u); r.sy = 1f + .05f * u; r.fist = 1f }
            Act.EAT -> { val k = keys(t, 0f, 0f, .22f, 1f, 1.42f, 1f, 1.7f, 0f); val m = if (t in .25f..1.4f) abs(sin(t * 15f)) else 0f; r.hands(mix(17f, 39f, k), mix(62f, 68f, k) - m * 2f, mix(83f, 62f, k), mix(62f, 68f, k) - m * 2f); r.sy = 1f - .05f * m; r.sx = 1f + .04f * m; r.turn = wave(t, .7f) * 3f * k }
            Act.HUG -> { val k = keys(t, 0f, 0f, .2f, 1.1f, .35f, 1f, .92f, 1f, 1.2f, 0f); r.hands(mix(17f, 34f, k), 62f + 2f * k, mix(83f, 66f, k), 62f + 2f * k); r.sy = 1f - .07f * k; r.sx = 1f + .05f * k; r.turn = wave(t, .9f) * 6f * k; r.by = 2f * k }
            Act.WAVE -> { val k = keys(t, 0f, 0f, .22f, 1f, 1.35f, 1f, 1.6f, 0f); r.rx = 83f + 6f * k + wave(t, .34f) * 7f * k; r.ry = 62f - 41f * k; r.rr = wave(t, .34f) * 26f * k; r.turn = -5f * k; r.by = -abs(wave(t, .68f)) * 3f * k }
            Act.SCRUB -> { r.by = wave(t, .5f) * 1.6f; r.turn = wave(t, .9f) * 4f; r.sx = 1f + wave(t, .45f) * .022f; r.sy = 2f - r.sx; r.hands(23f, 47f + wave(t, .4f) * 5f, 77f, 47f - wave(t, .4f) * 5f) }
            Act.PET -> { val b = wave(t, .85f); r.sy = .955f + b * .012f; r.sx = 1.04f - b * .01f; r.by = 2.4f; r.turn = wave(t, 1.7f) * 5.5f; r.hands(31f, 67f + b, 69f, 67f - b) }
            Act.SLEEP -> { val b = wave(t, 3.8f); r.by = 11f - b * .8f; r.sy = .91f + b * .024f; r.sx = 1.06f - b * .016f; r.hands(27f, 78f - b, 73f, 78f - b); r.flx = 32f; r.frx = 68f; r.fly = 87f; r.fry = 87f; r.turn = 3f }
            Act.SPIN -> { val k = ease(t / .75f); r.turn = 360f * k; r.by = -30f * sin(k * pi); r.hands(27f, 57f, 73f, 57f); r.fist = 1f; r.sx = 1f - .06f * sin(k * pi); r.fly = 86f - 15f * sin(k * pi); r.fry = r.fly }
            Act.KICK -> { val a = keys(t, 0f, 0f, .12f, -1f, .18f, 1f, .32f, .8f, .6f, 0f); val u = max(0f, -a); val k = max(0f, a); r.turn = 9f * u - 15f * k; r.frx = 61f - 23f * u + 43f * k; r.fry = 86f - 5f * u - 26f * k; r.frr = 40f * u - 52f * k; r.hands(17f - 4f * k, 62f - 17f * k, 83f - 7f * k, 62f - 9f * k); r.by = -3f * k }
            Act.TALK -> { val k = keys(t, 0f, 0f, .2f, 1f, 1.6f, 1f, 1.9f, 0f); val b = wave(t, .62f); r.hands(17f + 3f * k + b * 3f * k, 62f - 6f * k - b * 4f * k, 83f - 2f * k + b * 5f * k, 62f - 13f * k + b * 6f * k); r.turn = b * 4f * k; r.by = -abs(wave(t, .62f)) * 2.4f * k; r.sy = 1f + .02f * b * k; r.rr = b * 16f * k }
            Act.THINK -> { val b = wave(t, 2.6f); r.turn = 7f + b * 1.6f; r.hands(27f, 69f, 62f, 58f + b); r.sy = 1f - b * .012f; r.sx = 1f + b * .01f; r.by = b * .8f }
            Act.LAUGH -> { val k = keys(t, 0f, 0f, .12f, 1f, 1.25f, 1f, 1.5f, 0f); val b = abs(wave(t, .26f)); r.by = -3.4f * b * k; r.sy = 1f - .06f * b * k; r.sx = 1f + .05f * b * k; r.turn = -7f * k; r.hands(17f + 17f * k, 62f + 5f * k, 83f - 17f * k, 62f + 5f * k); r.flr = -10f * b * k; r.fly = 86f - 4f * b * k }
            Act.CRY -> { val b = wave(t, .30f); r.by = 4f + b * .7f; r.sy = .95f + b * .012f; r.turn = wave(t, 2.1f) * 3f; r.hands(36f, 50f + b, 64f, 50f - b); r.fist = 1f }
            Act.STARTLE -> { val k = keys(t, 0f, 0f, .07f, 1f, .30f, .9f, .9f, 0f); r.by = -13f * keys(t, 0f, 0f, .10f, 1f, .24f, 0f); r.sy = 1f + .13f * k; r.sx = 1f - .08f * k; r.bx = -4f * k; r.turn = -6f * k; r.hands(17f - 6f * k, 62f - 27f * k, 83f + 6f * k, 62f - 27f * k); r.flx = 39f - 4f * k; r.frx = 61f + 4f * k }
            Act.NOD -> { val b = keys(t, 0f, 0f, .16f, 1f, .32f, 0f, .48f, 1f, .66f, 0f, 1f, 0f); r.by = 4.5f * b; r.sy = 1f - .07f * b; r.sx = 1f + .04f * b; r.turn = 2f * b }
            Act.SHY -> { val b = wave(t, 1.5f); r.turn = 8f + b * 2f; r.hands(43f + b, 66f, 57f + b, 66f); r.sy = .97f; r.by = 1.5f; r.flx = 43f; r.frx = 57f + b * 2f; r.frr = 14f }
            Act.POINT -> { val k = keys(t, 0f, 0f, .16f, 1.12f, .28f, 1f, 1.35f, 1f, 1.6f, 0f); r.rx = 83f + 18f * k; r.ry = 62f - 22f * k; r.rr = -30f * k; r.lx = 17f + 3f * k; r.turn = 7f * k; r.by = -2f * k }
            Act.SHIVER -> { val s = wave(t, .075f); r.bx = s * .9f; r.sy = .95f; r.sx = 1.02f; r.by = 3f; r.hands(33f + s, 66f, 67f + s, 66f) }
            Act.SIT -> { val b = wave(t, 2.8f); r.by = 9f + b * .5f; r.sy = .97f - b * .01f; r.hands(23f, 75f + b * .6f, 77f, 75f + b * .6f); r.flx = 33f; r.frx = 67f; r.flr = -28f; r.frr = 28f }
        }
    }
    /** Actions that go straight into the next one without softening its first moment. */
    fun sharp(a: Act) = a == Act.HURT || a == Act.PARRY || a == Act.LAND || a == Act.GUARD
}

