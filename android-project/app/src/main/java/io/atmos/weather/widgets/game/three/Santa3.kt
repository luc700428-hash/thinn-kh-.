package io.atmos.weather.widgets.game.three

import java.io.InputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Where Santa is this very moment. [air]: 0 on a roof, 1 up at his height; [done]: stops behind him, with the part of the way to the next. */
class SantaSpot(val lat: Float, val lon: Float, val heading: Float, val air: Float, val flying: Boolean, val giving: Boolean, val done: Float, val stops: Int)
/** A name to be written over the picture: which place, where on it (0…1), how clearly. */
class SantaLabel(val id: Int, val x: Float, val y: Float, val seen: Float)

/** The sleigh, nine reindeer and Santa. The way ahead is +z, the ground y = 0; [at] puts all of it into the scene. */
internal class Team3(models: Map<String, Model>) {
    val at = M4.new(); private val deer = models["deer"]!!; private val sled = Figure(models["sleigh"]!!).apply { outline = .7f; shadow = false }; val figures = ArrayList<Figure>()
    private val herd = List(9) { i -> Figure(deer).apply { outline = .6f; shadow = false; shown = setOf("main", "all", "body") + deer.parts.map { it.name }.filter { n -> n != (if (i == 8) "black" else "red") } } }
    private fun b(n: String) = deer.bone(n); private val BODY = b("body"); private val NECK = b("neck"); private val HEAD = b("head"); private val TAIL = b("tail"); private val FU = intArrayOf(b("foreUL"), b("foreUR")); private val FD = intArrayOf(b("foreDL"), b("foreDR")); private val HU = intArrayOf(b("hindUL"), b("hindUR")); private val HD = intArrayOf(b("hindDL"), b("hindDR"))
    private val sm = models["sleigh"]!!; private val SANTA = sm.bone("santa"); private val SHEAD = sm.bone("head"); private val HAT = sm.bone("hat"); private val AR = sm.bone("armR"); private val FR = sm.bone("foreR"); private val AL = sm.bone("armL"); private val FL = sm.bone("foreL")
    private var run = 0f; private var going = 1f; private var clock = 0f; var wave = 0f; private val r = Random(4)
    init { figures += sled; figures += herd }
    fun place(i: Int): FloatArray = floatArrayOf(if (i == 8) 0f else if (i % 2 == 0) .43f else -.43f, 0f, if (i == 8) 10.0f else 2.75f + (i / 2) * 1.80f)
    fun update(dt: Float, go: Boolean) { clock += dt; going += ((if (go) 1f else 0f) - going) * (1f - exp(-dt * 2.2f)); run += dt * (1.55f * going)
        val f = sled; M4.copy(at, f.at); val sway = sin(clock * .9f); val float = going * .10f * sin(clock * 1.7f); M4.move(f.at, 0f, float, 0f); M4.rotZ(f.at, going * .035f * sway); M4.rotX(f.at, going * .025f * sin(clock * 1.3f)); f.hang(0); f.put(0); var a = f.hang(SANTA); M4.rotZ(a, -going * .03f * sway); M4.rotX(a, .02f * sin(clock * 2.1f)); f.put(SANTA)
        // He looks about, and lifts his hand to whoever is watching.
        val turn = .32f * sin(clock * .45f) + .20f * sin(clock * .83f + 1f); val hi = smooth(sin(clock * .42f + wave) * 2.4f - .6f); a = f.hang(SHEAD); M4.rotY(a, -turn * (1f - hi) - 1.05f * hi); M4.rotX(a, .05f * sin(clock * 1.9f)); f.put(SHEAD); a = f.hang(HAT); M4.rotX(a, -.10f * going + .05f * sin(clock * 3.1f)); M4.rotZ(a, .06f * sin(clock * 2.3f)); f.put(HAT)
        a = f.hang(AR); M4.rotZ(a, -.95f * hi); M4.rotX(a, -.30f * hi); f.put(AR); a = f.hang(FR); M4.rotZ(a, -.75f * hi + .42f * hi * sin(clock * 7.5f)); f.put(FR); a = f.hang(AL); M4.rotX(a, .08f * sin(clock * 3.1f) * going); f.put(AL); f.hang(FL); f.put(FL)
        herd.forEachIndexed { i, g -> val p = place(i); val ph = (run + (i / 2) * .19f + (i % 2) * .43f + .07f * dice(i, 3)) * 2f * PI.toFloat(); val k = going; M4.copy(at, g.at); M4.move(g.at, p[0], -.02f + float * .7f + k * (.075f * sin(ph) + .04f * sin(clock * 1.1f + i)), p[2]); M4.scale(g.at, .90f); M4.rotX(g.at, -k * .055f * cos(ph)); g.hang(0); g.put(0); var q = g.hang(BODY); M4.rotX(q, -k * .06f * sin(ph + .6f)); g.put(BODY); q = g.hang(NECK); M4.rotX(q, k * (.16f + .10f * sin(ph + .4f)) + (1f - k) * .05f * sin(clock * 1.3f + i)); g.put(NECK); q = g.hang(HEAD); M4.rotX(q, -k * (.10f + .08f * sin(ph + .9f)) + (1f - k) * .10f * sin(clock * .9f + i * 2f)); M4.rotY(q, (1f - k) * .35f * sin(clock * .6f + i * 1.7f)); g.put(HEAD); q = g.hang(TAIL); M4.rotX(q, .25f * sin(ph * .5f + i)); g.put(TAIL)
            // A gallop through the air: fore legs together with a little lead, the hind legs half a turn later.
            for (s in 0..1) { val e = ph + s * .55f; q = g.hang(FU[s]); M4.rotX(q, k * (-.42f - .62f * sin(e))); g.put(FU[s]); q = g.hang(FD[s]); M4.rotX(q, k * (.55f + .55f * cos(e))); g.put(FD[s]); val h = ph + 2.7f + s * .5f; q = g.hang(HU[s]); M4.rotX(q, k * (.30f - .58f * sin(h))); g.put(HU[s]); q = g.hang(HD[s]); M4.rotX(q, k * (.42f + .42f * cos(h))); g.put(HD[s]) } } }
}

/**
 * Christmas Eve seen from above: the round world by night, its towns lit, and Santa flying over it at the
 * place where he really is. The eye flies behind the sleigh or draws back until the whole ball is in the
 * picture; every distance between is a view of its own. Runs on the stage's thread, a picture for each beat.
 */
internal class SantaWorld(private val map: () -> InputStream, private val shapes: () -> InputStream, private val where: (Long) -> SantaSpot, private val sunAt: (Long) -> FloatArray, private val route: FloatArray, private val along: FloatArray, private val stops: FloatArray, private val home: FloatArray?) : World3 {
    override val scene = Scene3(); private lateinit var team: Team3; private var home3: Figure? = null; private var globe: Globe3? = null; private val r = Random(5); private var clock = 0f; private var first = true
    /** 0: right behind the sleigh, 1: the whole ball. */ @Volatile var far = 0f; private var s = 0f
    /** Going round him and up or down (degrees), added to the usual place of the eye; and how far the ball is turned by hand. */ @Volatile var round = 0f; @Volatile var rise = 0f; @Volatile var overLat = 0f; @Volatile var overLon = 0f; @Volatile var turn = 0f; private var vr = 0f; private var vu = 0f; private var ola = 0f; private var olo = 0f; private var vt = 0f
    /** The ball held by hand: the place in its middle (NaN: it follows him), and how much nearer than whole it is seen, 1…[NEAREST]. */ @Volatile var pinLat = Float.NaN; @Volatile var pinLon = Float.NaN; @Volatile var zoom = 1f; private var pk = 0f; private var pla = 0f; private var plo = 0f; private var zz = 1f
    /** The place in the middle right now. */ @Volatile var midLat = 0f; @Volatile var midLon = 0f
    /** Lets go of the ball; it turns back to him. */ fun free() { pinLat = Float.NaN; pinLon = Float.NaN; zoom = 1f }
    /** Takes hold of the ball where it is. */ fun hold() { if (pinLat.isNaN()) { pinLat = midLat; pinLon = midLon } }
    /** Degrees of the ball for the height of the picture, at [z]. */ fun span(z: Float): Float = 2f * .364f * 112f / z / R * 57.2958f
    /** The time shown, for a look at another hour; null: now. */ @Volatile var time: (() -> Long)? = null; /** Written after every picture. */ @Volatile var labels: List<SantaLabel> = emptyList(); @Volatile var santaX = .5f; @Volatile var santaY = .5f; @Volatile var north = 0f; @Volatile var quiet = false
    private val up = FloatArray(3); private val fw = FloatArray(3); private val rt = FloatArray(3); private val q = FloatArray(4); private var head = Float.NaN; private var air = 1f; private var dust = 0f; private var snow = 0f; private var gift = 0f; private var lat = 0f; private var lon = 0f
    override fun enter(m: Models3, faces: Faces3) { val made = shapes().use { Model.read(it) }; team = Team3(made); home3 = made["pole"]?.let { Figure(it).apply { outline = .5f; shadow = false; palette[0] = .50f; palette[1] = .62f; palette[2] = .98f } }; globe = Globe3(WorldMap(map())).also { it.way(route, along); it.marks(stops) }; scene.globe = globe; first = true
        val d = scene.mood; d.set(d.sunCol, .92f, .84f, .74f); d.set(d.sky, .46f, .54f, .86f); d.set(d.low, .34f, .32f, .56f); d.set(d.shade, .62f, .68f, 1.02f); d.set(d.sun, .42f, .78f, .50f); d.fogNear = 900f; d.fogThick = 0f; d.shadow = false; d.night = true; d.stars = 1f; d.rim[0] = .72f; d.rim[1] = .84f; d.rim[2] = 1f; d.rim[3] = .62f; d.glow = 1.05f; d.corner = .45f; scene.figures.clear(); scene.figures.addAll(team.figures); home3?.let { scene.figures += it }; scene.soft = 0f }
    private fun axes(la: Float, lo: Float, h: Float, u: FloatArray, f: FloatArray, x: FloatArray) { WorldMap.ball(la, lo, u); val o = lo * RAD; val a = la * RAD; val e0 = cos(o); val e2 = -sin(o); val n0 = -sin(a) * sin(o); val n1 = cos(a); val n2 = -sin(a) * cos(o); val c = cos(h * RAD); val s = sin(h * RAD); f[0] = n0 * c + e0 * s; f[1] = n1 * c; f[2] = n2 * c + e2 * s; x[0] = e0 * c - n0 * s; x[1] = -n1 * s; x[2] = e2 * c - n2 * s }
    private fun turnTo(a: Float, b: Float, k: Float): Float { var d = (b - a) % 360f; if (d > 180f) d -= 360f; if (d < -180f) d += 360f; return a + d * k }
    override fun step(dt: Float, w: Int, h: Int) { val g = globe ?: return; clock += dt; val ms = time?.invoke() ?: System.currentTimeMillis(); val spot = where(ms); fun ease(k: Float): Float { return if (first || quiet) 1f else 1f - exp(-dt * k) }
        s += (far.coerceIn(0f, 1f) - s) * ease(3.2f); vr += (round - vr) * ease(9f); vu += (rise - vu) * ease(9f); ola += (overLat - ola) * ease(9f); olo += (overLon - olo) * ease(9f); vt += (turn - vt) * ease(9f); air += (spot.air - air) * ease(1.6f); if (head.isNaN() || abs(spot.lat) > 89.9f && !spot.flying) head = spot.heading; head = turnTo(head, spot.heading, ease(1.4f))
        // From far away north is up; close by it is the way he flies.
        val near = 1f - step(.30f, .92f, s); val top = step(.55f, 1f, s); var la = (spot.lat + (spot.lat.coerceIn(-52f, 62f) - spot.lat) * top + ola * (.25f + .75f * s)).coerceIn(-89.9f, 89.9f); var lo = spot.lon + olo
        // Held by hand the ball stays where it was put, however far he flies meanwhile.
        val pin = pinLat; val pon = pinLon; val held = !pin.isNaN() && !pon.isNaN(); if (held) { if (pk < .001f) { pla = midLat; plo = midLon }; val k = ease(16f); pla += (pin - pla) * k; plo = turnTo(plo, pon, k) }; pk = if (held) 1f else pk + (0f - pk) * ease(5f); if (pk < .001f) pk = 0f; la += (pla - la) * pk; lo = turnTo(lo, plo, pk); zz += ((if (s > .6f) zoom.coerceIn(1f, NEAREST) else 1f) - zz) * ease(16f); midLat = la; midLon = lo; val face = turnTo(0f, head, near) + vt * s
        axes(la, lo, face, up, fw, rt)
        // The eye in the frame of the place below it: up is +y, ahead −z.
        val flat = (if (w < h) 1f else .86f); val pitch0 = lerp(20f, 90f, smooth(s).pow(.85f)); val pitch = (pitch0 + vu * (1f - s)).coerceIn(4f, 90f); val dist = exp(lerp(kotlin.math.ln(9.6f * flat), kotlin.math.ln(112f), s.pow(.92f))) / zz; val lookY = R + lerp(1.1f, 3.9f, air) * (1f - s) + .9f * (1f - s); val lookZ = lerp(-1.0f, 0f, smooth(s * 1.6f)); /* A little to the side, so that the whole team is seen, and never quite still. */ val yaw = (VIEW + 7f * sin(clock * .11f) * (if (quiet) 0f else 1f) + vr) * RAD * (1f - step(.45f, .95f, s))
        val p = pitch * RAD; val lx = sin(yaw) * cos(p) * dist; var ly = lookY + sin(p) * dist; val lz = lookZ + cos(yaw) * cos(p) * dist; val floor = sqrt(max(0f, (R + 1.1f) * (R + 1.1f) - lx * lx - lz * lz)); if (ly < floor) ly = floor
        // The whole world is tipped towards the eye, so that looking straight down never turns the picture round.
        val tip = (pitch0 - 20f) * 90f / 70f * RAD; val c = cos(tip); val sn = sin(tip); fun ty(y: Float, z: Float): Float { return y * c - z * sn }; fun tz(y: Float, z: Float): Float { return y * sn + z * c }
        val e = scene.eye; e.x = lx; e.y = ty(ly, lz); e.z = tz(ly, lz); e.tx = 0f; e.ty = ty(lookY, lookZ); e.tz = tz(lookY, lookZ); e.fov = lerp(43f, 40f, s); e.roll = 0f; e.plain = false
        // From the ball to the scene: right to x, up to y, ahead to −z, then tipped.
        val m = g.at; for (i in 0..2) { val y = up[i]; val z = -fw[i]; m[i * 4] = rt[i] * R; m[i * 4 + 1] = ty(y, z) * R; m[i * 4 + 2] = tz(y, z) * R; m[i * 4 + 3] = 0f }; m[12] = 0f; m[13] = 0f; m[14] = 0f; m[15] = 1f
        fun back(x: Float, y: Float, z: Float, o: FloatArray) { for (i in 0..2) o[i] = (m[i * 4] * x + m[i * 4 + 1] * y + m[i * 4 + 2] * z) / (R * R) }; back(e.x, e.y, e.z, g.eye); val sun = sunAt(ms); for (i in 0..2) g.sun[i] = sun[i]
        // The moon stands ahead and to the side, so that it lies on the sea below.
        run { val a = lerp(.50f, .35f, s); val mx = .45f; val my = .62f; val mz = -.75f; val t = FloatArray(3); back(mx * R, ty(my, mz) * R * a + my * R * (1f - a), tz(my, mz) * R * a + .5f * R * (1f - a), t); val l = sqrt(t[0] * t[0] + t[1] * t[1] + t[2] * t[2]); for (i in 0..2) g.moon[i] = t[i] / l }
        // Santa and his team where he is, a little above the ground, larger the farther off the eye is.
        val su = FloatArray(3); val sf = FloatArray(3); val sx = FloatArray(3); axes(spot.lat.coerceIn(-89.99f, 89.99f), spot.lon, head, su, sf, sx); fun out(v: FloatArray, i: Int): Float { return m[i] * v[0] + m[4 + i] * v[1] + m[8 + i] * v[2] }; val size = exp(lerp(kotlin.math.ln(.40f), kotlin.math.ln(1.25f), smooth(s))) / sqrt(zz); val high = R + lerp(.03f, 3.7f, air) * lerp(1f, .45f, s)
        val t = team.at; for (i in 0..2) { val u = out(su, i) / R; val f = out(sf, i) / R; t[4 + i] = u * size; t[8 + i] = f * size; t[12 + i] = u * high }; t[0] = (t[5] * t[10] - t[6] * t[9]) / size; t[1] = (t[6] * t[8] - t[4] * t[10]) / size; t[2] = (t[4] * t[9] - t[5] * t[8]) / size; t[3] = 0f; t[7] = 0f; t[11] = 0f; t[15] = 1f
        // 2026-12-24 (「完全沒移動」): on a ball this large even 4,000 km/h is a hundredth of a step a second, so close by
        // he seemed to hang still. Where he is stays true; clouds, waves, the grain of the ground and what he leaves
        // or comes to stream past at the speed one feels up there. From afar nothing of it is left.
        val close = 1f - step(.15f, .55f, s); val rush = if (quiet || !spot.flying || spot.giving) 0f else RUSH * (.25f + .75f * air) * close; pace += (rush - pace) * ease(1.2f); if (pace > 1e-5f) stream(g.flow, su, sf, pace * dt)
        // His home stands on the ice at the pole; close by it is soon left behind, and comes up again at the end of the night.
        val gone = (90f - spot.lat) * RAD * lerp(1f, APART, close); val back = if (spot.done < 1f) -1f else 1f; val hidden = close > .02f && gone > 1.1f
        home3?.let { f -> if (close > .02f && gone > .0005f) { val b = gone.coerceAtMost(1.2f); val cb = cos(b); val sb = sin(b); val u0 = su.copyOf(); val f0 = sf.copyOf(); for (i in 0..2) { su[i] = u0[i] * cb + f0[i] * back * sb; sf[i] = f0[i] * cb - u0[i] * back * sb } } else axes(89.99f, 0f, 180f, su, sf, sx); val k = lerp(.40f, .62f, s); for (i in 0..2) { val u = out(su, i) / R; val v = out(sf, i) / R; f.at[4 + i] = u * k; f.at[8 + i] = v * k; f.at[12 + i] = u * (R + .02f) }; val a = f.at; a[0] = (a[5] * a[10] - a[6] * a[9]) / k; a[1] = (a[6] * a[8] - a[4] * a[10]) / k; a[2] = (a[4] * a[9] - a[5] * a[8]) / k; a[3] = 0f; a[7] = 0f; a[11] = 0f; a[15] = 1f; f.still(); f.visible = !hidden && (close > .02f || g.eye[1] > .2f) }
        // The sleigh itself stands where he is; the team goes on ahead of it.
        M4.move(t, 0f, 0f, lerp(-1.5f, -4.5f, smooth(s))); team.update(dt, spot.flying && !spot.giving)
        M4.point(m, 0f, 0f, 0f, q); g.face[0] = -.44f; g.face[1] = -.075f; g.face[2] = -.90f; g.face[3] = 1f - step(.15f, .50f, s); g.cloudTurn = clock * .0016f; g.clouds = lerp(.80f, 1f, s); val thin = 1f / zz.pow(.75f); g.line = lerp(.00075f, .0030f, s) * thin; g.town = lerp(.0060f, .0175f, s) * thin; g.wayWide = lerp(.0011f, .0062f, s) * thin; g.markSize = lerp(.0085f, .024f, s) * thin; g.flown = spot.done; g.ahead = if (spot.stops > 0 || spot.flying) spot.done.toInt() + 4f else 3f; g.marked = spot.stops; sparkle(dt, spot, size, s); scene.time += dt; val b = scene.sparks; e.ready(w / h.toFloat()); for (i in 0..2) { b.right[i] = e.right[i]; b.up[i] = e.up[i] }; b.update(dt); write(m, spot, w, h); first = false }
    private var pace = 0f; private val ax = FloatArray(3)
    /** Turns [m] so that what lies below [u] goes back against the way [f], by [a] (radians). */
    private fun stream(m: FloatArray, u: FloatArray, f: FloatArray, a: Float) { ax[0] = f[1] * u[2] - f[2] * u[1]; ax[1] = f[2] * u[0] - f[0] * u[2]; ax[2] = f[0] * u[1] - f[1] * u[0]; val c = cos(a); val n = sin(a)
        for (k in 0..2) { val o = k * 4; val x = m[o]; val y = m[o + 1]; val z = m[o + 2]; val d = (ax[0] * x + ax[1] * y + ax[2] * z) * (1f - c); val rx = x * c + (ax[1] * z - ax[2] * y) * n + ax[0] * d; val ry = y * c + (ax[2] * x - ax[0] * z) * n + ax[1] * d; val rz = z * c + (ax[0] * y - ax[1] * x) * n + ax[2] * d; val l = sqrt(rx * rx + ry * ry + rz * rz); m[o] = rx / l; m[o + 1] = ry / l; m[o + 2] = rz / l } }
    private var wisp = 0f
    /** Star dust from the runners, flakes that rush by, and parcels when he stands on a roof. */
    private fun sparkle(dt: Float, spot: SantaSpot, size: Float, s: Float) { val t = team.at; val b = scene.sparks; if (quiet) { b.clear(); return }; val fast = spot.flying && !spot.giving; fun at(x: Float, y: Float, z: Float): FloatArray { M4.point(t, x, y, z, q); return q }; val bx = -t[8] / size; val by = -t[9] / size; val bz = -t[10] / size
        if (fast) { dust += dt * 95f; while (dust > 1f) { dust -= 1f; val left = r.nextInt(3); val v = at(if (left == 2) (r.nextFloat() - .5f) * .9f else (if (left == 0) .5f else -.5f), .10f + r.nextFloat() * .25f, -1.5f + r.nextFloat() * 2.4f); val k = (3.4f + r.nextFloat() * 3.2f) * size; val j = .5f * size; b.add(if (r.nextInt(4) == 0) Sparks3.GLINT else Sparks3.GLOW, v[0], v[1], v[2], bx * k + (r.nextFloat() - .5f) * j, by * k + (r.nextFloat() - .5f) * j, bz * k + (r.nextFloat() - .5f) * j, (.10f + r.nextFloat() * .13f) * size, .9f + r.nextFloat() * 1.1f, if (r.nextInt(3) == 0) 0xFFF6D8 else 0xFFC24A, .9f, .0f, .3f) }
            if (r.nextFloat() < dt * 26f) { val i = r.nextInt(9); val p = team.place(i); val v = at(p[0] + (r.nextFloat() - .5f) * .3f, .1f, p[2] - .3f); b.add(Sparks3.GLINT, v[0], v[1], v[2], bx * 1.4f * size, by * 1.4f * size, bz * 1.4f * size, .16f * size, .45f, 0xDDF0FF, .8f) } }
        if (spot.giving) { gift += dt * 5f; while (gift > 1f) { gift -= 1f; val v = at((r.nextFloat() - .5f) * 1.2f, 1.9f, -.7f + (r.nextFloat() - .5f) * .6f); val u = 1f / size; b.add(if (r.nextBoolean()) Sparks3.STAR else Sparks3.HEART, v[0], v[1], v[2], t[4] * u * .9f + (r.nextFloat() - .5f) * .7f * size, t[5] * u * .9f, t[6] * u * .9f + (r.nextFloat() - .5f) * .7f * size, .17f * size, 1.4f, intArrayOf(0xFFD34D, 0xFF7A8A, 0x8FE3B0, 0x9CC8FF)[r.nextInt(4)], 1f, .3f, .8f) } }
        val v = team.at; val n = at(0f, 1.42f, 10.88f); if (fast || spot.air > .0f || true) b.add(Sparks3.GLOW, n[0], n[1], n[2], 0f, 0f, 0f, .24f * size * (1f + .12f * sin(clock * 6f)), .05f, 0xFF3A22, .55f)
        // Flakes in the wind, only where the eye flies along.
        if (s < .45f) { snow += dt * 70f * (1f - s * 2f); val e = scene.eye
            // Shreds of cloud that come towards him and are gone.
            if (fast && spot.air > .3f) { wisp += dt * 4.5f * (1f - s * 2f); while (wisp > 1f) { wisp -= 1f; val side = (r.nextFloat() - .5f) * 22f; val low = -1.5f - r.nextFloat() * 1.9f; val v = at(0f, 0f, 0f); val x = v[0]; val y = v[1]; val z = v[2]; val rx = t[0] / size; val ry = t[1] / size; val rz = t[2] / size; val ux = t[4] / size; val uy = t[5] / size; val uz = t[6] / size; for (q in 0..7) { val a = side + (r.nextFloat() - .5f) * 3.4f; val u = low + (r.nextFloat() - .35f) * .55f; val o = 13f + (r.nextFloat() - .5f) * 3.4f; b.add(Sparks3.GLOW, x - bx * o + rx * a + ux * u, y - by * o + ry * a + uy * u, z - bz * o + rz * a + uz * u, bx * 7f, by * 7f, bz * 7f, .9f + r.nextFloat() * 1.1f, 3.4f, 0x8FA6E6, .16f) }
                if (r.nextInt(3) == 0) b.add(Sparks3.STREAK, x - bx * 9f + rx * side * .5f + ux * (r.nextFloat() * 5f - 2.5f), y - by * 9f + ry * side * .5f + uy * (r.nextFloat() * 5f - 2.5f), z - bz * 9f + rz * side * .5f + uz * (r.nextFloat() * 5f - 2.5f), bx * 17f, by * 17f, bz * 17f, .016f, 1.1f, 0xDCE8FF, .38f, stretch = .06f) } }
            while (snow > 1f) { snow -= 1f; val k = if (fast) 10f else 1.2f; b.add(Sparks3.FLAKE, e.tx + (r.nextFloat() - .5f) * 15f, e.ty + (r.nextFloat() - .35f) * 8f, e.tz + (r.nextFloat() - .6f) * 13f, bx * k + (r.nextFloat() - .5f) * .6f, by * k - .35f, bz * k + (r.nextFloat() - .5f) * .6f, .035f + r.nextFloat() * .035f, 1.5f, 0xF4F8FF, .85f, 0f, 0f, 0f, 1f) } }
        home?.let { h -> if (r.nextFloat() < dt * 3f) { val m = globe!!.at; val x = m[0] * h[0] + m[4] * h[1] + m[8] * h[2]; val y = m[1] * h[0] + m[5] * h[1] + m[9] * h[2]; val z = m[2] * h[0] + m[6] * h[1] + m[10] * h[2]; b.add(Sparks3.RING, x * 1.012f, y * 1.012f, z * 1.012f, 0f, 0f, 0f, lerp(.22f, 1.1f, s), 1.3f, 0x6FC0FF, .75f, 0f, 0f, 1.7f) } } }
    /** Which names can be read: only on this side of the ball, not on top of one another, more of them the closer one is. */
    private fun write(m: FloatArray, spot: SantaSpot, w: Int, h: Int) { val e = scene.eye; val g = globe!!; e.see(team.at[12], team.at[13], team.at[14], q); santaX = q[0]; santaY = q[1]; e.see(m[4] * 1.02f, m[5] * 1.02f, m[6] * 1.02f, q); val nx = q[0]; val ny = q[1]; north = atan2((nx - .5f) * w, (.5f - ny) * h) / RAD
        val out = ArrayList<SantaLabel>(24); val el = sqrt(g.eye[0] * g.eye[0] + g.eye[1] * g.eye[1] + g.eye[2] * g.eye[2]); fun seen(x: Float, y: Float, z: Float): Float { val f = (x * g.eye[0] + y * g.eye[1] + z * g.eye[2]) / el - 1f / el; return clamp(f * 9f) }
        fun put(id: Int, a: FloatArray, o: Int) { val x = a[o]; val y = a[o + 1]; val z = a[o + 2]; val f = seen(x, y, z); if (f < .05f) return; if (!e.see((m[0] * x + m[4] * y + m[8] * z) * 1.02f, (m[1] * x + m[5] * y + m[9] * z) * 1.02f, (m[2] * x + m[6] * y + m[10] * z) * 1.02f, q)) return; if (q[0] < .01f || q[0] > .99f || q[1] < .02f || q[1] > .98f) return; out += SantaLabel(id, q[0], q[1], f) }
        home?.let { put(-1, it, 0) }; for (i in 0 until stops.size / 3) put(i, stops, i * 3); labels = out }
    companion object { /** Turns of the ball a second (radians) that stream past below. */ const val RUSH = .060f; /** How much farther his home seems behind him than it is, close by. */ const val APART = 110f; /** From how far round (degrees) the eye follows him by itself. */ const val VIEW = 34f; const val NEAREST = 5f; /** How large the ball is, in the measure of the scene. */ const val R = 40f }
}
