package io.atmos.weather.melt

import io.atmos.weather.isle.Island
import io.atmos.weather.isle.Orbit
import io.atmos.weather.sky.StarSky
import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** The five pages of the one strip, in their order. */
internal enum class Subject(val label: String) { DAY("今天"), RAIN("雨"), ISLE("臺灣"), SAFE("平安"), SKY("天與海") }
/** What a page's picture can be. */
internal enum class Pic { RIDGE, CALM, GLOBE, SKY, STORM, QUAKE, RAINISLE, ISLE }

/** Where the pages stand. The screen writes it once a frame, the painter reads it; a number read a frame late does no harm. */
internal class MeltPlace {
    /** Which page, with a fraction while a finger is between two. */ @Volatile var pos = 0f
    /** How far the picture has grown to the whole screen, and on which page. */ @Volatile var full = 0f; @Volatile var fullPage = 0
    /** All in dp: the canvas, where the picture begins, how high it is, what the words below take when it fills the screen. */ @Volatile var wide = 400f; @Volatile var high = 800f; @Volatile var top = 104f; @Volatile var stage = 360f; @Volatile var foot = 250f
    val scroll = FloatArray(5); /** The time strip of each page: a time in seconds since 1970, or seconds since a quake began. */ val time = DoubleArray(5); /** The same as a share of the strip. */ val part = FloatArray(5)
    @Volatile var dark = 1f; @Volatile var still = false
}

/** One page's own picture: what it aims at and how far it has come. Only the painting thread touches it. */
internal class Look {
    var pic: Pic? = null; var from: Pic? = null; var melt = 1f; var spin = 0f; var spinV = 0f; var tip = 0f; var zoom = 1f; var near = 0f; var nearGo = 0f; val l = FloatArray(4); val lGo = FloatArray(4); val c = FloatArray(36); val cGo = FloatArray(36); var ramp = 1f; var heat0 = 5f; var heat1 = 34f; var look = 0f; var lookGo = 0f; var turn = 0f; var held = false; var field = 0f; var fieldGo = 0f; var thick = .85f; var thickGo = .85f
    fun show(p: Pic, now: Boolean) { if (pic == p) return; from = if (now) null else pic; pic = p; melt = if (from == null) 1f else 0f }
    fun settle() { near = nearGo; lGo.copyInto(l); cGo.copyInto(c); look = lookGo; field = fieldGo; thick = thickGo; melt = 1f; from = null }
}

/** Puts together, for every frame, what the one canvas shows and from where. */
internal class MeltScene(val land: Island) {
    val place = MeltPlace(); val looks = Array(5) { Look() }; var film: RadarFilm? = null; var field: IsleField? = null; var light: DayLight? = null; var storm: StormWay? = null; var world: WorldRain? = null
    var youX = 0f; var youZ = 0f; var lat = 23.7; var lon = 121.0; /** A wave set free: x, z, strength; its age is the time strip of 平安. */ var wave: FloatArray? = null
    /** Height of the waves in metres and their period in seconds, hour after hour from [seaFrom]. */ var seaFrom = 0L; var seaHeight = FloatArray(0); var seaPeriod = FloatArray(0); /** Cloud over the place, 0…1, for the sky. */ var cloudy = 0f; private var clouds = 0f
    var time = 0f; var seen = 0f; private var gleam = 2f; private var gleamPower = 0f; private val sun = FloatArray(4); private val moon = FloatArray(4); private val a = FloatArray(16); private val b = FloatArray(16); private val radar = FloatArray(4); private val hour = FloatArray(3); private val eye = FloatArray(5); private val world3 = FloatArray(3)
    /** 0…1: how much of the picture is there; below a hundredth nothing has to be painted. */ var fade = 1f; private set
    /** Which picture the words lie over, and how clearly they may be seen. */ var worded: Pic? = null; var words = 0f; val wordPose = Pose()
    /** Light that runs over the points once, as a page comes to rest. */ fun flash(power: Float = 1f) { gleam = -1.9f; gleamPower = power }

    /** False: nothing of it can be seen now. */
    fun step(dt: Float, wpx: Int, hpx: Int, m: Moment): Boolean {
        val p = place; if (!p.still) time += dt; seen = if (p.still) 1f else min(1f, seen + dt / 1.05f); val e = if (p.still) 1f else 1f - exp(-dt * 5f)
        for (i in 0..4) { val k = looks[i]; if (k.melt < 1f) k.melt = if (p.still) 1f else min(1f, k.melt + dt / .85f); if (p.full < .02f || p.fullPage != i) { k.spin -= k.spin * e; k.spinV = 0f; k.tip -= k.tip * e; if (!k.held) k.zoom += (1f - k.zoom) * e * .6f } else if (!k.held) { k.spin += k.spinV * dt; k.spinV *= exp(-dt * 2.4f) }
            k.near += (k.nearGo - k.near) * (if (p.still) 1f else 1f - exp(-dt * 4.2f)); k.look += (k.lookGo - k.look) * (if (p.still) 1f else 1f - exp(-dt * 4f)); k.field += (k.fieldGo - k.field) * e; k.thick += (k.thickGo - k.thick) * e; for (j in 0..3) k.l[j] += (k.lGo[j] - k.l[j]) * e; for (j in 0..35) k.c[j] += (k.cGo[j] - k.c[j]) * e }
        clouds += (cloudy - clouds) * e; if (gleam < 1.9f) gleam += dt * 3.1f
        val pos = p.pos.coerceIn(0f, 4f); val n = (pos + .5f).toInt().coerceIn(0, 4); val i = pos.toInt().coerceIn(0, 3); val f = pos - i; val two = f > .002f && f < .998f; val own = looks[n]; val show = own.pic ?: Pic.RIDGE
        if (two) { val x = looks[i]; val y = looks[i + 1]; pose(i, x.pic ?: Pic.RIDGE, wpx, hpx, m.a); pose(i + 1, y.pic ?: Pic.ISLE, wpx, hpx, m.b); m.mix = f } else if (own.melt < 1f && own.from != null) { pose(n, own.from!!, wpx, hpx, m.a); pose(n, show, wpx, hpx, m.b); m.mix = own.melt } else { pose(n, show, wpx, hpx, m.a); m.mix = 0f }
        fade = max(m.a.sh[3], if (m.mix > 0f) m.b.sh[3] else 0f); val top = if (two) (if (f < .5f) m.a else m.b) else if (m.mix > 0f) m.b else m.a; worded = show; words = top.sh[3] * (if (two) max(0f, 1f - min(f, 1f - f) * 5f) else 1f) * Orbit.ramp(.72f, 1f, own.melt) * Orbit.ramp(.8f, 1f, seen); wordPose.copy(top)
        m.time = time; m.dark = p.dark; m.seen = seen; m.you[0] = youX; m.you[1] = youZ; m.you[2] = .8f + .2f * sin(time * 2.6f)
        // The radar's own minute on the rain page; on the island page the hours to come.
        val rainAt = p.time[1]; val fl = film; if (fl != null) fl.at(rainAt, radar) else radar.fill(0f); radar.copyInto(m.radar); val isleAt = if (two) (if (i == 1) rainAt * (1 - f) + p.time[2] * f else p.time[2]) else if (n == 1) rainAt else p.time[2]; field?.at(isleAt, hour); hour.copyInto(m.air)
        world?.let { it.at(p.time[1], world3); m.world = world3[2] }
        // The sun or the moon of the moment lights the mountains.
        val at = p.time[if (n == 3) 2 else n].let { if (n == 3) (light?.from ?: 0L) + DayLight.BACK.toDouble() else it }; val dl = light; if (dl != null) { dl.at(at, sun, moon); val day = Orbit.ramp(-.06f, .10f, sun[1]); val mu = if (moon[1] > .05f) 1f else 0f; fun ray(k: Int, rest: Float) = sun[k] * day + (moon[k] * mu + rest * (1 - mu)) * (1 - day)
            val x = ray(0, -.62f); val y = max(.34f, ray(1, .52f)); val z = ray(2, -.58f); val l = kotlin.math.sqrt(x * x + y * y + z * z); val g = if (p.still) 1f else 1f - exp(-dt * 7f); m.sun[0] += (x / l - m.sun[0]) * g; m.sun[1] += (y / l - m.sun[1]) * g; m.sun[2] += (z / l - m.sun[2]) * g; m.sun[3] += (sun[3] * day - m.sun[3]) * g }
        storm?.let { it.at(p.time[3], eye); m.storm[0] = land.x(eye[1].toDouble()); m.storm[1] = land.z(eye[0].toDouble()); m.storm[2] = if (eye[4].isNaN()) 240f else eye[4].coerceIn(150f, 420f); m.storm[3] = 1f } ?: run { m.storm[3] = 0f }
        m.waves.fill(0f); wave?.let { m.waves[0] = it[0]; m.waves[1] = it[1]; m.waves[2] = p.time[3].toFloat(); m.waves[3] = it[2] }
        sky(m, looks[4]); val h = looks[p.fullPage]; val drag = if (h.held) min(1f, abs(h.spinV) * .5f) else 0f
        if (gleam < 1.9f) { m.gleam[0] = gleam; m.gleam[1] = gleamPower * .85f } else { m.gleam[0] = sin(h.spin * 1.7f) * 1.1f; m.gleam[1] += (drag * .5f - m.gleam[1]) * e }
        return fade > .01f }

    private fun sky(m: Moment, k: Look) { val at = place.time[4]; val dl = light ?: return; val s = FloatArray(4); val o = FloatArray(4); dl.at(at, s, o); val day = s[1] > -.03f; val v = if (day) s else o
        // By day the sun crosses the picture, by night the moon; both rise on the left and set on the right, as one sees them looking south.
        val az = kotlin.math.atan2(v[0], v[2]); val alt = kotlin.math.asin(v[1].coerceIn(-1f, 1f)); val y0 = -46f + 160f * sin(max(0f, alt)).pow(.62f) + min(0f, alt) * 700f; val way = -az / (PI.toFloat() * .56f)
        // High up it keeps to the right, clear of the words in the other corner.
        val high = Orbit.ramp(10f, 70f, y0); val x0 = ((way * 54f + 30f) * (1f - high) + (way * 32f + 54f) * high) * (1f - .45f * max(0f, -k.look)); val turn = -k.spin; val star = max(0f, k.look); val rel = wrap(kotlin.math.atan2(v[0], -v[2]) - (PI.toFloat() + turn))
        m.body[0] = x0 * (1 - star) + rel * 245f * star; m.body[1] = y0 * (1 - star) + (4f + alt * 190f) * star; m.body[2] = if (day) 1f else 0f; m.body[3] = o[3]
        val hours = seaHeight.size; if (hours > 0) { val q = ((at - seaFrom) / 3600.0).toFloat().coerceIn(0f, hours - 1f); val a = q.toInt(); val b = min(a + 1, hours - 1); val w = q - a; m.sea[0] = seaHeight[a] * (1 - w) + seaHeight[b] * w; if (seaPeriod.size == hours) m.sea[1] = seaPeriod[a] * (1 - w) + seaPeriod[b] * w }
        // Stars: the sky's own turning, then the way one looks. East, north, up becomes right, up, towards the eye.
        if (place.dark > .02f && (looks[4].pic == Pic.SKY)) { val r = StarSky.skyToHorizon(Instant.ofEpochSecond(at.toLong()), lat, lon); val c = cos(turn); val n = sin(turn); for (j in 0..2) { val e = r[j].toFloat(); val no = r[3 + j].toFloat(); val u = r[6 + j].toFloat(); val x = -e; val z = no; m.sky[j * 4] = x * c - z * n * -1f; m.sky[j * 4 + 1] = u; m.sky[j * 4 + 2] = z * c + x * n * -1f } } }
    private fun wrap(a: Float): Float = Math.IEEEremainder(a.toDouble(), 2 * PI).toFloat()

    /** Fits what page [n] shows into its frame, on any screen. */
    private fun pose(n: Int, pic: Pic, wpx: Int, hpx: Int, o: Pose) { val p = place; val k = looks[n]; val w = p.wide; val h = p.high; val f = if (p.fullPage == n) p.full else 0f; val st = p.stage + (max(p.stage, h - p.top - p.foot) - p.stage) * f; val y = p.scroll[n]; val mid = p.top + st * .5f - y * .88f; val sway = if (p.still) 0f else sin(time * .13f) * .05f; val asp = w / st
        o.l.fill(0f); o.k.fill(0f); o.e.fill(0f); o.e[2] = 235f; o.e[3] = 1f; o.sh[3] = 1f - Orbit.ramp(p.stage * .35f, p.stage * .95f, y); var u = .5f; var dot = 1f
        fun cam(d0: Float, yaw: Float, pitch: Float, x: Float, ty: Float, z: Float, need: Float = .72f, exact: Float = 0f) { val dist = (if (exact > 0f) exact else d0 * h / st * max(1f, need / asp)) / k.zoom; val q = (pitch + k.tip).coerceIn(.02f, 1.45f); val t = yaw + (if (pic == Pic.SKY || pic == Pic.GLOBE) 0f else k.spin); Orbit.look(b, x + sin(t) * cos(q) * dist, ty + sin(q) * dist, z + cos(t) * cos(q) * dist, x, ty, z); Orbit.lens(a, FOV, wpx / hpx.toFloat(), max(1f, dist * .05f), dist * 6 + 600); Orbit.mul(o.m, a, b) }
        val across = 2 * tan(FOV / 2) * w / h
        when (pic) {
            Pic.RIDGE -> { o.kind = Pose.SHEET; cam(0f, 0f, .46f, 0f, 34f, 0f, exact = 330f * w / max(120f, w - 40f) / across); var lo = 1f; var hi = 0f; for (j in 0..32) { lo = min(lo, k.c[j]); hi = max(hi, k.c[j]) }; o.e[0] = (78f / 62f / max(.16f, hi - lo)).coerceIn(1f, 2.6f) * min(1f, st / 340f); o.e[1] = max(0f, lo - .1f); o.e[2] = k.heat0; o.e[3] = k.heat1; o.k[2] = p.part[n]; o.k[3] = k.ramp; k.c.copyInto(o.c); dot = (w / 430f).coerceIn(1f, 1.5f) }
            Pic.CALM -> { o.kind = Pose.SHEET; cam(0f, 0f, .62f, 0f, 0f, 0f, exact = 345f / across); o.e[0] = 1f; o.e[2] = 13f; o.e[3] = 29f; dot = (w / 430f).coerceIn(1f, 1.5f) }
            Pic.GLOBE -> { o.kind = Pose.GLOBE; cam(400f, 0f, 0f, 0f, 0f, 0f, .92f); o.e[0] = -2.11f + k.spin; o.e[1] = 0f; o.l[1] = 1f }
            Pic.SKY -> { o.kind = Pose.SKY; val q = k.look; cam(430f * (1 - .28f * max(0f, -q)), 0f, .14f + ((if (q > 0) .02f else .24f) - .14f) * abs(q), 44f * min(0f, q), 60f + (if (q > 0) 62f else 22f) * q, 0f, .6f); o.k[0] = Orbit.ramp(.3f, 1f, clouds) * .8f; o.k[3] = q }
            Pic.STORM -> { o.kind = Pose.STORM; val s = storm; var x = 50f; var z = 56f; var d = 980f; if (s != null) { s.at(p.time[3], eye); val sx = land.x(eye[1].toDouble()); val sz = land.z(eye[0].toDouble()); val far = hypot(sx - youX, sz - youZ); x = youX + (sx - youX) * .52f; z = youZ + (sz - youZ) * .52f; d = max(760f, 2.35f * (far + 160f)) }; cam(d, .06f + sway, .86f, x, 0f, z, .78f) }
            Pic.QUAKE -> { o.kind = Pose.ISLE; cam(620f, .1f + sway, .8f, 4f, 0f, 8f); o.k[0] = 1f; u = .53f }
            Pic.RAINISLE, Pic.ISLE -> { o.kind = Pose.ISLE; val e = k.near * k.near * (3 - 2 * k.near); val far = if (pic == Pic.ISLE) 590f else 610f; val x = 6f + (youX - 1 - 6f) * e; val z = 8f + (youZ - 8f) * e; k.l.copyInto(o.l); o.k[1] = Orbit.ramp(.35f, 1f, k.near); o.k[2] = k.field; o.e[0] = (youX - 1) * e; o.e[1] = 8f + (youZ - 8f) * e; o.e[2] = exp(ln(235f) + (ln(46f) - ln(235f)) * e); o.e[3] = k.thick; u = .53f - .03f * e; cam(exp(ln(far) + (ln(80f) - ln(far)) * e), .1f + sway * (1 - .6f * e), .94f - .2f * e, x, 0f, z) }
        }
        o.sh[0] = u * 2 - 1; o.sh[1] = 1 - mid / h * 2; o.sh[2] = hpx / 2f / tan(FOV / 2) * dot }

    /** The height a place has in the picture that is seen now. */
    fun lift(high: Float) = high * Island.EX * (1 - .45f * looks[place.pos.plus(.5f).toInt().coerceIn(0, 4)].near)
    companion object { const val FOV = .62f }
}
