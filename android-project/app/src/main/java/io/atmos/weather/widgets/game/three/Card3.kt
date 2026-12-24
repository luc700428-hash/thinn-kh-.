package io.atmos.weather.widgets.game.three

import io.atmos.weather.widgets.game.Act
import io.atmos.weather.widgets.game.Rig
import io.atmos.weather.widgets.game.chance
import io.atmos.weather.widgets.game.ease
import io.atmos.weather.widgets.game.keys
import io.atmos.weather.widgets.game.mix
import io.atmos.weather.widgets.game.wave
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * The companion for the home screen: the very one from the game, alone on glass, as a round of pictures
 * that joins its own beginning. [kind] is the widgets' weather (as in Q3Resources.Kind), [does] what it is
 * asked for (as in Q3Resources.Reaction) or null when it simply stands there and lives.
 */
internal class Card3(private val m: Models3, faces: Faces3, private val dress: Dress3, private val kind: String, private val does: String?, fine: Int = 512) {
    val scene = Scene3().apply { alone = true; soft = 0f; reach = 1.6f; ground = null; focus[0] = 0f; focus[1] = .5f; focus[2] = 0f }
    val cue = FaceCue(false); private val live = faces.live(fine, cue); private val mate = Spirit3(m.folk, m.things)
    /** How long one round takes. */ val length = if (does == null) IDLE else ACT
    private var t = 0f; private val wet = kind == "RAIN" || kind == "STORM"; private val extra = ArrayList<Figure>(); private val ball = thing("act_ball"); private val coins = List(9) { Figure(m.props["coin"]!!).apply { shadow = false } }; private val corn = List(4) { thing("act_corn") }; private val puff = if ((kind == "PARTLY_DAY" || kind == "PARTLY_NIGHT") && dress.body != 1) Figure(m.props["cloud"]!!).apply { shadow = false; outline = .5f } else null
    private fun thing(n: String) = Figure(m.things[n]!!).apply { outline = .8f; shadow = false }
    init {
        Moods.set(scene.mood, "meadow", false, Air.CLEAR); scene.mood.apply { fogNear = 60f; corner = 0f; beams = 0f; glow = .55f; sun[0] = .45f; sun[1] = .75f; sun[2] = .85f; val k = (sunCol[0] + sunCol[1] + sunCol[2]) / 3f; for (i in 0..2) { sunCol[i] = mix(sunCol[i], k, .75f); warm[i] = 1f; cool[i] = 1f } }
        mate.body = Spirit3.Body.entries[dress.body]; dress.colors.forEachIndexed { i, c -> mate.figure.color(i + 1, c) }; mate.wide = dress.wide; mate.tall = dress.tall; mate.hands = dress.hands; mate.feet = dress.feet; mate.loop = length; mate.figure.shadow = true
        val w = dress.worn; val shades = when (does) { "AURA", "CHILL" -> "shades"; "STUDY" -> "round"; else -> null }
        val hand = when (does) { null, "HOP", "SHY", "AURA", "SNEAKY", "YBSG" -> w["HAND"] ?: if (wet) "umbrella" else null; "CHILL" -> "boba"; "COOL" -> "icecream"; else -> null }
        val hat = if (does == "HAT_TRICK") null else w["HAT"] ?: if (kind == "SNOW" || kind == "CLOUD_COLD") "beanie_blue" else null
        mate.wear(hat, shades ?: w["GLASSES"] ?: if (kind == "SUN_HOT" && does != "HOT") "shades" else null, w["NECK"] ?: if (kind == "SNOW" || kind == "CLOUD_COLD") "scarf_red" else null, hand)
        if (kind == "SUN_MASK" || kind == "CLOUD_MASK") mate.mask = thing("act_mask"); mate.right = when (does) { "HOME_RUN" -> thing("act_bat"); "HOT" -> thing("act_fan"); else -> null }
        cue.look = dress.look; cue.middle = if (dress.body == 1) .50f else .46f; cue.detail = .8f
        // Tall hats and umbrellas need more room; the same for all it does, so it never changes its size.
        val roomy = wet || w["HAT"] != null || w["HAND"] != null
        scene.eye.apply { plain = true; x = 0f; y = .66f; z = 5.2f; tx = 0f; ty = if (roomy) .54f else .47f; tz = 0f; fov = if (roomy) 15.4f else 13.4f }
    }
    /** Settles before the first picture, so the last one leads back to it. */
    fun begin() { mate.play(if (does == null) Act.IDLE else act() ?: Act.IDLE, blend = .01f); feel(0f); var left = length; while (left > 1e-4f) { val d = minOf(left, 1 / 30f); move(d); left -= d }; if (does != null) mate.play(act() ?: Act.IDLE, blend = .01f); t = 0f }
    private fun act(): Act? = when (does) { "HOP" -> null; "SPIN" -> Act.SPIN; "LAUGH" -> Act.LAUGH; "WAVE" -> Act.WAVE; "SHY" -> Act.SHY; "LIU_YOU_KAN" -> Act.TALK; "STUDY" -> Act.THINK; "HEARTS" -> Act.HUG; "YBSG" -> Act.STARTLE; "POPCORN" -> Act.EAT; else -> null }
    private fun feel(at: Float) { cue.feel = when (does) { null -> when { kind == "STORM" -> "nervous"; kind == "SUN_HOT" -> "content"; at in length * .62f..(length * .67f) -> "relieved"; else -> IDLES[((dress.colors[0] + kind.length) and 0x7fffffff) % IDLES.size] }
        "HOP" -> "beam"; "SPIN" -> "excited"; "HEARTS" -> "love"; "LAUGH" -> "laugh"; "WAVE" -> "beam"; "SHY" -> "bashful"; "KICK" -> if (at < .5f) "determined" else "grin"; "SIX_SEVEN" -> "grin"; "HAT_TRICK" -> if (at > 1.25f) "proud" else "focus"; "YBSG" -> "shock"; "LIU_YOU_KAN" -> "wink"; "YAWN" -> if (at < 1.3f) "yawn" else "sleepy"; "AURA" -> "smug"; "CHILL" -> "content"; "SNEAKY" -> "sly"; "OPEN_MIND" -> "holy"; "STUDY" -> "serious"; "HOT" -> "hot"; "COOL" -> "yum"; "HOME_RUN" -> if (at < .75f) "determined" else "wow"; "LIFT" -> "brave"; "POPCORN" -> "chew"; "COINS" -> "greedy"; else -> "beam" } }
    /** Puts on the face that has just been painted. */
    fun look() { mate.figure.face = live.id }
    /** On to the next moment. */
    fun move(dt: Float) { t += dt; if (t >= length) t -= length; val u = t / length; feel(t); val pi = PI.toFloat(); extra.clear(); val s = scene.sparks; s.clear(); mate.hover = 0f; var yaw = 0f; var glint = 0f
        fun put(f: Figure, x: Float, y: Float, z: Float, k: Float, rx: Float = 0f, ry: Float = 0f, rz: Float = 0f) { M4.one(f.at); M4.move(f.at, x, y, z); if (ry != 0f) M4.rotY(f.at, ry); if (rx != 0f) M4.rotX(f.at, rx); if (rz != 0f) M4.rotZ(f.at, rz); M4.scale(f.at, k); f.still(); extra += f }
        // Everything begins and ends with it standing still.
        val on = ease(minOf(t, length - t) / .22f); fun soft(r: Rig, f: (Rig) -> Unit) { val a = floatArrayOf(r.bx, r.by, r.turn, r.sx, r.sy, r.lx, r.ly, r.lr, r.rx, r.ry, r.rr, r.flx, r.fly, r.flr, r.frx, r.fry, r.frr); f(r); fun q(i: Int, v: Float): Float { return mix(a[i], v, on) }; r.bx = q(0, r.bx); r.by = q(1, r.by); r.turn = q(2, r.turn); r.sx = q(3, r.sx); r.sy = q(4, r.sy); r.lx = q(5, r.lx); r.ly = q(6, r.ly); r.lr = q(7, r.lr); r.rx = q(8, r.rx); r.ry = q(9, r.ry); r.rr = q(10, r.rr); r.flx = q(11, r.flx); r.fly = q(12, r.fly); r.flr = q(13, r.flr); r.frx = q(14, r.frx); r.fry = q(15, r.fry); r.frr = q(16, r.frr) }
        val own: ((Rig) -> Unit)? = when (does) {
            "HOP" -> { r -> val h = abs(sin(u * 3f * pi)) * (1f - .30f * u); r.by = -19f * h; r.sy = 1f + .07f * h - .12f * (1f - h).coerceIn(0f, 1f) * (if (u > .04f && u < .96f) 1f else 0f); r.sx = 2f - r.sy; r.hands(14f, 62f - 34f * h, 86f, 62f - 34f * h); r.fly = 86f - 6f * h; r.fry = 86f - 6f * h }
            "KICK" -> { r -> val a = keys(t, 0f, 0f, .30f, -1f, .42f, 1f, .62f, .9f, .95f, 0f); val b = max(0f, -a); val k = max(0f, a); r.turn = 9f * b - 14f * k; r.frx = 61f - 20f * b + 34f * k; r.fry = 86f - 5f * b - 24f * k; r.frr = 40f * b - 50f * k; r.hands(17f - 5f * k, 62f - 18f * k, 83f - 7f * k, 62f - 9f * k); if (t > 1.0f) { val h = abs(sin((t - 1f) / .46f * pi)); r.by = -9f * h; r.ly = 62f - 40f * h; r.ry = 62f - 40f * h } }
            "SIX_SEVEN" -> { r -> val w = wave(t, .48f); r.lx = 26f; r.rx = 74f; r.ly = 56f + 13f * w; r.ry = 56f - 13f * w; r.turn = 3.5f * w; r.by = -2f * abs(w); r.bx = 2f * w }
            "HAT_TRICK" -> { r -> val n = if (t < 1.26f) abs(sin(t / .42f * pi)) else 0f; r.sy = 1f - .05f * (1f - n) + .03f * n; r.sx = 2f - r.sy; r.by = -4f * (1f - n); val c = ease((t - 1.28f) / .16f); r.hands(17f + 2f * c, 60f - 40f * c, 83f - 2f * c, 60f - 40f * c) }
            "YAWN" -> { r -> val k = keys(t, 0f, 0f, .45f, 1f, 1.15f, 1f, 1.6f, 0f); r.hands(17f + 2f * k, 62f - 44f * k, mix(83f, 60f, k), mix(62f, 58f, k)); r.sy = 1f + .08f * k; r.sx = 1f - .05f * k; r.turn = 5f * k }
            "AURA" -> { r -> r.hands(35f, 62f, 65f, 62f); r.turn = 4f * wave(t, length); r.by = -5f - 3f * wave(t, length) }
            "CHILL" -> { r -> r.turn = 5f * wave(t, length); r.rx = 70f; r.ry = 58f + 2f * wave(t, length); r.lx = 20f; r.by = 1f + wave(t, length / 2f) }
            "SNEAKY" -> { r -> val c = u * 4f * pi; r.by = 6f; r.sy = .93f; r.bx = 9f * wave(t, length); r.hands(37f + 2f * cos(c), 50f, 57f + 2f * cos(c), 52f); r.fist = 1f; r.fly = 86f - 7f * max(0f, sin(c)); r.fry = 86f - 7f * max(0f, -sin(c)); r.turn = 4f * sin(c) }
            "OPEN_MIND" -> { r -> val k = keys(t, 0f, 0f, .35f, -.6f, .62f, 1.1f, .8f, 1f, 1.55f, 1f, 1.9f, 0f); r.hands(mix(17f, 5f, k), 62f - 16f * k, mix(83f, 95f, k), 62f - 16f * k); r.sx = 1f + .08f * k; r.sy = 1f + .05f * k; r.by = -5f * max(0f, k) }
            "STUDY" -> { r -> r.hands(33f, 66f, 67f, 66f); r.turn = 2f * wave(t, length); r.by = 1f + .8f * wave(t, length / 2f) }
            "HOT" -> { r -> r.by = 4f; r.sy = .95f; r.sx = 1.04f; r.rx = 76f + 5f * wave(t, .32f); r.ry = 44f; r.rr = 24f * wave(t, .32f); r.lx = 21f; r.ly = 68f; r.turn = 3f }
            "COOL" -> { r -> val k = abs(sin(u * 3f * pi)); r.rx = mix(80f, 62f, k); r.ry = mix(60f, 55f, k); r.turn = -3f * k; r.by = -2f * k }
            "HOME_RUN" -> { r -> val a = keys(t, 0f, 0f, .55f, -1f, .78f, 1f, 1.1f, 1f, 1.5f, 0f); r.hands(50f + 26f * a, 58f - 4f * abs(a), 62f + 26f * a, 56f - 4f * abs(a)); r.turn = 10f * a; r.fist = 1f; r.bx = 4f * a; if (t > 1.15f) r.by = -7f * abs(sin((t - 1.15f) / .36f * pi)) }
            "LIFT" -> { r -> val k = ease(.5f - .5f * cos(u * 3f * 2f * pi)); r.hands(24f, 52f - 40f * k, 76f, 52f - 40f * k); r.sy = .95f + .06f * k; r.sx = 1.04f - .04f * k; r.fist = 1f; r.by = 3f - 4f * k }
            "COINS" -> { r -> val b = abs(wave(t, .64f)); r.hands(20f, 30f - 4f * b, 80f, 30f - 4f * b); r.by = -6f * b }
            else -> null }
        mate.own = own?.let { f -> { r -> soft(r, f) } }
        when (does) { "SNEAKY" -> yaw = .5f * on * wave(t, length); "SPIN" -> if (t > .95f && mate.act != Act.SPIN && t < 1.05f) mate.play(Act.SPIN, blend = .05f); "HOME_RUN" -> yaw = -.35f * on; "KICK" -> yaw = .30f * on }
        mate.rightTilt = if (does == "HOME_RUN") keys(t, 0f, .2f, .55f, -.7f, .78f, 1.5f, 1.1f, 1.4f, 1.5f, .2f) else 0f; mate.yaw = yaw; mate.update(dt)
        // What it plays with.
        val top = if (dress.body == 1) .66f else .74f
        when (does) {
            "KICK" -> { val g = t - .42f; if (g < 0f) put(ball, .30f, .11f, .30f, .95f, rz = -t * 2f) else if (g < .8f) put(ball, .30f + 1.5f * g, .11f + 1.9f * g - 1.5f * g * g, .30f + .5f * g, .95f * (1f - ease((g - .5f) / .3f)), rz = -g * 14f) else put(ball, mix(.72f, .30f, ease((g - .8f) / .6f)), .11f, .30f, .95f * ease((g - .8f) / .25f), rz = 6f * (1f - ease((g - .8f) / .6f))) }
            "HAT_TRICK" -> if (t < 1.26f) put(ball, .03f * sin(t * 9f), top + .10f + .22f * abs(sin(t / .42f * pi)), .02f, .85f, rx = t * 5f) else { val g = t - 1.26f; put(ball, .55f * ease(g / .3f), top + .1f - .72f * ease(g / .42f), .15f, .85f * (1f - ease((g - .4f) / .2f)), rz = -g * 8f); m.things["hat_party"]?.let { h -> put(Figure(h).apply { outline = .8f; shadow = false }, 0f, top - .06f + .25f * (1f - ease(g / .25f)), 0f, ease(g / .18f) * (1f - ease((t - length + .14f) / .12f)).coerceAtLeast(.001f)) } }
            "HOME_RUN" -> { val g = t - .70f; if (g < 0f) put(ball, mix(1.15f, .46f, (t / .70f).coerceIn(0f, 1f)), mix(.62f, .40f, t / .70f), .32f, .62f * ease(t / .2f), rz = t * 9f) else if (g < .7f) put(ball, .46f - 1.9f * g, .40f + 1.6f * g, .30f - .4f * g, .62f * (1f - ease((g - .35f) / .3f)), rz = g * 16f) }
            "LIFT" -> { val k = ease(.5f - .5f * cos(u * 3f * 2f * pi)); put(thing("act_dumbbell"), 0f, .33f + .42f * k, .27f, 1.12f * on.coerceAtLeast(.001f)) }
            "STUDY" -> put(thing("act_book"), 0f, .24f + .008f * wave(t, length / 2f), .34f, .92f * on.coerceAtLeast(.001f), rx = -.25f)
            "POPCORN" -> { put(thing("act_popcorn"), 0f, .17f, .34f, .80f * on.coerceAtLeast(.001f)); for (i in corn.indices) { val q = ((t - .2f) / .5f + i * .25f) % 1f; if (t in .3f..1.55f) put(corn[i], (chance(i, 3) - .5f) * .12f, .26f + .16f * sin(q * pi) + .06f * q, .33f, .8f * sin(q * pi).coerceAtLeast(.05f)) } }
            "COINS" -> coins.forEachIndexed { i, c -> val q = (u * 2f + i / 9f) % 1f; put(c, (chance(i, 1) - .5f) * 1.0f, 1.12f - 1.05f * q * q - .1f * q, .1f + .25f * chance(i, 2), .55f * minOf(1f, q * 8f, (1f - q) * 8f).coerceAtLeast(.02f), ry = t * 9f + i) } }
        when (does) { "HEARTS", "SHY" -> for (i in 0 until (if (does == "SHY") 3 else 7)) { val q = (u * 2f + i / 7f + chance(i, 4)) % 1f; s.add(Sparks3.HEART, (chance(i, 5) - .5f) * .95f + .05f * sin(q * 7f), .45f + .62f * q, .25f, 0f, 0f, 0f, .075f * sin(q * pi), LIVE, 0xFF5C86, 1f) }
            "SPIN", "HAT_TRICK", "OPEN_MIND" -> glint = 1f; "AURA" -> { glint = .7f; for (i in 0 until 14) { val q = (u * 2f + i / 14f) % 1f; val a = i * 2.4f; s.add(Sparks3.GLOW, cos(a) * .47f, .08f + .95f * q, sin(a) * .2f - .1f, 0f, 0f, 0f, .10f * sin(q * pi), LIVE, if (i % 2 == 0) 0x8A7CFF else 0xFFC86A, .8f) } }
            "HOT" -> for (i in 0 until 3) { val q = (u * 2f + i / 3f) % 1f; s.add(Sparks3.GLOW, (if (i % 2 == 0) -.30f else .28f) - .04f * q, .62f - .22f * q, .28f, 0f, 0f, 0f, .035f * sin(q * pi), LIVE, 0x9ADCFF, 1f) }
            "COOL" -> for (i in 0 until 8) { val q = (u * 2f + i / 8f) % 1f; s.add(Sparks3.FLAKE, (chance(i, 7) - .5f) * 1.05f, 1.0f - .9f * q, .2f, 0f, 0f, 0f, .045f * sin(q * pi), LIVE, 0xEAF8FF, 1f) } }
        if (glint > 0f) for (i in 0 until 7) { val q = (u * 3f + i / 7f) % 1f; s.add(Sparks3.GLINT, (chance(i, 8) - .5f) * 1.05f, .2f + .85f * chance(i, 9), .3f, 0f, 0f, 0f, .15f * sin(q * pi) * glint, LIVE, 0xFFE9A0, 1f) }
        // The weather it stands in.
        when (kind) { "RAIN", "STORM" -> for (i in 0 until 16) { val q = (t / length * 4f + chance(i, 10)) % 1f; s.add(Sparks3.STREAK, (chance(i, 11) - .5f) * 1.25f, 1.40f - 1.15f * q, .1f - .5f * chance(i, 12), 0f, -2f, 0f, .011f, LIVE, 0x9CCBFF, .75f * minOf(1f, q * 6f, (1f - q) * 6f), 0f, 0f, 0f, 0f, .05f) }
            "SNOW" -> for (i in 0 until 12) { val q = (t / length + chance(i, 13)) % 1f; s.add(if (i % 3 == 0) Sparks3.FLAKE else Sparks3.GLOW, (chance(i, 14) - .5f) * 1.2f + .04f * sin(q * 6.28f + i), 1.12f - 1.1f * q, .15f - .5f * chance(i, 15), 0f, 0f, 0f, (if (i % 3 == 0) .042f else .026f) * minOf(1f, q * 6f, (1f - q) * 6f), LIVE, 0xFFFFFF, .95f) }
            "FOG", "SUN_MASK", "CLOUD_MASK" -> for (i in 0 until 5) { val q = (t / length + i / 5f) % 1f; s.add(Sparks3.PUFF, -.75f + 1.5f * q, .10f + .13f * (i % 3), .33f, 0f, 0f, 0f, .20f * sin(q * pi), LIVE, if (kind == "FOG") 0xE6EEF4 else 0xD9C49A, .30f * sin(q * pi)) }
            "MOON", "PARTLY_NIGHT" -> for (i in 0 until 5) { val q = (t / length + chance(i, 16)) % 1f; s.add(Sparks3.GLINT, (if (i % 2 == 0) -1f else 1f) * (.42f + .12f * chance(i, 17)), .45f + .55f * chance(i, 18), -.1f, 0f, 0f, 0f, .10f * sin(q * pi), LIVE, 0xFFF0B0, 1f) } }
        if (kind == "STORM") { val f = keys(t, 0f, 0f, length * .30f, 0f, length * .32f, 1f, length * .36f, .1f, length * .39f, .8f, length * .47f, 0f); if (f > .02f) s.add(Sparks3.GLOW, -.35f, .95f, -.4f, 0f, 0f, 0f, .55f * f, LIVE, 0xFFF3B0, .8f * f) }
        puff?.let { put(it, .33f + .03f * wave(t, length), .06f, .30f, .10f) }
        s.update(LIVE * .4f); val l = scene.figures; l.clear(); l += mate.figure; l.addAll(mate.extras); mate.mask?.let { l += it }; mate.right?.let { l += it }; l.addAll(extra)
        val e = scene.eye; e.ready(1f); for (i in 0..2) { s.right[i] = e.right[i]; s.up[i] = e.up[i] }; scene.time = t; live.next(dt); mate.figure.face = live.id }
    companion object { /** Seconds of a round: standing there, and doing something. */ const val IDLE = 2.4f; const val ACT = 1.92f; const val FRAMES = 24; /** A spark is shown in the middle of its life, where it is brightest. */ private const val LIVE = .3f; private val IDLES = listOf("smile", "beam", "calm", "content", "hum", "gentle") }
}
