package io.atmos.weather.widgets.game.three

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Something soft that hangs: hair, a scarf, a cape. Points on a string with weight. What moves it is what
 * moves cloth: its weight, the air it is carried through (so it lifts with the speed and never lies flat at a
 * walk), the jolts of the body it hangs on, and a little stiffness of its own. [air]: how much it catches the
 * wind, [firm]: how strongly it keeps the form it was made in (at its root; less towards the end).
 */
private class Hang(private val f: Figure, private val bones: IntArray, private val end: FloatArray, private val firm: Float, private val air: Float, private val calm: Float, private val keepOut: Float, private val cape: Boolean = false) {
    /** Longer or shorter than it was modelled, and strands spread or drawn together. */ var stretch = 1f; var spread = 1f
    /** For a cape: how far back the body reaches at a height (metres up → z it has to stay behind). */ var behind: ((Float) -> Float)? = null
    private val n = bones.size; private val p = FloatArray(n * 3); private val q = FloatArray(n * 3); private var fresh = true; private val len = FloatArray(n); private val dirs = FloatArray(n * 3); private val t = FloatArray(4); private val r = FloatArray(16); private val shift = FloatArray(3); private var moved = false
    init { for (i in 0 until n) { val a = f.model.bones[bones[i]]; val ex: Float; val ey: Float; val ez: Float; if (i + 1 < n) { val b = f.model.bones[bones[i + 1]]; ex = b.x; ey = b.y; ez = b.z } else { ex = end[0]; ey = end[1]; ez = end[2] }; val dx = ex - a.x; val dy = ey - a.y; val dz = ez - a.z; len[i] = sqrt(dx * dx + dy * dy + dz * dz); dirs[i * 3] = dx / len[i]; dirs[i * 3 + 1] = dy / len[i]; dirs[i * 3 + 2] = dz / len[i] } }
    fun still() { fresh = true }
    /** In the figure's own space: [wx], [wz] the wind, [vx], [vy], [vz] its way through the world, [ax], [ay], [az] how that changes, [turned] how far it turned; [cx], [cy], [cz], [cr] the body to stay out of. */
    fun update(dt: Float, wx: Float, wz: Float, vx: Float, vy: Float, vz: Float, ax: Float, ay: Float, az: Float, turned: Float, cx: Float, cy: Float, cz: Float, cr: Float, time: Float) {
        moved = false; val tc = cos(turned); val ts = sin(turned); val far = sqrt(vx * vx + vz * vz)
        for (i in 0 until n) { val b = bones[i]; val m = f.hang(b); val o = i * 3; if (moved) { m[12] = shift[0]; m[13] = shift[1]; m[14] = shift[2] }; val x = m[12]; val y = m[13]; val z = m[14]; val dx = m[0] * dirs[o] + m[4] * dirs[o + 1] + m[8] * dirs[o + 2]; val dy = m[1] * dirs[o] + m[5] * dirs[o + 1] + m[9] * dirs[o + 2]; val dz = m[2] * dirs[o] + m[6] * dirs[o + 1] + m[10] * dirs[o + 2]; val ln = len[i] * stretch; val gx = x + dx * ln; val gy = y + dy * ln; val gz = z + dz * ln
            if (fresh) { p[o] = gx; p[o + 1] = gy; p[o + 2] = gz; q[o] = gx; q[o + 1] = gy; q[o + 2] = gz }
            else if (turned != 0f) { var u = p[o]; var w = p[o + 2]; p[o] = u * tc - w * ts; p[o + 2] = u * ts + w * tc; u = q[o]; w = q[o + 2]; q[o] = u * tc - w * ts; q[o + 2] = u * ts + w * tc }
            val ux = (p[o] - q[o]) / dt; val uy = (p[o + 1] - q[o + 1]) / dt; val uz = (p[o + 2] - q[o + 2]) / dt
            // The air: gusts come and go, and cloth that is carried fast flutters, more towards its end.
            val g = sin(time * 2.3f + i * .8f + bones[0]) * .6f + sin(time * 3.9f + i * 1.7f) * .4f; val e = (i + 1f) / n; val shake = (if (cape) .34f else .16f) * far * e
            val rx = wx * (1f + .7f * g) - vx - ux + shake * sin(time * 8.5f - i * 1.1f) * .40f; val ry = -vy - uy; val rz = wz * (1f + .7f * g) - vz - uz + shake * sin(time * 11f - i * 1.3f + 1f) * .60f
            // Cloth swings freely where it is fastened and bends in one soft curve below.
            val k = if (cape) (if (i == 0) firm * .5f else firm * 2.6f) else firm * (1f - .35f * i / n); val h = calm
            val fx = air * rx + k * (gx - p[o]) - h * ux - ax * .55f; val fy = air * ry * .55f + k * (gy - p[o + 1]) - h * uy - 9.8f - ay * .55f; val fz = air * rz + k * (gz - p[o + 2]) - h * uz - az * .55f
            var px = p[o] + (ux + fx * dt) * dt; var py = p[o + 1] + (uy + fy * dt) * dt; var pz = p[o + 2] + (uz + fz * dt) * dt; q[o] = p[o]; q[o + 1] = p[o + 1]; q[o + 2] = p[o + 2]
            if (keepOut > 0f) { val sx = px - cx; val sy = (py - cy) * .45f; val sz = pz - cz; val d = sqrt(sx * sx + sy * sy + sz * sz); val rr = cr * keepOut; if (d < rr && d > 1e-4f) { px += sx / d * (rr - d); pz += sz / d * (rr - d) } }
            var lx = px - x; var ly = py - y; var lz = pz - z; var d = sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(1e-5f); lx /= d; ly /= d; lz /= d
            // Never through the back or the legs.
            behind?.let { w -> val most = w(y + ly * ln) - z; if (lz * ln > most) { lz = (most / ln).coerceIn(-.98f, .6f); val rest = sqrt((1f - lz * lz).coerceAtLeast(0f)); val flat = sqrt(lx * lx + ly * ly).coerceAtLeast(1e-4f); lx *= rest / flat; ly *= rest / flat } }
            p[o] = x + lx * ln; p[o + 1] = y + ly * ln; p[o + 2] = z + lz * ln
            turn(m, dx, dy, dz, lx, ly, lz); if (stretch != 1f || spread != 1f) { M4.scale(m, spread, stretch, spread); f.put(b); M4.scale(m, 1f / spread, 1f, 1f / spread); M4.scale(m, 1f, 1f / stretch, 1f) } else f.put(b)
            // The next one hangs where this one now ends, not where it was built.
            if (stretch != 1f && i + 1 < n) { shift[0] = p[o]; shift[1] = p[o + 1]; shift[2] = p[o + 2]; moved = true } }
        fresh = false }
    /** Turns the axes of [m] so that what pointed along a points along b. */
    private fun turn(m: FloatArray, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) { val vx = ay * bz - az * by; val vy = az * bx - ax * bz; val vz = ax * by - ay * bx; val c = ax * bx + ay * by + az * bz; if (c < -.999f) return; val k = 1f / (1f + c); r[0] = vx * vx * k + c; r[1] = vy * vx * k + vz; r[2] = vz * vx * k - vy; r[4] = vx * vy * k - vz; r[5] = vy * vy * k + c; r[6] = vz * vy * k + vx; r[8] = vx * vz * k + vy; r[9] = vy * vz * k - vx; r[10] = vz * vz * k + c
        for (j in 0..2) { val o = j * 4; val x = m[o]; val y = m[o + 1]; val z = m[o + 2]; m[o] = r[0] * x + r[4] * y + r[8] * z; m[o + 1] = r[1] * x + r[5] * y + r[9] * z; m[o + 2] = r[2] * x + r[6] * y + r[10] * z } }
}

/** The traveller: moves by [Moves], holds a weapon, and everything soft on it swings after. */
class Hero3(private val folk: Map<String, Model>, private val things: Map<String, Model>) {
    val figure = Figure(folk["hero"]!!); var weapon: Figure? = null; private set; private var weaponId: String? = null
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f; var size = 1f
    private var clip = Moves.clips["idle"]!!; private var then = "idle"; private var time = 0f; private val pose = Pose3(); private val from = Pose3(); private val goal = Pose3(); private var soft = 1f; private var softFor = .12f; private var clock = 0f; private var wasX = 0f; private var wasY = 0f; private var wasZ = 0f; private var first = true
    val doing: String get() = clip.name; val at: Float get() = time
    /** Where it looks, on top of what it does (degrees). */
    var lookYaw = 0f; var lookPitch = 0f; private var ly = 0f; private var lp = 0f; var windX = .1f; var windZ = 0f; var flash = 0f; val ribbon = Ribbon3(); var cutting = false
    // How the body is made: from the sliders.
    var wide = 1f; var tall = 1f; var hands = 1f; var feet = 1f; var headSize = 1f; var neckLong = 0f; var shoulders = 1f; var chestDeep = 1f; var waist = 1f; var hips = 1f; var armLong = 1f; var armThick = 1f; var legLong = 1f; var legThick = 1f
    var hairLong = 1f; var hairWide = 0f
    private val m = figure.model; private fun b(n: String) = m.bone(n); private val HIPS = b("hips"); private val SPINE = b("spine"); private val CHEST = b("chest"); private val NECK = b("neck"); private val HEAD = b("head"); private val ARM = intArrayOf(b("armR"), b("armL")); private val FORE = intArrayOf(b("foreR"), b("foreL")); private val HAND = intArrayOf(b("handR"), b("handL")); private val LEG = intArrayOf(b("legR"), b("legL")); private val SHIN = intArrayOf(b("shinR"), b("shinL")); private val FOOT = intArrayOf(b("footR"), b("footL"))
    private val hangs = listOf(Hang(figure, intArrayOf(b("back1"), b("back2"), b("back3")), floatArrayOf(0f, .76f, -.19f), 70f, 1.4f, 5.5f, 1.05f), Hang(figure, intArrayOf(b("sideL"), b("sideL2")), floatArrayOf(.155f, .92f, .0f), 95f, 1.2f, 6f, .96f), Hang(figure, intArrayOf(b("sideR"), b("sideR2")), floatArrayOf(-.155f, .92f, .0f), 95f, 1.2f, 6f, .96f), Hang(figure, intArrayOf(b("cape1"), b("cape2"), b("cape3"), b("cape4")), floatArrayOf(0f, .44f, -.16f), 16f, 2.3f, 3.2f, 0f, true), Hang(figure, intArrayOf(b("tail1"), b("tail2")), floatArrayOf(.06f, .76f, -.14f), 12f, 2.5f, 2.6f, .95f, true), Hang(figure, intArrayOf(b("skirtF")), floatArrayOf(0f, .56f, .11f), 150f, 1.6f, 7f, 0f), Hang(figure, intArrayOf(b("skirtB")), floatArrayOf(0f, .56f, -.11f), 120f, 1.6f, 6f, 0f))
    private var wasYaw = 0f; private var ovx = 0f; private var ovy = 0f; private var ovz = 0f; private var sax = 0f; private var say = 0f; private var saz = 0f
    /** How far back the body reaches at a height: the back, the seat, and whichever leg swings behind. */
    private fun rear(h: Float): Float { val c = figure.bone(CHEST)[14]; val p = figure.bone(HIPS)[14]; var z = if (h > .74f) lerp(p - .085f, c - .080f, clamp((h - .74f) / .22f)) else p - .088f; if (h < .80f) for (i in 0..1) { val l = figure.bone(LEG[i]); val s = figure.bone(SHIN[i]); val f = figure.bone(FOOT[i]); fun on(a: FloatArray, b: FloatArray, r: Float) { val hi = maxOf(a[13], b[13]) + .05f; val lo = minOf(a[13], b[13]) - .05f; if (h < lo || h > hi) return; val d = a[13] - b[13]; val u = if (abs(d) < 1e-3f) .5f else clamp((a[13] - h) / d); z = minOf(z, lerp(a[14], b[14], u) - r) }; on(l, s, .072f); on(s, f, .068f) }; return z }
    private val j = FloatArray(6); private val u = FloatArray(4); private val w = FloatArray(16)

    fun hold(id: String?) { if (id == weaponId) return; weaponId = id; weapon = id?.let { things[it] }?.let { Figure(it).apply { outline = .8f } }; ribbon.clear() }
    fun play(name: String, next: String? = null, blend: Float = .11f, again: Boolean = false) { if (clip.name == name && clip.round && !again) { if (next != null) then = next; return }; from.set(pose); soft = 0f; softFor = blend.coerceAtLeast(.001f); clip = Moves.clips[name] ?: Moves.clips["idle"]!!; time = 0f; then = next ?: (if (weaponId != null) "ready" else "idle") }
    /** A soft give in the knees when it lands. */ private val knees = Jelly(170f, 13f); private var wasY2 = 0f
    private var beat = 1f
    fun still() { first = true; hangs.forEach { it.still() } }
    /** Goes on for [dt] seconds. */
    fun update(dt: Float) {
        // On its feet the steps keep up with the way it really covers; treading on the spot goes at its own beat.
        val own = Moves.pace[clip.name]; if (own != null && !first && dt > 1e-4f) { val way = sqrt((x - wasX) * (x - wasX) + (z - wasZ) * (z - wasZ)) / dt / (size * legLong).coerceAtLeast(.2f); val want = if (way < .12f || way > 14f) 1f else (way / own).coerceIn(.45f, 1.65f); beat += (want - beat) * (1f - exp(-dt * 14f)) } else beat = 1f
        clock += dt; time += dt * beat; soft = (soft + dt / softFor).coerceAtMost(1f); flash = (flash - dt * 6f).coerceAtLeast(0f)
        if (!clip.round && time >= clip.length && clip.name != "down") { val over = time - clip.length; from.set(pose); val spun = Math.round(from.v[3] / 360f) * 360f; from.v[3] -= spun; val tumbled = Math.round(from.v[4] / 360f) * 360f; from.v[4] -= tumbled; soft = 0f; softFor = .14f; clip = Moves.clips[then] ?: clip; time = over }
        clip.at(time, goal); if (soft < 1f) pose.blend(from, goal, smooth(soft)) else pose.set(goal); ly += (lookYaw - ly) * (1f - exp(-dt * 9f)); lp += (lookPitch - lp) * (1f - exp(-dt * 9f)); run { val fell = (wasY2 - y) / dt.coerceAtLeast(1e-4f); if (y <= .02f && wasY2 > .03f) knees.kick((fell * .9f).coerceIn(.3f, 2.6f)); wasY2 = y; knees.update(dt) }; place()
        // What hangs follows, in small steps.
        for (k in 0..2) { hangs[k].stretch = hairLong; hangs[k].spread = 1f + hairWide * .22f }
        if (first) { wasX = x; wasY = y; wasZ = z; wasYaw = yaw; ovx = 0f; ovy = 0f; ovz = 0f; sax = 0f; say = 0f; saz = 0f; first = false; hangs.forEach { it.still() } }
        val d = dt.coerceAtLeast(1e-4f); val c = cos(yaw); val s = sin(yaw); val gx = (x - wasX) / d; val gz = (z - wasZ) / d; val gy = (y - wasY) / d; wasX = x; wasY = y; wasZ = z; val far = sqrt(gx * gx + gz * gz + gy * gy); val cut = if (far > 9f) 9f / far else 1f; val vx = (gx * c - gz * s) / size * cut; val vz = (gx * s + gz * c) / size * cut; val vy = gy / size * cut; val wx = windX * c - windZ * s; val wz = windX * s + windZ * c; val h = figure.bone(CHEST)
        var turned = yaw - wasYaw; wasYaw = yaw; while (turned > 3.14159f) turned -= 6.28319f; while (turned < -3.14159f) turned += 6.28319f; if (abs(turned) > 1.2f) turned = 0f
        // Starting, stopping and landing pull at it, but a jump from one place to another does not.
        val soft2 = 1f - exp(-dt * 22f); sax += (((vx - ovx) / d).coerceIn(-26f, 26f) - sax) * soft2; say += (((vy - ovy) / d).coerceIn(-26f, 26f) - say) * soft2; saz += (((vz - ovz) / d).coerceIn(-26f, 26f) - saz) * soft2; ovx = vx; ovy = vy; ovz = vz; val upright = abs(pose.v[4]) < 40f; hangs[3].behind = if (upright) ::rear else null
        val whole = dt.coerceAtMost(.05f); val parts = kotlin.math.ceil(whole * 120f).toInt().coerceAtLeast(1); val e = whole / parts; for (i in 0 until parts) for (q in hangs) q.update(e, wx * 2.2f, wz * 2.2f, vx, vy, vz, sax, say, saz, turned / parts, h[12] + h[8] * .01f, h[13] + .02f, h[14] + h[10] * .01f, .135f, clock - whole + e * (i + 1))
        weapon?.let { g -> val a = figure.bone(HAND[0]); val r = m.bones[HAND[0]]; M4.mul(g.at, figure.at, a); M4.move(g.at, .012f, -.050f, .002f); M4.rotX(g.at, 1.5708f); g.fade = figure.fade; g.visible = figure.visible; if (r.parent < 0) return@let
            if (cutting) { g.anchor("tip", u); val tx = u[0]; val ty = u[1]; val tz = u[2]; g.anchor("hilt", u); ribbon.push(tx, ty, tz, lerp(u[0], tx, .30f), lerp(u[1], ty, .30f), lerp(u[2], tz, .30f)) } }; ribbon.update(dt)
        figure.tint[0] = 1f; figure.tint[1] = 1f; figure.tint[2] = 1f; figure.tint[3] = flash * .85f }
    /** A bone made wider for its own skin only: what hangs on it keeps its size. */
    private fun wider(a: FloatArray, x: Float, z: Float, bone: Int) { M4.scale(a, x, 1f, z); figure.put(bone); M4.scale(a, 1f / x, 1f, 1f / z) }
    /** Bones from the pose. */
    private fun place() { val f = figure; val v = pose.v; M4.one(f.at); M4.move(f.at, x, y, z); M4.rotY(f.at, yaw); M4.scale(f.at, size * wide, size * tall, size * wide)
        f.hang(0); f.put(0); var a = f.hang(HIPS); val low = v[1]; a[12] += v[0]; a[13] += low + (legLong - 1f) * .635f - knees.at.coerceIn(-.03f, .14f); a[14] += v[2]; val turn = v[3] * RAD; val pitch = v[4] * RAD
        // Rolling over goes round the middle of the body, not round the hips.
        M4.euler(a, turn, pitch, v[5] * RAD); wider(a, hips, .5f + .5f * hips, HIPS); a = f.hang(SPINE); M4.euler(a, v[6] * RAD * .45f, v[7] * RAD * .5f, v[8] * RAD * .5f); wider(a, waist, .3f + .7f * waist, SPINE); a = f.hang(CHEST); M4.euler(a, v[6] * RAD * .55f, v[7] * RAD * .5f, v[8] * RAD * .5f); val br = 1f + .010f * sin(clock * 2.1f); wider(a, br * (.25f + .75f * shoulders), (1f + .016f * sin(clock * 2.1f)) * chestDeep, CHEST)
        a = f.hang(NECK); if (neckLong != 0f) M4.move(a, 0f, neckLong * .022f, 0f); M4.euler(a, (v[9] + ly) * RAD * .35f, (v[10] + lp) * RAD * .35f, v[11] * RAD * .4f); f.put(NECK); a = f.hang(HEAD); M4.euler(a, (v[9] + ly) * RAD * .65f, (v[10] + lp) * RAD * .65f, v[11] * RAD * .6f); if (headSize != 1f) M4.scale(a, headSize); f.put(HEAD)
        val ch = f.bone(CHEST); val bd = sqrt(v[18] * v[18] + v[19] * v[19] + v[20] * v[20]).coerceAtLeast(1e-4f)
        for (i in 0..1) { val side = if (i == 0) -1f else 1f; val o = 12 + i * 3; var tx = v[o]; var ty = v[o + 1]; var tz = v[o + 2]; if (i == 1 && v[21] > .01f) { val k = v[21]; tx = lerp(tx, v[12] - v[18] / bd * .075f + .02f, k); ty = lerp(ty, v[13] - v[19] / bd * .075f, k); tz = lerp(tz, v[14] - v[20] / bd * .075f, k) }
            M4.point(ch, tx, ty, tz, u); val gx = u[0]; val gy = u[1]; val gz = u[2]; val arm = f.hang(ARM[i]); val so = side * (shoulders - 1f) * .118f; arm[12] += ch[0] * so; arm[13] += ch[1] * so; arm[14] += ch[2] * so; val sx = arm[12]; val sy = arm[13]; val sz = arm[14]; val out = .25f + .75f * v[30]; val ex = ch[0] * side * out + ch[4] * -.75f + ch[8] * -.55f; val ey = ch[1] * side * out + ch[5] * -.75f + ch[9] * -.55f; val ez = ch[2] * side * out + ch[6] * -.75f + ch[10] * -.55f
            reach(sx, sy, sz, gx, gy, gz, .165f * armLong, .155f * armLong, ex, ey, ez, j); M4.aim(arm, sx, sy, sz, j[0] - sx, j[1] - sy, j[2] - sz, ch[8], ch[9], ch[10]); if (armLong != 1f || armThick != 1f) M4.scale(arm, armThick, armLong, armThick); f.put(ARM[i]); val fo = f.bone(FORE[i]); M4.aim(fo, j[0], j[1], j[2], j[3] - j[0], j[4] - j[1], j[5] - j[2], ch[8], ch[9], ch[10]); if (armLong != 1f || armThick != 1f) M4.scale(fo, armThick, armLong, armThick); f.put(FORE[i])
            val ha = f.bone(HAND[i]); val dx = j[3] - j[0]; val dy = j[4] - j[1]; val dz = j[5] - j[2]; if (i == 0 && weapon != null || i == 1 && v[21] > .5f && weapon != null) { // the fist closes round the grip: its long way is the blade's
                val bx = ch[0] * v[18] + ch[4] * v[19] + ch[8] * v[20]; val by = ch[1] * v[18] + ch[5] * v[19] + ch[9] * v[20]; val bz = ch[2] * v[18] + ch[6] * v[19] + ch[10] * v[20]; val bl = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-4f); val zx = bx / bl; val zy = by / bl; val zz = bz / bl; var yx = -dx; var yy = -dy; var yz = -dz; val d = yx * zx + yy * zy + yz * zz; yx -= zx * d; yy -= zy * d; yz -= zz * d; val l = sqrt(yx * yx + yy * yy + yz * yz); if (l > 1e-3f) { yx /= l; yy /= l; yz /= l } else { yx = ch[4]; yy = ch[5]; yz = ch[6] }
                ha[8] = zx; ha[9] = zy; ha[10] = zz; ha[4] = yx; ha[5] = yy; ha[6] = yz; ha[0] = yy * zz - yz * zy; ha[1] = yz * zx - yx * zz; ha[2] = yx * zy - yy * zx; ha[3] = 0f; ha[7] = 0f; ha[11] = 0f; ha[12] = j[3]; ha[13] = j[4]; ha[14] = j[5]; ha[15] = 1f } else M4.aim(ha, j[3], j[4], j[5], dx, dy, dz, ch[8], ch[9], ch[10])
            if (hands != 1f) { M4.copy(ha, w); M4.scale(ha, hands); f.put(HAND[i]); M4.copy(w, ha) } else f.put(HAND[i]) }
        val hp = f.bone(HIPS); val cy = cos(turn); val sy = sin(turn); val tumbling = abs(v[4]) > 40f
        for (i in 0..1) { val o = 22 + i * 4; val leg = f.hang(LEG[i]); val ho = (if (i == 0) -1f else 1f) * (hips - 1f) * .05f; leg[12] += hp[0] * ho; leg[13] += hp[1] * ho; leg[14] += hp[2] * ho; val sx = leg[12]; val s1 = leg[13]; val sz = leg[14]; var gx: Float; var gy: Float; var gz: Float
            // Feet stand on the ground and turn with the hips; in a roll or on the back they go with the body.
            if (tumbling) { M4.point(hp, v[o], v[o + 1] + .085f - .74f, v[o + 2], u); gx = u[0]; gy = u[1]; gz = u[2] } else { gx = v[0] * .5f + v[o] * cy + v[o + 2] * sy; gz = v[2] * .55f - v[o] * sy + v[o + 2] * cy; gy = v[o + 1] + .085f + (if (low > .05f && v[o + 1] > .05f) low * .6f else 0f) }
            reach(sx, s1, sz, gx, gy, gz, .315f * legLong, .320f * legLong, hp[8] + hp[0] * (if (i == 0) -.22f else .22f), hp[9] + .15f, hp[10] + hp[2] * (if (i == 0) -.22f else .22f), j); M4.aim(leg, sx, s1, sz, j[0] - sx, j[1] - s1, j[2] - sz, hp[8], hp[9], hp[10]); if (legLong != 1f || legThick != 1f) M4.scale(leg, legThick, legLong, legThick); f.put(LEG[i]); val sh = f.bone(SHIN[i]); M4.aim(sh, j[0], j[1], j[2], j[3] - j[0], j[4] - j[1], j[5] - j[2], hp[8], hp[9], hp[10]); if (legLong != 1f || legThick != 1f) M4.scale(sh, legThick, legLong, legThick); f.put(SHIN[i]); if (tumbling && (legLong != 1f || legThick != 1f)) M4.scale(sh, 1f / legThick, 1f / legLong, 1f / legThick)
            val fo = f.bone(FOOT[i]); if (tumbling) { M4.copy(sh, fo) } else { M4.one(fo); M4.rotY(fo, turn + (if (i == 0) -.16f else .16f)) }; fo[12] = j[3]; fo[13] = j[4]; fo[14] = j[5]; M4.rotX(fo, v[o + 3] * RAD); if (feet != 1f) M4.scale(fo, feet); f.put(FOOT[i]) } }
    /** A copy of how it stands right now, for the shapes a quick move leaves behind. */
    fun shadowCopy(rgb: Int): Figure { val g = Figure(figure.model); System.arraycopy(figure.bones, 0, g.bones, 0, g.bones.size); M4.copy(figure.at, g.at); g.shown = figure.shown; g.outline = 0f; g.shadow = false; g.tint[0] = ((rgb shr 16) and 255) / 255f; g.tint[1] = ((rgb shr 8) and 255) / 255f; g.tint[2] = (rgb and 255) / 255f; g.tint[3] = 1f; g.fade = .5f; return g }
}
