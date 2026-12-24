package io.atmos.weather.widgets.game

import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.widgets.BuddyFace
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Sparks, drops, embers, dust, petals of light: one list, one pass, nothing allocated while it runs. Used by the fights, the walk and the small games. */
internal class Sparks(private val most: Int = 420) {
    enum class Kind { SPARK, GLOW, DUST, DROP, STAR, SHARD, EMBER, CONFETTI, BUBBLE, HEART, COIN }
    private val x = FloatArray(most); private val y = FloatArray(most); private val vx = FloatArray(most); private val vy = FloatArray(most); private val age = FloatArray(most); private val life = FloatArray(most); private val size = FloatArray(most); private val fall = FloatArray(most); private val drag = FloatArray(most); private val turn = FloatArray(most); private val color = IntArray(most); private val kind = arrayOfNulls<Kind>(most)
    var count = 0; private set
    private val r = java.util.Random(11)
    private fun f(a: Float, b: Float) = a + (b - a) * r.nextFloat()
    fun add(k: Kind, px: Float, py: Float, sx: Float, sy: Float, c: Int, s: Float, seconds: Float, g: Float = 0f, d: Float = 0f) { if (count >= most) return; val i = count++; kind[i] = k; x[i] = px; y[i] = py; vx[i] = sx; vy[i] = sy; color[i] = c; size[i] = s; life[i] = seconds; age[i] = 0f; fall[i] = g; drag[i] = d; turn[i] = f(0f, 6.28f) }
    /** [n] of them flying out of a point, within [spread] degrees around [angle]. */
    fun burst(k: Kind, px: Float, py: Float, n: Int, speed: Float, c: Int, s: Float, seconds: Float, angle: Float = -90f, spread: Float = 360f, g: Float = 0f, d: Float = 2f) { for (i in 0 until n) { val a = (angle + f(-spread / 2, spread / 2)) * PI.toFloat() / 180f; val v = speed * f(.35f, 1f); add(k, px, py, cos(a) * v, sin(a) * v, c, s * f(.6f, 1.25f), seconds * f(.6f, 1.1f), g, d) } }
    fun update(dt: Float) { var i = 0; while (i < count) { age[i] += dt; if (age[i] >= life[i]) { val l = --count; x[i] = x[l]; y[i] = y[l]; vx[i] = vx[l]; vy[i] = vy[l]; age[i] = age[l]; life[i] = life[l]; size[i] = size[l]; fall[i] = fall[l]; drag[i] = drag[l]; turn[i] = turn[l]; color[i] = color[l]; kind[i] = kind[l]; continue }; val q = exp(-drag[i] * dt); vx[i] *= q; vy[i] = vy[i] * q + fall[i] * dt; x[i] += vx[i] * dt; y[i] += vy[i] * dt; i++ } }
    fun draw(p: Pen) = with(p) { for (i in 0 until count) { val u = age[i] / life[i]; val k = 1f - u; val s = size[i]; val c = color[i]; val px = x[i]; val py = y[i]
        when (kind[i]!!) { Kind.SPARK -> { val v = max(1f, hypot(vx[i], vy[i])); val l = min(s * 7f, v * .035f) * k + s; faded(k) { line(px, py, px - vx[i] / v * l, py - vy[i] / v * l, s * (.35f + .65f * k), c); line(px, py, px - vx[i] / v * l * .5f, py - vy[i] / v * l * .5f, s * .45f * k, -1) } }
            Kind.GLOW -> glow(px, py, s * (1f + u), c, k); Kind.DUST -> haze(px, py, s * (1f + 1.6f * u), s * (.8f + 1.2f * u), c, k * .7f); Kind.DROP -> faded(min(1f, k * 2f)) { with(px, py, kotlin.math.atan2(vy[i], vx[i]) * 57.3f - 90f) { shape(c) { moveTo(0f, -s * 1.5f); cubicTo(s * .4f, -s * .5f, s * .8f, 0f, s * .8f, s * .3f); cubicTo(s * .8f, s * 1.2f, -s * .8f, s * 1.2f, -s * .8f, s * .3f); cubicTo(-s * .8f, 0f, -s * .4f, -s * .5f, 0f, -s * 1.5f); close() } } }
            Kind.STAR -> faded(k) { star(px, py, s * (1f - .4f * u), c, turn = turn[i] + u * 5f) }; Kind.SHARD -> faded(min(1f, k * 1.6f)) { with(px, py, (turn[i] + u * 7f) * 57.3f) { shape(c) { moveTo(-s * .5f, s * .7f); lineTo(0f, -s); lineTo(s * .55f, s * .5f); close() }; line(-s * .1f, s * .3f, 0f, -s * .7f, s * .12f, 0xB3FFFFFF.toInt()) } }
            Kind.EMBER -> { glow(px, py, s * 2.6f, c, k * .8f); dot(px, py, s * .5f * k, mixColor(c, -1, .5f)) }; Kind.CONFETTI -> faded(min(1f, k * 2f)) { with(px, py, (turn[i] + u * 9f) * 57.3f, 1f, abs(cos(turn[i] + u * 14f))) { rect(-s * .5f, -s * .8f, s * .5f, s * .8f, c, s * .15f) } }
            Kind.BUBBLE -> faded(k) { dot(px, py, s, 0x40FFFFFF); ring(px, py, s, s * .14f, 0xD9FFFFFF.toInt()); dot(px - s * .3f, py - s * .35f, s * .2f, -1) }; Kind.HEART -> faded(k) { heart(px, py, s, c) }; Kind.COIN -> faded(min(1f, k * 3f)) { coin(this, px, py, s, turn[i] + u * 9f) } } } }
    fun clear() { count = 0 }
    companion object { fun coin(p: Pen, x: Float, y: Float, s: Float, t: Float) = p.with(x, y, 0f, max(.12f, abs(cos(t))), 1f) { dot(0f, 0f, s, 0xFFD98A10.toInt()); dot(0f, -s * .06f, s * .88f, 0xFFFFD34D.toInt()); ring(0f, -s * .06f, s * .62f, s * .13f, 0xFFF0A81C.toInt()); star(0f, -s * .06f, s * .40f, 0xFFFFF6D0.toInt()) } }
}

/**
 * Everything seen, heard and felt of a [Fight]: both actors, the camera that leans in, shakes and
 * freezes on a blow, slow time after a perfect roll, trails, arcs, numbers, and the close-up of the
 * great move. It asks the fight what happened and never changes it, apart from how fast time runs.
 */
internal class BattleShow(val fight: Fight, val buddy: Puppet, var place: String, val sound: (Fx, Float, Float) -> Unit = { _, _, _ -> }, val feel: (HapticEngine.Event) -> Unit = {}) {
    val foe = BeastActor(fight.foe.beast, fight.foe.boss, fight.foe.elite)
    private val sparks = Sparks(); private val shade = ArrayList<Shade>(); private val arcs = ArrayList<Arc>(); private val rings = ArrayList<Ring>(); private val numbers = ArrayList<Number>(); private val shots = ArrayList<Shot>()
    private class Shade(val rig: Rig, val x: Float, val lift: Float, var age: Float, val color: Int); private class Arc(val x: Float, val y: Float, val r: Float, val turn: Float, val flip: Float, val color: Int, val wide: Float, var age: Float = 0f)
    private class Ring(val x: Float, val y: Float, val r: Float, val color: Int, val life: Float, val flat: Float, var age: Float = 0f); private class Number(val text: String, val x: Float, val y: Float, val color: Int, val size: Float, val hard: Boolean, val dx: Float, var age: Float = 0f)
    private class Shot(val kind: Element, val x0: Float, val y0: Float, val x1: Float, val y1: Float, val life: Float, val size: Float, val high: Float, var age: Float = 0f)
    var clock = 0f; private set
    private var stop = 0f; private var slow = 0f; private var shake = 0f; private var zoom = 1f; private var camX = 0f; private var bolt = 0f; private var white = 0f; private var dark = 0f; private var red = 0f
    private var bx = 0f; private var lastX = 0f; private var hop = 0f; private var spin = 0f; private var shadeWait = 0f; private var was = Doing.READY; private var wasTime = 0f; private var calmFor = 0f; private var cut = 0f
    private var w = 1080f; private var h = 1000f; private val home get() = w * .27f; private val foeX get() = w * .735f; private val size get() = min(w * .37f, h * .43f); private val ground get() = h * .80f
    /** How long the fight has been over, for the page to come in with what was won. */
    var ended = 0f; private set
    private val skin = Skin()
    /** 0…1 while the great move is shown close up. */
    val closeUp: Float get() = if (fight.doing == Doing.BURST) keys(fight.time, 0f, 0f, .10f, 1f, .74f, 1f, .88f, 0f) else 0f
    init { bx = Float.NaN; buddy.play(Act.READY); buddy.wearFace(BuddyFace.SMILE_BREATHE) }

    fun resize(width: Float, height: Float) { val first = bx.isNaN(); val k = if (first) .27f else bx / w; w = width; h = height; bx = if (first) w * .02f else w * k; if (first) { lastX = bx; buddy.play(Act.RUN) } }
    private fun up(k: Float) = ground - size * k

    fun update(real: Float) {
        if (bx.isNaN()) return
        val dt = real.coerceIn(0f, .05f); clock += dt
        var t = dt; if (stop > 0f) { stop -= dt; t = dt * .04f } else if (slow > 0f) { slow -= dt; t = dt * .30f }
        fight.update(t); heed()
        follow(t); foe.state = fight.foeState; foe.stateTime = fight.foeTime; foe.warn = fight.warn; foe.blow = fight.blow; foe.angry += ((if (fight.angry) 1f else 0f) - foe.angry) * (1f - exp(-t * 3f)); foe.fire = (fight.burning / 1f).coerceIn(0f, 1f); foe.update(t)
        // Where the buddy stands: at the enemy while it strikes, home again once it has caught its breath.
        val near = foeX - size * .62f; val d = fight.doing; val close = when (d) { Doing.LIGHT1, Doing.LIGHT2, Doing.LIGHT3, Doing.HEAVY, Doing.CHARGED -> true; Doing.SKILL -> fight.skill == Skill.GUST; Doing.BURST -> fight.time > .80f; else -> false }
        calmFor = if (close) 0f else calmFor + t; val to = if (close) near else if (d == Doing.ROLL) home - size * .22f else if (calmFor > .30f || d == Doing.HURT) home else bx
        bx += (to - bx) * (1f - exp(-t * (if (close) 26f else if (d == Doing.ROLL) 11f else 7.5f))); buddy.speedX = (bx - lastX) / size / t.coerceAtLeast(.001f) * .22f; val fast = abs(bx - lastX) / t.coerceAtLeast(.001f) > size * 2.2f; lastX = bx
        if (d == Doing.READY && buddy.act == Act.RUN && abs(bx - home) < size * .12f) { buddy.play(Act.READY) }
        if (buddy.act != Act.RUN && d == Doing.READY && calmFor > .3f && abs(bx - home) > size * .3f) buddy.play(Act.JUMP); if (buddy.act == Act.JUMP && abs(bx - home) < size * .10f) { buddy.play(Act.LAND, Act.READY); dust(bx, 7) }
        shadeWait -= t; if (shadeWait <= 0f && (fast || d == Doing.ROLL || d == Doing.BURST && fight.time > .8f || d == Doing.CHARGED && fight.time < .3f)) { shadeWait = .026f; shade += Shade(buddy.copyRig(), bx, hop, 0f, if (d == Doing.BURST) 0xFFC59BFF.toInt() else if (d == Doing.CHARGED) 0xFFFFC04D.toInt() else 0xFF9BD8FF.toInt()) }
        buddy.update(t); hop = if (d == Doing.BURST) 0f else hop * exp(-t * 9f)
        // Camera: leans in while charging and for the last blow, freezes and shakes with force.
        val wish = when { closeUp > 0f -> 1.16f; d == Doing.BURST -> 1.10f; d == Doing.CHARGING -> 1f + .13f * ease(fight.charge); fight.foeState == Fight.FoeState.BROKEN -> 1.06f; slow > 0f -> 1.12f; fight.over && fight.won -> 1.14f; else -> 1f }
        zoom += (wish - zoom) * (1f - exp(-dt * 7f)); val look = when { d == Doing.CHARGING || fight.over && fight.won -> (bx - w / 2f) * .55f; fight.foeState == Fight.FoeState.BROKEN || slow > 0f -> (foeX - w / 2f) * .4f; else -> 0f }; camX += (look - camX) * (1f - exp(-dt * 6f))
        shake *= exp(-dt * 10f); bolt = (bolt - dt * 5f).coerceAtLeast(0f); white = (white - dt * 3.4f).coerceAtLeast(0f); red = (red - dt * 2.4f).coerceAtLeast(0f); dark += ((if (d == Doing.BURST) .62f else if (d == Doing.CHARGING) .22f * fight.charge else 0f) - dark) * (1f - exp(-dt * 9f))
        sparks.update(t); fun <T> age(l: ArrayList<T>, f: (T) -> Boolean) { var i = 0; while (i < l.size) if (f(l[i])) l.removeAt(i) else i++ }
        age(shade) { it.age += t; it.age > .24f }; age(arcs) { it.age += t; it.age > .26f }; age(rings) { it.age += t; it.age > it.life }; age(numbers) { it.age += dt; it.age > .95f }; age(shots) { it.age += t; it.age > it.life }
        if (d == Doing.CHARGING) { val (hx, hy) = buddy.hand(bx, ground, size, 1f); if ((clock * 60f).toInt() % 2 == 0) { val a = (clock * 37f) % 6.28f; val r = size * (.62f - .2f * fight.charge); sparks.add(Sparks.Kind.EMBER, hx + cos(a) * r, hy + sin(a) * r, -cos(a) * r * 3f, -sin(a) * r * 3f, if (fight.charge >= .98f) 0xFFFF8A3C.toInt() else 0xFFFFD34D.toInt(), size * .022f, .30f) }; if (fight.charge >= .98f) shake = max(shake, 2f) }
        if (fight.burning > 0f && (clock * 60f).toInt() % 3 == 0) sparks.add(Sparks.Kind.EMBER, foeX + (chance((clock * 60).toInt(), 5) - .5f) * size * .6f, up(.4f), 0f, -size * .9f, 0xFFFF8A3C.toInt(), size * .02f, .6f)
        if (fight.over) ended += dt
        feelings()
    }
    /** Turns what the buddy does into the actor's actions, the moment it changes. */
    private fun follow(t: Float) {
        val d = fight.doing; if (d != was || fight.time < wasTime) { when (d) {
            Doing.READY -> if (was != Doing.READY && buddy.act != Act.LAND) buddy.play(Act.READY); Doing.LIGHT1 -> { buddy.play(Act.PUNCH, Act.READY, .04f); sound(Fx.SLASH, .55f, 1.12f) }; Doing.LIGHT2 -> { buddy.play(Act.CROSS, Act.READY, .04f); sound(Fx.SLASH, .55f, 1.22f) }; Doing.LIGHT3 -> { buddy.play(Act.KICK, Act.READY, .04f); sound(Fx.SLASH, .7f, 1.0f) }
            Doing.HEAVY -> { buddy.play(Act.SLAM, Act.READY, .05f); sound(Fx.SLASH, .9f, .82f) }; Doing.CHARGING -> { buddy.play(Act.WINDUP, Act.WINDUP, .08f); sound(Fx.CHARGE, .8f, 1f) }; Doing.CHARGED -> { buddy.play(Act.UPPER, Act.READY, .04f); sound(Fx.SLASH, 1f, .7f) }
            Doing.ROLL -> { buddy.play(Act.SPIN, Act.READY, .03f); sound(Fx.JUMP, .7f, 1.15f); dust(bx, 8); feel(HapticEngine.Event.SELECT) }; Doing.GUARD -> { buddy.play(Act.GUARD); sound(Fx.TAP, .4f, .8f) }; Doing.PARRY -> buddy.play(Act.PARRY, Act.READY, .02f)
            Doing.SKILL -> buddy.play(if (fight.skill == Skill.GUST) Act.SPIN else Act.CAST, Act.READY, .06f); Doing.BURST -> { buddy.play(Act.CHEER, Act.READY, .05f); cut = 0f }; Doing.HURT -> buddy.play(Act.HURT, Act.READY); Doing.DOWN -> buddy.play(Act.KO, Act.KO, .03f); Doing.WON -> { buddy.play(Act.WIN); sound(Fx.WIN, 1f, 1f) } } }
        if (d == Doing.BURST && was == d && fight.time > .92f && wasTime <= .92f) buddy.play(Act.RUN)
        was = d; wasTime = fight.time
    }
    private fun feelings() { buddy.feeling = when { fight.over && !fight.won -> Feeling.DIZZY; fight.over -> Feeling.LAUGH; fight.doing == Doing.HURT -> Feeling.HURT; fight.doing == Doing.DOWN -> Feeling.DIZZY; fight.doing == Doing.BURST -> Feeling.FIERCE; fight.doing == Doing.CHARGING || fight.doing == Doing.HEAVY || fight.doing == Doing.LIGHT3 || fight.doing == Doing.CHARGED -> Feeling.FIERCE; fight.skill == Skill.HEAL && fight.doing == Doing.SKILL -> Feeling.HAPPY; fight.hp < fight.me.hp * .25f -> Feeling.SAD; else -> Feeling.FOCUS }
        buddy.wearFace(if (fight.over && fight.won) BuddyFace.CHEER else if (fight.doing == Doing.HURT || fight.doing == Doing.DOWN) BuddyFace.DIZZY else if (fight.hp < fight.me.hp * .25f) BuddyFace.TREMBLE_TEARS else BuddyFace.PUFF); buddy.lookX = if (fight.over) 0f else .55f; buddy.lookY = if (fight.foe.boss) -.25f else 0f
        buddy.stars = if (fight.doing == Doing.DOWN) 1f else 0f; val lost = 1f - fight.hp / fight.me.hp; buddy.dirt = (lost * .7f).coerceIn(0f, .6f); buddy.wet = if (fight.sky == Sky.RAIN || fight.sky == Sky.STORM) .8f else 0f
        skin.sweat = (.25f + fight.clock / 60f).coerceAtMost(1f); skin.rain = if (fight.sky == Sky.RAIN || fight.sky == Sky.STORM) 1f else 0f; skin.dust = if (fight.sky == Sky.SAND) 1f else lost * .5f; skin.frost = if (fight.sky == Sky.SNOW) .9f else 0f; skin.flush = lost; skin.scratches = lost; skin.rim = when (fight.sky) { Sky.NIGHT -> 0xFFA8C0FF.toInt(); Sky.STORM -> 0xFFC8D8FF.toInt(); Sky.SNOW -> 0xFFDCF0FF.toInt(); Sky.SAND -> 0xFFFFC080.toInt(); Sky.RAIN -> 0xFFB8D8F0.toInt(); else -> 0xFFFFE0A8.toInt() } }
    private fun dust(x: Float, n: Int) = sparks.burst(Sparks.Kind.DUST, x, ground - size * .02f, n, size * 1.3f, if (fight.sky == Sky.SNOW) -1 else 0xFFE8DCC4.toInt(), size * .07f, .45f, -90f, 170f, 0f, 5f)
    /** Numbers take turns in five places, so a flurry of hits stays readable. */
    private var turn = 0
    private fun number(t: String, x: Float, y: Float, c: Int, s: Float, hard: Boolean) { val k = turn++ % 5; val dx = if (hard) 0f else floatArrayOf(-.30f, .16f, -.08f, .38f, -.44f)[k]; val dy = if (hard) .16f else floatArrayOf(0f, .13f, .26f, .05f, .19f)[k]; numbers += Number(t, x + dx * size, y - dy * size, c, s, hard, dx * size * .35f); if (numbers.size > 14) numbers.removeAt(0) }

    private fun heed() {
        for (e in fight.events) { val fx = foeX - size * .10f; val fy = up(.46f); val tint = e.element.color.toInt()
            when (e.kind) {
                Happening.Kind.HIT -> { val hard = e.heavy || e.crit; stop = max(stop, if (e.heavy && e.crit) .135f else if (e.heavy) .10f else if (e.crit) .085f else .045f); shake = max(shake, if (e.heavy) 17f else if (e.crit) 11f else 3f); foe.hit(if (hard) 1.5f else .8f)
                    sparks.burst(Sparks.Kind.SPARK, fx, fy, if (hard) 26 else 13, size * (if (hard) 7.5f else 5f), if (e.element == Element.PLAIN) 0xFFFFD98A.toInt() else tint, size * .020f, .34f, 0f, if (hard) 220f else 130f, size * 5f, 3.4f); sparks.add(Sparks.Kind.GLOW, fx, fy, 0f, 0f, if (e.element == Element.PLAIN) 0xFFFFE9B8.toInt() else tint, size * (if (hard) .62f else .36f), .15f); rings += Ring(fx, fy, size * (if (hard) .74f else .40f), if (e.element == Element.PLAIN) -1 else tint, if (hard) .32f else .22f, 1f)
                    if (e.element == Element.ICE) sparks.burst(Sparks.Kind.SHARD, fx, fy, 9, size * 3.6f, 0xFFD6F4FF.toInt(), size * .045f, .55f, -90f, 220f, size * 7f, 1f); if (e.element == Element.RAIN) sparks.burst(Sparks.Kind.DROP, fx, fy, 9, size * 3.2f, 0xFF8FD4FF.toInt(), size * .026f, .5f, -90f, 200f, size * 8f, 1f); if (e.element == Element.STAR) sparks.burst(Sparks.Kind.STAR, fx, fy, 5, size * 3f, 0xFFFFF0B0.toInt(), size * .05f, .5f, -90f, 300f, size * 3f, 2f)
                    if (e.element == Element.PLAIN) { val i = arcs.size; arcs += Arc(fx - size * .16f, fy, size * (if (e.heavy) .66f else .46f), if (e.heavy) 62f else if (i % 2 == 0) -24f else 22f, if (i % 2 == 0) 1f else -1f, if (e.crit) 0xFFFFC04D.toInt() else -1, if (e.heavy) 1.5f else 1f) }
                    number(e.amount.toString(), foeX, up(.78f), if (e.crit) 0xFFFFC21A.toInt() else if (e.element == Element.PLAIN) -1 else mixColor(tint, -1, .35f), if (e.crit) .19f else if (e.heavy) .165f else .125f, hard)
                    sound(if (e.crit) Fx.CRIT else Fx.HIT, if (hard) 1f else .75f, if (hard) .92f else 1.06f + .06f * chance((clock * 80).toInt(), 3)); feel(if (hard) HapticEngine.Event.ERROR else HapticEngine.Event.TAP); if (e.heavy) dust(foeX, 9) }
                Happening.Kind.FINISH -> { slow = .55f; stop = .17f; white = .55f; shake = 26f; rings += Ring(fx, fy, size * 1.5f, 0xFFFFD34D.toInt(), .55f, 1f); sparks.burst(Sparks.Kind.STAR, fx, fy, 16, size * 6f, 0xFFFFE27A.toInt(), size * .06f, .9f, -90f, 320f, size * 5f, 1.6f); number(io.atmos.weather.ui.trd("終結！"), foeX, up(1.02f), 0xFFFF6A4A.toInt(), .17f, true) }
                Happening.Kind.BREAK -> { slow = max(slow, .35f); shake = max(shake, 14f); white = max(white, .25f); rings += Ring(foeX, up(.4f), size * 1.0f, 0xFFFFE14A.toInt(), .5f, 1f); sparks.burst(Sparks.Kind.SHARD, foeX, up(.5f), 15, size * 5f, 0xFFFFF0B0.toInt(), size * .05f, .7f, -90f, 300f, size * 7f, 1f); number(io.atmos.weather.ui.trd("失衡！"), foeX, up(1.02f), 0xFFFFD34D.toInt(), .16f, true); sound(Fx.CRIT, .8f, .7f); feel(HapticEngine.Event.WARNING) }
                Happening.Kind.HURT -> { stop = max(stop, .07f); shake = max(shake, if (e.heavy) 24f else 14f); red = .9f; buddy.flash = 1f; val (px, py) = bx + size * .1f to up(.45f); sparks.burst(Sparks.Kind.SPARK, px, py, 16, size * 5f, 0xFFFF6A5A.toInt(), size * .02f, .34f, 180f, 150f, size * 5f, 3f); number(e.amount.toString(), bx, up(.9f), 0xFFFF6A5A.toInt(), .15f, true); sound(Fx.HIT, 1f, .74f); feel(HapticEngine.Event.THUNDER) }
                Happening.Kind.GUARDED -> { stop = max(stop, .05f); shake = max(shake, 8f); sparks.burst(Sparks.Kind.SPARK, bx + size * .34f, up(.42f), 12, size * 4.6f, 0xFFBFE0FF.toInt(), size * .017f, .3f, 200f, 170f, size * 5f, 3f); number(e.amount.toString(), bx, up(.86f), 0xFFBFD4EA.toInt(), .11f, false); sound(Fx.GUARD, .6f, .82f); feel(HapticEngine.Event.TAP) }
                Happening.Kind.PARRIED -> { stop = .115f; slow = .42f; white = .35f; shake = 15f; rings += Ring(bx + size * .36f, up(.44f), size * .95f, 0xFF9BE8FF.toInt(), .42f, 1f); rings += Ring(bx + size * .36f, up(.44f), size * .55f, -1, .26f, 1f); sparks.burst(Sparks.Kind.SPARK, bx + size * .36f, up(.44f), 34, size * 8f, 0xFFD6F6FF.toInt(), size * .02f, .42f, 0f, 360f, size * 3f, 3.4f); number(io.atmos.weather.ui.trd("完美格檔"), bx + size * .2f, up(1.0f), 0xFF9BE8FF.toInt(), .13f, true); sound(Fx.GUARD, 1f, 1.12f); feel(HapticEngine.Event.SUCCESS) }
                Happening.Kind.DODGED -> { slow = .50f; number(io.atmos.weather.ui.trd("完美閃避"), bx + size * .1f, up(1.0f), 0xFFC9FFB0.toInt(), .13f, true); rings += Ring(bx, up(.4f), size * .8f, 0xFFB8FFC8.toInt(), .4f, 1f); sound(Fx.CARD, 1f, .7f); feel(HapticEngine.Event.SUCCESS) }
                Happening.Kind.MISS, Happening.Kind.WHIFF -> { number(io.atmos.weather.ui.trd("落空"), if (e.kind == Happening.Kind.MISS) foeX else bx, up(.85f), 0xFFC8D4DC.toInt(), .11f, false); sound(Fx.CARD, .6f, 1f) }
                Happening.Kind.HEAL -> { sparks.burst(Sparks.Kind.GLOW, bx, up(.3f), 18, size * 1.4f, 0xFFFFE08A.toInt(), size * .10f, .9f, -90f, 90f, -size * .8f, 1f); rings += Ring(bx, ground, size * .8f, 0xFFFFE08A.toInt(), .7f, .28f); number("+${e.amount}", bx, up(.95f), 0xFF8CF08A.toInt(), .15f, true); sound(Fx.HEAL, 1f, 1f); feel(HapticEngine.Event.SUCCESS) }
                Happening.Kind.SHIELD -> { rings += Ring(bx, up(.42f), size * .75f, 0xFFDCEBFF.toInt(), .5f, 1f); sound(Fx.CAST, .7f, 1.2f) }
                Happening.Kind.STRIKE_WARN -> { sound(Fx.WARNING, .5f, 1.2f); feel(HapticEngine.Event.WARNING) }
                Happening.Kind.STRIKE -> { bolt = .9f; shake = max(shake, 20f); shots += Shot(Element.BOLT, bx, -h * .05f, bx, ground, .30f, size * .06f, 0f); sparks.burst(Sparks.Kind.SPARK, bx, ground, 24, size * 6f, 0xFFFFF0A0.toInt(), size * .02f, .4f, -90f, 170f, size * 5f, 3f); sound(Fx.THUNDER, .8f, 1.2f); feel(HapticEngine.Event.THUNDER) }
                Happening.Kind.SLIP -> { number(io.atmos.weather.ui.trd("滑倒了"), foeX, up(.95f), 0xFF9BD8FF.toInt(), .13f, true); sparks.burst(Sparks.Kind.DROP, foeX, ground, 14, size * 3f, 0xFF9BD8FF.toInt(), size * .025f, .5f, -90f, 160f, size * 8f, 1f); sound(Fx.SPLASH, .8f, 1f) }
                Happening.Kind.FROZEN -> { sparks.burst(Sparks.Kind.SHARD, foeX, up(.4f), 14, size * 2.6f, 0xFFD6F4FF.toInt(), size * .05f, .7f, -90f, 360f, size * 2f, 2f); number(io.atmos.weather.ui.trd(if (fight.skill == Skill.BOLT) "麻痺" else "結凍"), foeX, up(1.0f), 0xFFA8ECFF.toInt(), .13f, true); sound(Fx.GUARD, .7f, 1.5f) }
                Happening.Kind.FOE_WARN -> { sound(if (e.heavy) Fx.ERROR else Fx.GEAR, if (e.heavy) .8f else .9f, if (e.heavy) .8f else 1.3f); feel(if (e.heavy) HapticEngine.Event.WARNING else HapticEngine.Event.SELECT); if (fight.blow.far) for (l in fight.blow.lands) shots += Shot(fight.foe.beast.element, foeX - size * .35f, up(.45f), Float.NaN, up(.40f), .32f, size * .085f, size * .12f, -(fight.warn + l - .30f)) }
                Happening.Kind.SKILL -> skill(fight.skill ?: return)
                Happening.Kind.BURST -> { sound(Fx.REVEAL_SSR, 1f, 1.15f); feel(HapticEngine.Event.CELEBRATE); white = .5f }
                Happening.Kind.WIN -> { slow = .9f; shake = 24f; white = .6f; sparks.burst(Sparks.Kind.GLOW, foeX, up(.4f), 16, size * 3f, BeastActor.tone(fight.foe.beast).first, size * .16f, .9f, -90f, 360f, -size, 2f); sparks.burst(Sparks.Kind.COIN, foeX, up(.4f), 14, size * 5f, -1, size * .05f, 1.2f, -90f, 120f, size * 9f, .6f); rings += Ring(foeX, up(.4f), size * 1.5f, -1, .6f, 1f); sound(Fx.POOF, 1f, .8f); feel(HapticEngine.Event.CELEBRATE) }
                Happening.Kind.LOSE -> { sound(Fx.LOSE, 1f, 1f); feel(HapticEngine.Event.ERROR) }
                Happening.Kind.BURN -> number(e.amount.toString(), foeX + size * .2f, up(.6f), 0xFFFF9A4A.toInt(), .10f, false); Happening.Kind.CHARGE -> {}
            } }
        fight.events.clear()
    }
    private fun skill(s: Skill) { val (hx, hy) = bx + size * .36f to up(.52f); number(io.atmos.weather.ui.trd(s.label), home, up(1.10f), mixColor(s.element.color.toInt(), -1, .3f), .13f, true); if (s != Skill.HEAL) sound(Fx.CAST, .8f, if (s.element == Element.FIRE) .8f else 1f); sparks.burst(Sparks.Kind.GLOW, hx, hy - size * .2f, 10, size, s.element.color.toInt(), size * .09f, .5f, -90f, 360f, 0f, 2f)
        when (s) { Skill.RAIN -> for (i in 0 until 5) shots += Shot(Element.RAIN, hx, hy, foeX - size * .1f, up(.36f + .06f * i), .20f, size * .06f, size * (.30f - .1f * i), -(.32f + i * .08f)); Skill.BOLT -> shots += Shot(Element.BOLT, foeX, -h * .1f, foeX, ground, .34f, size * .10f, 0f, -.50f); Skill.FROST -> for (i in 0 until 6) shots += Shot(Element.ICE, foeX - size * (.5f - i * .2f), -h * .05f, foeX - size * (.34f - i * .14f), up(.2f), .24f, size * .10f, 0f, -(.28f + i * .066f)); Skill.FLAME -> shots += Shot(Element.FIRE, hx, hy - size * .3f, foeX - size * .05f, up(.42f), .26f, size * .22f, size * .16f, -.26f)
            Skill.METEOR -> for (i in 0 until 7) shots += Shot(Element.STAR, foeX - size * (1.5f - i * .12f), -h * .12f, foeX - size * (.35f - i * .12f), up(.18f), .26f, size * .11f, 0f, -(.26f + i * .057f)); Skill.RAINBOW -> shots += Shot(Element.LIGHT, hx, hy, foeX, up(.44f), .55f, size * .34f, 0f, -.44f); Skill.GUST -> shots += Shot(Element.WIND, foeX, up(.42f), foeX, up(.42f), .7f, size * .5f, 0f, -.35f); else -> {} } }

    fun draw(p: Pen, back: android.graphics.Bitmap?, night: Boolean) = with(p) {
        if (bx.isNaN()) return@with
        val n = c.save(); val sx = sin(clock * 47f) * shake * .8f; val sy = cos(clock * 39f) * shake * .55f
        c.translate(w / 2f + sx, ground + sy); c.scale(zoom, zoom); c.rotate(sin(clock * 33f) * shake * .025f); c.translate(-w / 2f - camX, -ground)
        if (back != null) with(-camX * .35f, 0f) { picture(back, -w * .06f, -h * .06f, w * 1.06f, h * 1.02f) } else rect(-w, -h, w * 2f, h * 2f, 0xFF7FB4E0.toInt())
        Scenes.live(this, place, w, h, clock, night)
        if (dark > .01f) rect(-w, -h, w * 2f, h * 2f, ((255 * dark).toInt() shl 24) or 0x0A0A24)
        if (fight.doing == Doing.BURST && fight.time > .74f) lines(p)
        // Warnings on the ground.
        if (fight.strikeIn >= 0f) { val k = 1f - fight.strikeIn / 1.1f; oval(bx, ground, size * .42f, size * .10f, ((90 + 110 * k).toInt() shl 24) or 0xFFE14A); ringOval(bx, ground, size * (.42f + .6f * (1f - k)), size * (.10f + .15f * (1f - k)), size * .014f, 0xFFFFE14A.toInt()) }
        if (fight.blow.sly && fight.foeState == Fight.FoeState.WARN) { val k = (fight.foeTime / fight.warn).coerceIn(0f, 1f); oval(bx, ground, size * .5f * k, size * .12f * k, ((60 + 100 * k).toInt() shl 24) or 0xFF4A3A); ringOval(bx, ground, size * .5f, size * .12f, size * .012f, 0xFFFF5A4A.toInt()) }
        for (s in shade) buddy.silhouette(this, s.rig, s.x, ground - s.lift, size, 1f, s.color, .42f * (1f - s.age / .24f))
        foe.draw(this, foeX, ground, size * (if (fight.foe.boss) 1.42f else if (fight.foe.elite) 1.12f else .98f))
        warning(p)
        buddy.draw(this, bx, ground, size, 1f, lift = hop)
        if (fight.shield > 0f) { val k = .8f + .2f * wave(clock, 1.2f); dot(bx, up(.44f), size * .55f, 0x26DCEBFF); ring(bx, up(.44f), size * .55f, size * .012f * k, 0xCCEAF4FF.toInt()); arc(bx, up(.44f), size * .46f, size * .46f, 200f + clock * 40f, 60f, size * .02f, 0x99FFFFFF.toInt()) }
        for (s in shots) if (s.age >= 0f) shot(p, s)
        for (a in arcs) slash(p, a); for (r in rings) { val u = r.age / r.life; val k = easeOut(u); faded(1f - u) { ringOval(r.x, r.y, r.r * k, r.r * k * r.flat, size * .05f * (1f - u) + 1f, r.color) } }
        sparks.draw(this)
        Scenes.weather(this, fight.sky, w, h, clock, 1f, 0f)
        for (d in numbers) { val u = d.age; val pop = if (d.hard) keys(u, 0f, 2.1f, .09f, .86f, .16f, 1.08f, .24f, 1f) else keys(u, 0f, .5f, .08f, 1.16f, .18f, 1f); val y = d.y - size * (.30f * easeOut(u / .7f)); with(d.x + d.dx * easeOut(u), y, 0f, pop, pop) { faded(((.95f - u) / .28f).coerceIn(0f, 1f)) { words(d.text, 0f, 0f, size * d.size, d.color, 0xE61A1430.toInt(), size * d.size * .22f) } } }
        c.restoreToCount(n)
        // Over the whole picture: lightning, the white of a great blow, the red of being hit.
        if (bolt > 0f) rect(0f, 0f, w, h, ((170 * bolt).toInt() shl 24) or 0xEAF0FF); if (white > 0f) rect(0f, 0f, w, h, ((235 * min(1f, white)).toInt() shl 24) or 0xFFFFFF)
        val danger = max(red, if (fight.hp < fight.me.hp * .25f && !fight.over) .32f + .16f * wave(clock, .9f) else 0f); if (danger > .01f) for ((x, y, rx, ry) in listOf(floatArrayOf(0f, h / 2, w * .30f, h * .8f), floatArrayOf(w, h / 2, w * .30f, h * .8f), floatArrayOf(w / 2, 0f, w * .8f, h * .20f), floatArrayOf(w / 2, h, w * .8f, h * .20f)).map { it }) haze(x, y, rx, ry, 0xFFE0202A.toInt(), danger * .75f)
        if (closeUp > 0f) cutIn(p)
    }
    private operator fun FloatArray.component1() = this[0]
    /** Speed lines running past while the great move lands. */
    private fun lines(p: Pen) = with(p) { for (i in 0 until 46) { val z = .3f + .7f * chance(i, 301); val q = (clock * (2.2f + 2.4f * z) + chance(i, 302)) % 1f; val y = h * chance(i, 303); line(w * (1.2f - 1.5f * q), y, w * (1.2f - 1.5f * q) + w * .24f * z, y, h * .004f * z, mixColor(intArrayOf(0xFFC59BFF.toInt(), 0xFFFFE08A.toInt(), 0xFF9BE8FF.toInt())[i % 3], -1, .3f)) } }
    /** Yellow: guard it. Red: roll. The ring closes on the moment it lands. */
    private fun warning(p: Pen) = with(p) { if (fight.foeState != Fight.FoeState.WARN || closeUp > .05f) return@with; val due = fight.due; if (due < 0f) return@with; val col = if (fight.blow.sly) 0xFFFF5A4A.toInt() else 0xFFFFD34D.toInt(); val x = foeX - size * .02f; val y = up(if (fight.foe.boss) 1.62f else 1.16f); val k = (1f - due / (fight.warn + fight.blow.lands[0])).coerceIn(0f, 1f); val beat = 1f + .10f * wave(clock, .22f)
        glow(x, y, size * .26f, col, .7f); ring(x, y, size * (.10f + .26f * (1f - k)), size * .018f, col); with(x, y, 0f, beat, beat) { if (fight.blow.sly) { with(0f, 0f, 45f) { rect(-size * .075f, -size * .075f, size * .075f, size * .075f, col, size * .018f) } } else dot(0f, 0f, size * .088f, col); words("!", 0f, size * .055f, size * .155f, 0xFF241A10.toInt()) }
        if (due < .22f) { val g = 1f - due / .22f; star(foeX - size * .30f, up(.52f), size * .30f * g, -1, 4, .10f, clock * 3f) } }
    private fun slash(p: Pen, a: Arc) = with(p) { val u = a.age / .26f; val grow = easeOut(u * 1.7f); faded(1f - easeIn(u)) { with(a.x, a.y, a.turn, 1f, a.flip) { val r = a.r; val from = -115f; val sweep = 190f * grow; val rad = PI.toFloat() / 180f; val thick = r * .30f * a.wide * (1f - u * .7f)
        shape(a.color) { val steps = 16; for (i in 0..steps) { val g = (from + sweep * i / steps) * rad; val x = cos(g) * r; val y = sin(g) * r * .72f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; for (i in steps downTo 0) { val g = (from + sweep * i / steps) * rad; val rr = r - thick * sin(i / steps.toFloat() * PI.toFloat()); lineTo(cos(g) * rr, sin(g) * rr * .72f) }; close() }; glow(cos((from + sweep) * rad) * r, sin((from + sweep) * rad) * r * .72f, r * .34f, if (a.color == -1) 0xFFBFE4FF.toInt() else a.color, .8f) } } }
    private fun shot(p: Pen, s: Shot) = with(p) { val u = (s.age / s.life).coerceIn(0f, 1f); val x1 = if (s.x1.isNaN()) bx + size * .1f else s.x1; val x = mix(s.x0, x1, u); val y = mix(s.y0, s.y1, u) - sin(u * PI.toFloat()) * s.high; val col = s.kind.color.toInt(); val a = kotlin.math.atan2(s.y1 - s.y0 - cos(u * PI.toFloat()) * s.high * 3f, x1 - s.x0) * 57.3f
        when (s.kind) {
            Element.BOLT -> { val seed = (s.age * 38f).toInt(); faded(1f - easeIn(u)) { for (pass in 0..1) stroke(if (pass == 0) 0x99FFE14A.toInt() else -1, s.size * (if (pass == 0) 2.2f else .8f)) { var px = s.x0; moveTo(px, s.y0); val n = 9; for (i in 1..n) { px = s.x0 + (if (i == n) 0f else (chance(i + seed * 13, 311) - .5f) * size * .34f); lineTo(px, mix(s.y0, s.y1, i / n.toFloat())) } }; glow(s.x1, s.y1, size * .7f, size * .22f, 0xFFFFF0A0.toInt(), 1f); glow(s.x1, (s.y0 + s.y1) / 2, size * .3f, h * .5f, 0xFFFFE14A.toInt(), .5f) } }
            Element.LIGHT -> { val k = keys(u, 0f, 0f, .12f, 1f, .75f, 1f, 1f, 0f); val cols = intArrayOf(0xFFFF5A5A.toInt(), 0xFFFFA64D.toInt(), 0xFFFFE066.toInt(), 0xFF6EDB8F.toInt(), 0xFF5AB8FF.toInt(), 0xFFB083FF.toInt()); val th = s.size * k; for (i in 0 until 6) { val yy = s.y0 - th / 2 + th * i / 6f; rect(s.x0, yy + wave(clock, .12f, i * .2f) * 2f, w * 1.3f, yy + th / 6f + 1f, mixColor(cols[i], -1, .15f)) }; rect(s.x0, s.y0 - th * .13f, w * 1.3f, s.y0 + th * .13f, 0xE6FFFFFF.toInt()); glow(s.x0, s.y0, th * 1.5f, -1, k); glow(s.x1, s.y1, th * 2f, 0xFFFFF0C8.toInt(), k) }
            Element.WIND -> if (s.size > size * .3f) { faded(sin(u * PI.toFloat())) { for (i in 0 until 5) arc(s.x1, s.y1 + (i - 2) * size * .15f, size * (.34f + .05f * i), size * .10f, clock * 900f + i * 70f, 200f, size * .022f, mixColor(col, -1, .4f)) } } else { glow(x, y, s.size * 2f, col, .8f); for (i in 0..2) arc(x, y, s.size, s.size * .7f, clock * 900f + i * 120f, 80f, s.size * .3f, mixColor(col, -1, .4f)) }
            Element.FIRE -> { glow(x, y, s.size * 2.4f, 0xFFFF7A3C.toInt(), 1f); for (i in 0..5) glow(x - (x1 - s.x0) * .05f * i, y + sin(clock * 30f + i) * s.size * .2f, s.size * (1.1f - i * .14f), 0xFFFFA64D.toInt(), .7f); dot(x, y, s.size * .62f, 0xFFFFE9B0.toInt()); if ((clock * 90f).toInt() % 2 == 0) sparks.add(Sparks.Kind.EMBER, x, y, (chance((clock * 99).toInt(), 1) - .5f) * size, -size * .3f, 0xFFFF9A3C.toInt(), s.size * .16f, .4f, 0f, 1f) }
            Element.ICE -> with(x, y, a - 90f) { glow(0f, 0f, s.size * 1.6f, col, .7f); shape(0xFFDDF6FF.toInt()) { moveTo(0f, s.size); lineTo(s.size * .3f, -s.size * .2f); lineTo(0f, -s.size * 1.1f); lineTo(-s.size * .3f, -s.size * .2f); close() }; line(0f, s.size * .7f, 0f, -s.size * .8f, s.size * .08f, -1) }
            Element.STAR -> { for (i in 0..7) glow(x - (x1 - s.x0) * .045f * i, y - (s.y1 - s.y0) * .045f * i, s.size * (1.2f - i * .13f), col, .75f - i * .08f); star(x, y, s.size, 0xFFFFF3B8.toInt(), turn = clock * 9f) }
            else -> { glow(x, y, s.size * 2.1f, col, .75f); with(x, y, a - 90f) { shape(mixColor(col, -1, .35f)) { moveTo(0f, -s.size * 1.9f); cubicTo(s.size * .3f, -s.size * .8f, s.size * .8f, -s.size * .1f, s.size * .8f, s.size * .2f); cubicTo(s.size * .8f, s.size * 1.15f, -s.size * .8f, s.size * 1.15f, -s.size * .8f, s.size * .2f); cubicTo(-s.size * .8f, -s.size * .1f, -s.size * .3f, -s.size * .8f, 0f, -s.size * 1.9f); close() }; dot(-s.size * .24f, s.size * .1f, s.size * .2f, -1) } }
        } }
    /** The great move begins with its face, so near that the light in the iris and every drop can be seen. */
    private fun cutIn(p: Pen) = with(p) { val k = closeUp; val u = (fight.time / .8f).coerceIn(0f, 1f); val top = h * .5f - h * .27f * k; val low = h * .5f + h * .27f * k; val slant = h * .05f; val n = c.save(); path.rewind(); path.moveTo(0f, top + slant); path.lineTo(w, top - slant); path.lineTo(w, low - slant); path.lineTo(0f, low + slant); path.close(); c.clipPath(path)
        rect(0f, top - slant, w, low + slant, Pen.slant(0f, top, w, low, 0xFF1B1250.toInt(), 0xFF5A35B0.toInt(), 0xFFB04A9A.toInt())); for (i in 0 until 24) { val z = chance(i, 321); val q = (clock * (1.4f + z) + chance(i, 322)) % 1f; line(w * (1.2f - 1.5f * q), top + (low - top) * chance(i, 323), w * (1.2f - 1.5f * q) + w * .3f, top + (low - top) * chance(i, 323), h * .006f * (.4f + z), 0x40FFFFFF) }
        val big = h * (2.1f + .22f * u); val was = buddy.skin; val seen = buddy.near; buddy.skin = skin; buddy.near = 1f; buddy.feeling = if (u < .35f) Feeling.FOCUS else Feeling.FIERCE; val form = Form.of(buddy.look.form.kind(buddy.kind), buddy.look); buddy.held = true; buddy.draw(this, w * (.56f - .10f * easeOut(u)), h * .5f + big * (.88f - form.eyeY / 100f) - h * .015f, big, 1f, shadow = false); buddy.held = false; buddy.skin = was; buddy.near = seen
        haze(0f, h * .5f, w * .3f, h * .5f, 0xFF120A34.toInt(), .8f); c.restoreToCount(n); for ((y, s) in listOf(top to 1f, low to -1f)) line(0f, y + slant, w, y - slant, h * .010f, if (s > 0) 0xFFFFE08A.toInt() else 0xFF9BE8FF.toInt())
        faded(ease((u - .25f) * 4f)) { words(io.atmos.weather.ui.trd("共鳴爆發"), w * .5f, low + h * .115f, h * .085f, -1, 0xE61A1430.toInt()) } }
}
