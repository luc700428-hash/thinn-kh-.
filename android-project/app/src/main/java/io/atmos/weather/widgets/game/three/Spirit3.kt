package io.atmos.weather.widgets.game.three

import io.atmos.weather.widgets.game.Act
import io.atmos.weather.widgets.game.Acts
import io.atmos.weather.widgets.game.Rig
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** The companion in the round: the body everyone knows from the widgets, two hands, two feet, what it wears and what it holds. */
internal class Spirit3(models: Map<String, Model>, private val things: Map<String, Model>) {
    enum class Body { SUN, CLOUD, MOON }
    val figure = Figure(models["spirit"]!!).apply { shown = setOf("round", "rays", "limbs"); rim[3] = .5f }; val extras = ArrayList<Figure>(); private var hat: Figure? = null; private var glasses: Figure? = null; private var neck: Figure? = null; private var held: Figure? = null; private var wears = ""
    var body = Body.SUN; set(v) { if (field != v) { field = v; figure.shown = when (v) { Body.SUN -> setOf("round", "rays", "limbs"); Body.CLOUD -> setOf("cloud", "limbs"); Body.MOON -> setOf("moon", "limbs") } } }
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var size = 1f; var wide = 1f; var tall = 1f; var hands = 1f; var feet = 1f
    /** It floats this high when it goes along with somebody; 0: it stands. */
    var hover = 0f; private var hv = 0f; var flash = 0f
    var act = Act.IDLE; private set; var time = 0f; private set; private var then = Act.IDLE; private val rig = Rig(); private val from = Rig(); private val goal = Rig(); private var soft = 1f; private var softFor = .1f; private var clock = 0f; private var lean = 0f; private var wasX = 0f; private var wasZ = 0f; private var first = true; private var swing = 0f; private var swingV = 0f
    /** For a picture that goes round and round: everything that turns or beats by itself comes back after so many seconds. */ var loop = 0f; /** Something it does that is none of its [Act]s: moves the parts after the act has. */ internal var own: ((Rig) -> Unit)? = null; /** Over the mouth, and in the right hand. */ var mask: Figure? = null; var right: Figure? = null; var rightTilt = 0f
    private val m = figure.model; private val BODY = m.bone("body"); private val RAYS = m.bone("rays"); private val HL = m.bone("handL"); private val HR = m.bone("handR"); private val FL = m.bone("footL"); private val FR = m.bone("footR"); private val u = FloatArray(4)
    fun play(a: Act, next: Act = if (a.length > 0f) Act.IDLE else a, blend: Float = .11f) { if (a == act && a.length == 0f) { then = next; return }; from.set(rig); soft = 0f; softFor = blend; act = a; time = 0f; then = next }
    /** What it has on; null where nothing is. */
    fun wear(hatId: String?, glassesId: String?, neckId: String?, holdId: String?) { val key = "$hatId|$glassesId|$neckId|$holdId"; if (key == wears) return; wears = key; fun f(n: String?): Figure? { return n?.let { things[it] }?.let { q -> Figure(q).apply { outline = .8f } } }; hat = f(hatId?.let { "hat_$it" }); glasses = f(glassesId?.let { "glasses_$it" }); neck = f(neckId?.let { "neck_$it" }); held = f(holdId?.let { "hold_$it" }); hat?.let { if (hatId == "helmet") { it.fade = .55f; it.outline = 0f } }; extras.clear(); listOfNotNull(hat, glasses, neck, held).forEach { extras += it } }
    private val profile get() = act == Act.WALK || act == Act.RUN || act == Act.DASH || act == Act.PUNCH || act == Act.CROSS || act == Act.KICK || act == Act.THROW || act == Act.CAST; private var side = 0f
    fun update(dt: Float) { clock += dt; time += dt; soft = (soft + dt / softFor).coerceAtMost(1f); flash = (flash - dt * 6f).coerceAtLeast(0f); if (act.length > 0f && time >= act.length && act != Act.KO) { val o = time - act.length; from.set(rig); soft = 0f; softFor = .13f; act = then; time = o }
        Acts.pose(act, if (act == Act.KO) time.coerceAtMost(act.length) else time, goal); if (soft < 1f) rig.blend(from, goal, smooth(soft)) else rig.set(goal); own?.invoke(rig); side += ((if (profile) 1f else 0f) - side) * (1f - exp(-dt * 16f)); hv += (hover - hv) * (1f - exp(-dt * 6f)); if (first) { wasX = x; wasZ = z; first = false }
        val d = dt.coerceAtLeast(1e-4f); val c = cos(yaw); val s = sin(yaw); val vx = ((x - wasX) * c - (z - wasZ) * s) / d; val vz = ((x - wasX) * s + (z - wasZ) * c) / d; wasX = x; wasZ = z; val want = (vz * .11f).coerceIn(-.5f, .5f); swingV += ((want - swing) * 120f - swingV * 10f) * dt.coerceAtMost(.03f); swing += swingV * dt.coerceAtMost(.03f); lean += ((-vx * .10f).coerceIn(-.45f, .45f) - lean) * (1f - exp(-dt * 8f)); place(); figure.tint[0] = 1f; figure.tint[1] = 1f; figure.tint[2] = 1f; figure.tint[3] = flash * .8f }
    private fun place() { val f = figure; val fl = hv * (1f + .10f * sin(clock * 2.3f)); M4.one(f.at); M4.move(f.at, x, y + fl * size, z); M4.rotY(f.at, yaw); M4.scale(f.at, size * wide, size * tall, size * wide); f.hang(0); f.put(0); val fly = clamp(hv * 4f); val p = side; val b = f.hang(BODY); val bx = rig.bx / 100f; val spin = act == Act.SPIN; val turn = rig.turn * RAD
        // Squashes about the ground it stands on (y = .14), turns about its middle.
        b[12] += bx * (1f - p); b[14] += bx * p; b[13] = .14f + (b[13] - .14f) * rig.sy - rig.by / 100f; if (spin) M4.rotX(b, turn) else { M4.rotZ(b, -turn * (1f - p) + lean); M4.rotX(b, turn * p + swing * .8f) }; M4.scale(b, rig.sx, rig.sy, rig.sx); f.put(BODY)
        val r = f.hang(RAYS); M4.rotZ(r, if (loop > 0f) .20f * sin(clock / loop * 6.28319f) else clock * .35f); val beat = 1f + .05f * sin(if (loop > 0f) clock / loop * 6.28319f else clock * 3.3f); M4.scale(r, beat, beat, 1f); f.put(RAYS)
        fun hand(i: Int, hx: Float, hy: Float, rot: Float, sign: Float) { val a = f.hang(i); val rx = (hx - (if (sign > 0) 83f else 17f)) / 100f; a[12] = sign * (.33f - .05f * p) + rx * (1f - p) + bx * (1f - p); a[14] = .05f + rx * p + (if (sign < 0f && p > 0f) 0f else 0f) + bx * p + fly * .02f * sin(clock * 2f + sign); a[13] = (88f - hy - rig.by) / 100f; val near = clamp((.24f - abs(a[12])) * 6f); a[14] = max(a[14], .30f * near); M4.rotZ(a, -rot * RAD * (1f - p)); M4.rotX(a, rot * RAD * p); M4.scale(a, hands * (1f + .08f * rig.fist)); f.put(i) }
        hand(HL, rig.rx, rig.ry, rig.rr, 1f); hand(HR, rig.lx, rig.ly, rig.lr, -1f)
        fun foot(i: Int, fx: Float, fy: Float, rot: Float, sign: Float) { val a = f.hang(i); val o = (fx - (if (sign > 0) 61f else 39f)) / 100f; a[12] = sign * .11f + o * (1f - p) + rig.bx * .003f * (1f - p); a[14] = .02f + o * p; a[13] = .03f + (86f - fy) / 100f - fly * .02f + fly * .02f * sin(clock * 3f + sign * 1.3f); M4.rotX(a, (if (p > .5f) -rot else rot * .4f) * RAD + fly * .55f + fly * .15f * sin(clock * 3f + sign)); M4.scale(a, feet); f.put(i) }
        foot(FL, rig.frx, rig.fry, rig.frr, 1f); foot(FR, rig.flx, rig.fly, rig.flr, -1f)
        val cloud = body == Body.CLOUD; fun on(g: Figure?, bone: Int, ax: Float, ay: Float, az: Float, k: Float, tilt: Float = 0f) { g ?: return; val q = m.bones[bone]; M4.mul(g.at, f.at, f.bone(bone)); M4.move(g.at, ax - q.x, ay - q.y, az - q.z); if (tilt != 0f) M4.rotX(g.at, tilt); M4.scale(g.at, k); g.still(); g.visible = f.visible }
        if (cloud) { on(hat, BODY, .036f, .606f, -.01f, .84f, swing * -.25f); on(glasses, BODY, 0f, .372f, .235f, 1.05f); on(neck, BODY, 0f, .172f, .02f, 1.25f) } else { on(hat, BODY, 0f, .672f, -.012f, 1.0f, swing * -.25f); on(glasses, BODY, 0f, .445f, .245f, 1.05f); on(neck, BODY, 0f, .235f, .0f, 1.12f) }; on(held, HL, .33f, .26f, .07f, 1f, swing * .5f); if (cloud) on(mask, BODY, 0f, .262f, .262f, 1.05f) else on(mask, BODY, 0f, .330f, .268f, 1.0f); on(right, HL, .33f, .26f, .10f, 1f, rightTilt) }
    fun top(out: FloatArray): FloatArray = figure.anchor("top", out)
}
