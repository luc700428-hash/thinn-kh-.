package io.atmos.weather.melt

import io.atmos.weather.widgets.game.three.Gl
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

/** What a picture is made of and from where it is seen. */
internal class Pose {
    /** 0 the island, 1 the sheet, 2 a storm, 3 the sky over the sea, 4 the globe. */ var kind = 0
    val m = FloatArray(16); /** Shift to the side and up, the size of a point, how much of it is there. */ val sh = floatArrayOf(0f, 0f, 1f, 1f)
    /** Temperature, rain, wind, cloud. */ val l = FloatArray(4); val k = FloatArray(4); val e = FloatArray(4); val c = FloatArray(36)
    fun copy(o: Pose) { kind = o.kind; o.m.copyInto(m); o.sh.copyInto(sh); o.l.copyInto(l); o.k.copyInto(k); o.e.copyInto(e); o.c.copyInto(c) }
    companion object { const val ISLE = 0; const val SHEET = 1; const val STORM = 2; const val SKY = 3; const val GLOBE = 4 }
}
/** Everything of one moment. */
internal class Moment {
    val a = Pose(); val b = Pose(); var mix = 0f; var time = 0f; var dark = 1f; var seen = 1f
    val radar = FloatArray(4); val air = FloatArray(4); val sun = floatArrayOf(-.6f, .55f, -.55f, 0f); val you = FloatArray(4); val storm = FloatArray(4); val sea = floatArrayOf(.8f, 6f, 0f, 0f); val body = FloatArray(4); val sky = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }; val waves = FloatArray(16); val gleam = FloatArray(4); var world = 0f
}

/** Paints a [Moment] in points of light. The picture is see-through: the page lies behind it. */
internal class MeltPainter(private val gl: Gl, private val points: MeltPoints) {
    private class Mesh(val vao: Int, val count: Int, val buffer: Int)
    private val program = gl.program(MeltShader.VERTEX, MeltShader.FRAGMENT); private val at = HashMap<String, Int>(); private fun loc(n: String) = at.getOrPut(n) { gl.loc(program, n) }
    private val names = Array(2) { i -> Array(7) { k -> "u" + arrayOf("Kind", "M", "Sh", "L", "K", "E", "C")[k] + "[" + (if (k == 6) i * 9 else i) + "]" } }
    private val ground = mesh(points.ground); private var less: Mesh? = null; private val sea = mesh(points.sea); private val air = mesh(points.air); private var near: Mesh? = null; private var roads: Mesh? = null; private var stars: Mesh? = null
    private val textures = IntArray(7); private var film: RadarFilm? = null; private var field: IsleField? = null; private val curves = FloatArray(72)
    /** 1: every point; less where the phone needs it. */ var keep = 1f; /** Points painted last. */ var count = 0; private set
    init { gl.use(program); for (i in SAMPLERS.indices) { textures[i] = gl.texture(); image(i, 2, 1, 1, ByteArray(1)); gl.i1(loc(SAMPLERS[i]), i) }; image(4, 2, points.land.nx, points.land.nz, points.heights()); val l = points.land; gl.f4(loc("uHi"), l.x0, l.z0, l.nx * l.step, l.nz * l.step); gl.f1(loc("uNV"), 1f); gl.f4(loc("uRG"), 480f, 480f, 1f, 1f); gl.f4(loc("uAG"), 1f, 1f, 1f, 1f); gl.f4(loc("uAO"), 0f, 0f, 1f, 1f); gl.f4(loc("uGeo"), 0f, 0f, 1f, 1f) }
    private fun direct(b: ByteArray): ByteBuffer { val d = ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()); d.put(b); d.flip(); return d }
    private fun image(unit: Int, kind: Int, w: Int, h: Int, b: ByteArray) { gl.image(textures[unit], kind, w, h, direct(b), false, false); gl.bindTexture(unit, textures[unit]) }
    private fun mesh(d: Dots): Mesh { val v = gl.vao(); gl.bindVao(v); val b = gl.buffer(); val data = ByteBuffer.allocateDirect(maxOf(4, d.data.size * 4)).order(ByteOrder.nativeOrder()); data.asFloatBuffer().put(d.data); gl.fill(0, b, data, false); val s = Dots.WIDE * 4; gl.attrib(0, 3, 0, s, 0); gl.attrib(1, 4, 0, s, 12); gl.attrib(2, 3, 0, s, 28); gl.attrib(3, 2, 0, s, 40); gl.bindVao(0); return Mesh(v, d.count, b) }
    private fun drop(m: Mesh?) { m ?: return; gl.delete(intArrayOf(m.buffer), IntArray(0), IntArray(0), intArrayOf(m.vao), IntArray(0), IntArray(0)) }

    fun take(f: RadarFilm) { film = f; image(0, 2, f.width, f.height, f.pixels); image(1, 0, 40, 40 * f.count, f.flow); gl.use(program); gl.f1(loc("uNV"), f.count.toFloat()); gl.f4(loc("uRG"), 480f, 480f, f.cols.toFloat(), f.rows.toFloat()); val g = f.geo(points.land); gl.f4(loc("uGeo"), g[0], g[1], g[2], g[3]) }
    fun take(f: IsleField) { field = f; image(2, 0, f.width, f.height, f.air); image(3, 0, f.width, f.height, f.more); gl.use(program); gl.f4(loc("uAG"), IsleField.W.toFloat(), IsleField.H.toFloat(), f.cols.toFloat(), f.rows.toFloat()); gl.f4(loc("uAO"), IsleField.OX, IsleField.OZ, IsleField.CELL, IsleField.CELL) }
    /** [which] 0 or 1: the two pictures of the world's rain between which it is now. */
    fun world(which: Int, p: ByteArray) = image(5 + which, 2, WorldRain.W, WorldRain.H, p)
    fun place(n: Dots, r: Dots) { drop(near); drop(roads); near = mesh(n); roads = if (r.count > 0) mesh(r) else null }
    fun stars(d: Dots) { drop(stars); stars = mesh(d) }

    private fun put(i: Int, p: Pose) { val n = names[i]; gl.i1(loc(n[0]), p.kind); gl.m4(loc(n[1]), p.m); gl.f4(loc(n[2]), p.sh[0], p.sh[1], p.sh[2], p.sh[3]); gl.f4(loc(n[3]), if (field == null) 0f else p.l[0], p.l[1], if (field == null) 0f else p.l[2], if (field == null) 0f else p.l[3]); gl.f4(loc(n[4]), p.k[0], p.k[1], p.k[2], p.k[3]); gl.f4(loc(n[5]), p.e[0], p.e[1], p.e[2], p.e[3]); p.c.copyInto(curves, i * 36) }
    fun paint(o: Moment, w: Int, h: Int, frame: Int = 0) {
        gl.bindFrame(frame); gl.viewport(0, 0, w, h); gl.depth(true, true); gl.clear(0f, 0f, 0f, 0f); gl.faces(0); gl.blend(3); gl.use(program); for (i in SAMPLERS.indices) gl.bindTexture(i, textures[i])
        put(0, o.a); put(1, if (o.mix > .0005f) o.b else o.a); gl.fv4(loc("uC[0]"), 18, curves)
        gl.f1(loc("uTime"), o.time % 3600f); gl.f1(loc("uMix"), o.mix); gl.f1(loc("uDark"), o.dark); gl.f1(loc("uIn"), o.seen); gl.f1(loc("uGT"), o.world)
        val f = film; val none = f == null; gl.f4(loc("uRT"), if (none) 0f else o.radar[0], if (none) 0f else o.radar[1], if (none) 0f else o.radar[2], if (none) 0f else o.radar[3]); gl.f4(loc("uAT"), o.air[0], o.air[1], o.air[2], 0f)
        gl.f4(loc("uSun"), o.sun[0], o.sun[1], o.sun[2], o.sun[3]); gl.f4(loc("uYou"), o.you[0], o.you[1], o.you[2], 0f); gl.f4(loc("uStorm"), o.storm[0], o.storm[1], o.storm[2], o.storm[3]); gl.f4(loc("uSea"), o.sea[0], o.sea[1], 0f, 0f); gl.f4(loc("uBody"), o.body[0], o.body[1], o.body[2], o.body[3]); gl.f4(loc("uGleam"), o.gleam[0], o.gleam[1], 0f, 0f); gl.m4(loc("uSky"), o.sky); gl.fv4(loc("uW[0]"), 4, o.waves)
        val two = o.mix > .0005f; count = 0
        fun need(t: (Pose) -> Boolean) = t(o.a) || two && t(o.b)
            fun draw(g: Int, m: Mesh?, deep: Boolean, big: Float = 1f, part: Float = 1f) { m ?: return; gl.depth(true, deep); gl.i1(loc("uG"), g); gl.f1(loc("uBig"), big); gl.bindVao(m.vao); val n = (m.count * part).toInt(); gl.drawArrays(0, 0, n); count += n }
        val slim = keep < .99f; if (slim && less == null) less = mesh(points.less)
        if (need { it.kind == Pose.SKY } && o.dark > .02f) draw(6, stars, false)
        if (need { it.kind != Pose.SHEET && it.kind != Pose.SKY }) draw(1, sea, false)
        draw(0, if (slim) less else ground, true, if (slim) 1.34f else 1f)
        val close = need { it.kind == Pose.ISLE && it.k[1] > .02f }; if (close) { draw(4, near, true); draw(3, roads, false) }
        if (need { it.kind == Pose.STORM && o.storm[3] > 0f || it.kind == Pose.SKY || it.kind == Pose.GLOBE || it.kind == Pose.ISLE && it.l[1] + it.l[2] + it.l[3] > .01f }) draw(2, air, false, if (slim) keep.pow(-.4f) else 1f, keep)
        gl.bindVao(0); gl.depth(true, true); gl.blend(0)
    }
    private companion object { val SAMPLERS = arrayOf("uRad", "uFlow", "uAir", "uMore", "uHigh", "uWorldA", "uWorldB") }
}
