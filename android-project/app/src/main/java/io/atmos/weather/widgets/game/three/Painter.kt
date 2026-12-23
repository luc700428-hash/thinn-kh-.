package io.atmos.weather.widgets.game.three

import java.nio.ByteBuffer
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The hour and the weather as light and colour. */
class Mood3 {
    val sun = floatArrayOf(.45f, .70f, .55f); val sunCol = floatArrayOf(.78f, .70f, .56f); val sky = floatArrayOf(.52f, .60f, .74f); val low = floatArrayOf(.40f, .40f, .38f); val shade = floatArrayOf(.80f, .80f, 1.0f)
    val fog = floatArrayOf(.80f, .90f, .98f); var fogNear = 14f; var fogThick = 1f; val top = floatArrayOf(.22f, .50f, .86f); val mid = floatArrayOf(.50f, .75f, .96f); val edge = floatArrayOf(.88f, .95f, 1f); val cloud = floatArrayOf(.50f, 1f, 1.6f, 0f); val cloudLit = floatArrayOf(1f, .99f, .96f); val cloudDark = floatArrayOf(.70f, .78f, .92f)
    var stars = 0f; var aurora = 0f; var moon = 0f; var moonSize = .10f; val rim = floatArrayOf(1f, .96f, .88f, .34f); var glow = .85f; var rich = 1.12f; var corner = .55f; val wind = floatArrayOf(.10f, .05f); var shadow = true; var night = false; /** Mist on the ground, 0…1. */ var mist = 0f; /** How strong beams of light stand in the air. */ var beams = 0f; val cool = floatArrayOf(.955f, .985f, 1.06f); val warm = floatArrayOf(1.035f, 1.0f, .95f); /** Light in the windows, 0…1. */ var window = 0f
    fun set(a: FloatArray, r: Float, g: Float, b: Float) { a[0] = r; a[1] = g; a[2] = b }
}
class Eye { /** The picture's height is always the same piece of the world, whatever its shape. */ var plain = false; var x = 0f; var y = 2f; var z = 6f; var tx = 0f; var ty = 1f; var tz = 0f; var fov = 42f; var roll = 0f; val view = M4.new(); val proj = M4.new(); val vp = M4.new(); val inv = M4.new(); val right = FloatArray(3); val up = FloatArray(3)
    fun ready(aspect: Float) { M4.look(view, x, y, z, tx, ty, tz, sin(roll), cos(roll), 0f); val f = 2f * kotlin.math.atan(tan(fov * RAD / 2f) * (if (aspect < 1f && !plain) 1f / aspect.coerceAtLeast(.62f) * .80f else 1f)); M4.perspective(proj, f, aspect, .12f, 260f); M4.mul(vp, proj, view); for (i in 0..2) { right[i] = view[i * 4]; up[i] = view[i * 4 + 1] }
        // Only for looking along the picture's corners: the turning part of the view, then the lens, undone.
        val r = M4.copy(view, FloatArray(16)); r[12] = 0f; r[13] = 0f; r[14] = 0f; val ri = M4.invRigid(FloatArray(16), r); val pi = FloatArray(16); pi[0] = 1f / proj[0]; pi[5] = 1f / proj[5]; pi[11] = 1f / proj[14]; pi[14] = -1f; pi[15] = proj[10] / proj[14]; M4.mul(inv, ri, pi) }
    private val q = FloatArray(4)
    /** Where a point of the world is on the picture, 0…1 from the top left; false: behind the eye. */
    fun see(px: Float, py: Float, pz: Float, out: FloatArray): Boolean { M4.point(vp, px, py, pz, q); if (q[3] < .05f) return false; out[0] = q[0] / q[3] * .5f + .5f; out[1] = .5f - q[1] / q[3] * .5f; out[2] = 1f / q[3]; return true } }
class Lamp(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f, var reach: Float = 5f, var r: Float = 1f, var g: Float = .7f, var b: Float = .35f, var power: Float = 0f)

/** Everything there is to paint this moment. */
class Scene3 {
    /** How much of the grass is drawn, 0…1. */ @Volatile var grass = 1f; val mood = Mood3(); val eye = Eye(); val figures = ArrayList<Figure>(); val crowds = ArrayList<Crowd>(); var ground: Model? = null; var water: Model? = null; val deep = floatArrayOf(.10f, .45f, .62f); val shallow = floatArrayOf(.42f, .82f, .84f); val lamps = Array(Lights3.LAMPS) { Lamp() }; val lights = Lights3(); val physics = Physics3(); val trodden = Trodden(); val ripples = Ripples(); val sparks = Sparks3().also { it.lights = lights }; val ribbons = ArrayList<Ribbon3>()
    var time = 0f; var skyTurn = 0f; val push = FloatArray(24); /** What the eye is set on: how far it is, how soft the rest gets (0: all sharp), and how deep the sharp part is. */ var sharpAt = 5f; var soft = 0f; var depthOf = 1.2f; val focus = FloatArray(3); var reach = 9f; val flash = floatArrayOf(1f, 1f, 1f, 0f); val rush = floatArrayOf(.5f, .5f, 0f); var dark = 0f; val groundPalette = FloatArray(128) { 1f }
}

/** Paints a [Scene3]. One for each surface; everything it keeps on the graphics chip is its own. */
class Painter(private val gl: Gl, private val pictures: Pictures) {
    /** Pictures made by the app: leaves, paper, faces. */
    interface Pictures { fun leaf(): ByteBuffer; fun paper(): ByteBuffer }
    private class Prog(val gl: Gl, val id: Int) { private val at = HashMap<String, Int>(); fun l(n: String) = at.getOrPut(n) { gl.loc(id, n) } }
    private val toon = HashMap<String, Prog>(); private val shade = HashMap<String, Prog>(); private val others = HashMap<String, Prog>()
    private class Kept(val vao: Int, val vbo: Int, val ibo: Int, val model: Model) { var revision = 0 }
    private val kept = IdentityHashMap<Model, Kept>(); private val many = IdentityHashMap<Crowd, IntArray>()
    private var w = 0; private var h = 0; private var frames = IntArray(10); private var pics = IntArray(10); private var depthOk = true; private val seen = FloatArray(3); private var multi = IntArray(0); private var samples = 4; private var half = false; private val shadowSize = 2048
    private val leaf = gl.texture(); private val paper = gl.texture(); private val shadowPic = gl.texture(); private val shadowFrame = gl.frame(); private val skyPic = gl.texture(); private val skyFrame = gl.frame(); private var skyKey: Any? = null; private val empty = gl.vao(); private val blank = gl.texture()
    private val sunVP = M4.new(); private val sv = M4.new(); private val one = M4.new(); private val white = FloatArray(128) { 1f }
    private val sparkVao = gl.vao(); private val sparkBuf = gl.buffer(); private val sparkIdx = gl.buffer(); private val sparkCorner = gl.buffer(); private val ribbonVao = gl.vao(); private val ribbonBuf = gl.buffer(); private val ribbonIdx = gl.buffer()
    init {
        gl.image(leaf, 0, 256, 256, pictures.leaf(), false, true); gl.image(paper, 0, 256, 256, pictures.paper(), true, true); gl.image(shadowPic, 1, shadowSize, shadowSize, null, false, false); gl.bindFrame(shadowFrame); gl.attach(shadowPic, true); gl.noColor(); gl.image(skyPic, 0, 2048, 1024, null, true, false); gl.bindFrame(skyFrame); gl.attach(skyPic, false); gl.image(blank, 0, 1, 1, Model.direct(4), false, false)
        val c = Model.direct(64); for ((x, y) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) c.putFloat(x).putFloat(y).putFloat(0f).putFloat(0f); c.flip(); gl.bindVao(sparkVao); gl.fill(0, sparkCorner, c, false); gl.attrib(0, 4, 0, 16, 0); gl.bind(0, sparkBuf); for (i in 0..2) gl.attrib(7 + i, 4, 0, 48, i * 16, 1); val x = Model.direct(24); for (i in intArrayOf(0, 1, 2, 0, 2, 3)) x.putInt(i); x.flip(); gl.fill(1, sparkIdx, x, false); gl.bindVao(0)
        gl.bindVao(ribbonVao); gl.bind(0, ribbonBuf); gl.attrib(0, 3, 0, 40, 0); gl.attrib(3, 4, 0, 40, 12); gl.attrib(4, 2, 0, 40, 28); val q = Model.direct(Ribbon3.MOST * 6 * 4); for (i in 0 until Ribbon3.MOST - 1) for (k in intArrayOf(0, 1, 2, 1, 3, 2)) q.putInt(i * 2 + k); q.flip(); gl.fill(1, ribbonIdx, q, false); gl.bindVao(0)
        gl.bindFrame(0); half = gl.halfFloat()
    }
    private fun toon(d: String) = toon.getOrPut(d) { val defs = d.split(" ").filter { it.isNotEmpty() }.joinToString("") { "#define $it\n" }; Prog(gl, gl.program(Shaders.toonVertex(defs), Shaders.toonFragment(defs))) }
    private fun shade(d: String) = shade.getOrPut(d) { val defs = d.split(" ").filter { it.isNotEmpty() }.joinToString("") { "#define $it\n" }; Prog(gl, gl.program(Shaders.shadowVertex(defs), Shaders.shadowFragment(defs))) }
    private fun other(n: String, v: String, f: String) = others.getOrPut(n) { Prog(gl, gl.program(v, f)) }
    /** Makes every painting rule ready before the first picture, so nothing stops later. */
    fun warm() { for (d in listOf("", "BONES", "COPIES", "COPIES LEAVES", "BONES OUTLINE", "BONES LEAVES", "OUTLINE COPIES")) toon(d); for (d in listOf("", "BONES", "COPIES", "COPIES LEAVES", "BONES LEAVES")) shade(d) }

    private fun pointers() { val s = Model.STRIDE; gl.attrib(0, 3, 0, s, 0); gl.attrib(1, 4, 1, s, 12); gl.attrib(2, 4, 1, s, 16); gl.attrib(3, 4, 2, s, 20); gl.attrib(4, 2, 3, s, 24); gl.attrib(5, 4, 4, s, 28); gl.attrib(6, 4, 2, s, 32); gl.attrib(9, 4, 4, s, 36) }
    private fun keep(m: Model): Kept = kept.getOrPut(m) { val v = gl.vao(); gl.bindVao(v); val b = gl.buffer(); gl.fill(0, b, m.points, false); pointers(); val i = gl.buffer(); gl.fill(1, i, m.index, false); gl.bindVao(0); Kept(v, b, i, m).also { it.revision = m.revision } }.also { k -> if (k.revision != m.revision) { k.revision = m.revision; gl.bindVao(0); gl.fill(0, k.vbo, m.points, true) } }
    private fun keep(c: Crowd): IntArray { val k = many.getOrPut(c) { val m = keep(c.model); val v = gl.vao(); gl.bindVao(v); gl.bind(0, m.vbo); pointers(); gl.bind(1, m.ibo); val b = gl.buffer(); gl.bind(0, b); gl.attrib(7, 4, 0, 32, 0, 1); gl.attrib(8, 4, 0, 32, 16, 1); gl.bindVao(0); intArrayOf(v, b) }
        if (c.changed) { c.changed = false; val d = Model.direct(max(1, c.count) * 32); d.asFloatBuffer().put(c.data, 0, c.count * 8); d.limit(max(1, c.count) * 32); gl.bindVao(0); gl.fill(0, k[1], d, false) }; return k }

    private fun size(nw: Int, nh: Int) { if (nw == w && nh == h) return; if (w > 0) { gl.delete(IntArray(0), pics.filter { it != 0 }.toIntArray(), frames.filter { it != 0 }.toIntArray(), IntArray(0), IntArray(0), multi.drop(1).toIntArray()); gl.delete(IntArray(0), IntArray(0), intArrayOf(multi[0]), IntArray(0), IntArray(0), IntArray(0)) }; w = nw; h = nh
        multi = gl.attachMulti(w, h, samples, half); for (i in 0..4) { val k = when (i) { 0 -> 1; 1, 2 -> 4; else -> 12 }; pics[i] = gl.texture(); gl.image(pics[i], if (half) 3 else 0, max(1, w / k), max(1, h / k), null, false, false); frames[i] = gl.frame(); gl.bindFrame(frames[i]); gl.attach(pics[i], false) }; pics[5] = 0; frames[5] = 0
        pics[6] = gl.texture(); gl.image(pics[6], 4, w, h, null, false, false, true); frames[6] = gl.frame(); gl.bindFrame(frames[6]); gl.attach(pics[6], true); gl.noColor(); if (!gl.complete()) depthOk = false; for (i in 7..9) { val k = if (i == 9) 4 else 2; pics[i] = gl.texture(); gl.image(pics[i], if (half) 3 else 0, max(1, w / k), max(1, h / k), null, false, false); frames[i] = gl.frame(); gl.bindFrame(frames[i]); gl.attach(pics[i], false) } }

    private fun common(p: Prog, s: Scene3) { val m = s.mood; gl.f3(p.l("uCam"), s.eye.x, s.eye.y, s.eye.z); gl.f1(p.l("uTime"), s.time); gl.f4(p.l("uWind"), m.wind[0], m.wind[1], 0f, 0f); gl.fv4(p.l("uPush"), 6, s.push) }
    private fun light(p: Prog, s: Scene3) { val m = s.mood; gl.f3(p.l("uSun"), sunN[0], sunN[1], sunN[2]); gl.f3(p.l("uSunCol"), m.sunCol[0], m.sunCol[1], m.sunCol[2]); gl.f3(p.l("uSky"), m.sky[0], m.sky[1], m.sky[2]); gl.f3(p.l("uLow"), m.low[0], m.low[1], m.low[2]); gl.f3(p.l("uShade"), m.shade[0], m.shade[1], m.shade[2]); gl.f4(p.l("uFog"), m.fog[0], m.fog[1], m.fog[2], m.fogNear); gl.f3(p.l("uFogSun"), m.mist, 0f, m.fogThick); gl.f1(p.l("uShadowOn"), if (m.shadow) 1f else 0f)
        var n = 0; for (i in s.lamps.indices) if (s.lamps[i].power > 0f) n = i + 1; gl.i1(p.l("uLamps"), n); for (i in 0 until Lights3.LAMPS) { val q = s.lamps[i]; lampAt[i * 4] = q.x; lampAt[i * 4 + 1] = q.y; lampAt[i * 4 + 2] = q.z; lampAt[i * 4 + 3] = q.reach; lampCol[i * 4] = q.r; lampCol[i * 4 + 1] = q.g; lampCol[i * 4 + 2] = q.b; lampCol[i * 4 + 3] = q.power }; gl.fv4(p.l("uLamp"), Lights3.LAMPS, lampAt); gl.fv4(p.l("uLampCol"), Lights3.LAMPS, lampCol); gl.i1(p.l("uShadow"), 0); gl.i1(p.l("uPaper"), 1); gl.i1(p.l("uFace"), 2); gl.i1(p.l("uLeaf"), 3); gl.m4(p.l("uSunVP"), sunVP); gl.f4(p.l("uRim"), m.rim[0], m.rim[1], m.rim[2], m.rim[3]); gl.f1(p.l("uWindow"), m.window) }
    private val sunN = FloatArray(3); private val lampAt = FloatArray(Lights3.LAMPS * 4); private val lampCol = FloatArray(Lights3.LAMPS * 4)

    private fun shadows(s: Scene3) {
        val f = s.focus; val r = s.reach; val d = 34f; M4.look(sv, f[0] + sunN[0] * d, f[1] + sunN[1] * d, f[2] + sunN[2] * d, f[0], f[1], f[2], 0f, if (abs(sunN[1]) > .97f) 0f else 1f, if (abs(sunN[1]) > .97f) 1f else 0f)
        // The picture of shadows moves in whole dots, so edges stand still while the eye moves.
        val dot = 2f * r / shadowSize; sv[12] = Math.floor((sv[12] / dot).toDouble()).toFloat() * dot; sv[13] = Math.floor((sv[13] / dot).toDouble()).toFloat() * dot; val o = M4.ortho(M4.new(), r, r, 1f, 80f); M4.mul(sunVP, o, sv)
        gl.bindFrame(shadowFrame); gl.viewport(0, 0, shadowSize, shadowSize); gl.depth(true, true); gl.blend(0); gl.clear(0f, 0f, 0f, 0f, color = false); gl.offset(true); gl.bindTexture(3, leaf)
        for (c in s.crowds) if (c.shadow && c.count > 0) { val p = shade(if (c.cards) "COPIES LEAVES" else "COPIES"); gl.use(p.id); common(p, s); gl.i1(p.l("uLeaf"), 3); gl.m4(p.l("uVP"), sunVP); gl.faces(if (c.cards) 0 else 1); val k = keep(c); gl.bindVao(k[0]); gl.drawElementsInstanced(c.model.indexCount, 0, c.count) }
        gl.faces(0); for (g in s.figures) if (g.visible && g.shadow && g.fade > .5f) { val p = shade(if (g.cards) "BONES LEAVES" else "BONES"); gl.use(p.id); common(p, s); gl.i1(p.l("uLeaf"), 3); gl.m4(p.l("uVP"), sunVP); gl.m4(p.l("uModel"), g.at); gl.fv4(p.l("uBone"), g.model.bones.size.coerceAtLeast(1) * 3, g.bones); parts(g) }
        gl.offset(false) }
    private fun parts(g: Figure) { gl.bindVao(keep(g.model).vao); val on = g.shown; if (on == null) gl.drawElements(g.model.indexCount) else for (q in g.model.parts) if (q.name in on) gl.drawElements(q.count, q.first) }

    private fun sky(s: Scene3) { val m = s.mood; val key = listOf(m.top.toList(), m.mid.toList(), m.edge.toList(), m.cloud.toList(), m.sun.toList(), m.stars, m.aurora, m.moon, m.cloudLit.toList()); if (key == skyKey) return; skyKey = key; val p = other("paint", Shaders.FULL, Shaders.SKY_PAINT); gl.bindFrame(skyFrame); gl.viewport(0, 0, 2048, 1024); gl.depth(false, false); gl.blend(0); gl.faces(0); gl.use(p.id)
        gl.f3(p.l("uTop"), m.top[0], m.top[1], m.top[2]); gl.f3(p.l("uMid"), m.mid[0], m.mid[1], m.mid[2]); gl.f3(p.l("uEdge"), m.edge[0], m.edge[1], m.edge[2]); gl.f3(p.l("uSun"), sunN[0], sunN[1], sunN[2]); gl.f3(p.l("uSunCol"), m.sunCol[0], m.sunCol[1], m.sunCol[2]); gl.f4(p.l("uCloud"), m.cloud[0], m.cloud[1], m.cloud[2], m.cloud[3]); gl.f3(p.l("uCloudLit"), m.cloudLit[0], m.cloudLit[1], m.cloudLit[2]); gl.f3(p.l("uCloudDark"), m.cloudDark[0], m.cloudDark[1], m.cloudDark[2]); gl.f4(p.l("uNight"), m.stars, m.aurora, m.moon, m.moonSize); gl.bindVao(empty); gl.drawArrays(4, 0, 3) }

    /** Paints [s] into the surface that is current, [outW] × [outH] dots; the world itself at [fine] of that. */
    fun paint(s: Scene3, outW: Int, outH: Int, fine: Float = 1f, target: Int = 0) {
        if (outW < 2 || outH < 2) return; size(max(2, (outW * fine).toInt()), max(2, (outH * fine).toInt())); val m = s.mood; val l = sqrt(m.sun[0] * m.sun[0] + m.sun[1] * m.sun[1] + m.sun[2] * m.sun[2]); for (i in 0..2) sunN[i] = m.sun[i] / l
        s.eye.ready(w / h.toFloat()); sky(s); if (m.shadow) shadows(s)
        gl.bindFrame(multi[0]); gl.viewport(0, 0, w, h); gl.depth(true, true); gl.blend(0); gl.clear(m.fog[0], m.fog[1], m.fog[2], 0f); gl.bindTexture(0, shadowPic); gl.bindTexture(1, paper); gl.bindTexture(3, leaf); gl.bindTexture(2, blank)
        // The hero and the others first: they hide the most.
        for (g in s.figures) if (g.visible && g.fade > .01f) { val p = toon(if (g.cards) "BONES LEAVES" else "BONES"); gl.use(p.id); common(p, s); light(p, s); gl.m4(p.l("uVP"), s.eye.vp); gl.m4(p.l("uModel"), g.at); gl.fv4(p.l("uBone"), g.model.bones.size.coerceAtLeast(1) * 3, g.bones); gl.fv4(p.l("uPal"), 32, g.palette); gl.f4(p.l("uTint"), g.tint[0], g.tint[1], g.tint[2], g.tint[3]); gl.f1(p.l("uFade"), g.fade); gl.f1(p.l("uFlat"), 0f); gl.f4(p.l("uHalo"), 0f, 0f, 0f, g.halo); gl.f4(p.l("uTip"), g.tip[0], g.tip[1], g.tip[2], g.tip[3]); gl.f2(p.l("uSheen"), g.sheen[0], g.sheen[1]); gl.f1(p.l("uFaceOn"), if (g.face != 0) 1f else 0f); gl.bindTexture(2, if (g.face != 0) g.face else blank); gl.faces(0); parts(g)
            if (g.outline > 0f) { val o = toon("BONES OUTLINE"); gl.use(o.id); common(o, s); light(o, s); gl.m4(o.l("uVP"), s.eye.vp); gl.m4(o.l("uModel"), g.at); gl.fv4(o.l("uBone"), g.model.bones.size.coerceAtLeast(1) * 3, g.bones); gl.fv4(o.l("uPal"), 32, g.palette); gl.f4(o.l("uTint"), g.tint[0], g.tint[1], g.tint[2], g.tint[3] * .6f); gl.f1(o.l("uOutline"), g.outline * .0019f * (s.eye.fov / 42f)); gl.f1(o.l("uFade"), g.fade); if (g.fade > .5f) { gl.faces(2); parts(g) } } }
        gl.bindTexture(2, blank)
        for (c in s.crowds) if (c.count > 0) { val p = toon(if (c.cards) "COPIES LEAVES" else "COPIES"); gl.use(p.id); common(p, s); light(p, s); gl.m4(p.l("uVP"), s.eye.vp); gl.fv4(p.l("uPal"), 32, c.palette ?: white); gl.f4(p.l("uTint"), 0f, 0f, 0f, 0f); gl.f1(p.l("uFade"), 1f); gl.f1(p.l("uFaceOn"), 0f); gl.f4(p.l("uHalo"), 0f, 0f, 0f, 0f); gl.faces(if (c.cards) 0 else 1); val k = keep(c); gl.bindVao(k[0]); gl.drawElementsInstanced(c.model.indexCount, 0, if (c.thins) (c.count * s.grass).toInt().coerceIn(1, c.count) else c.count)
            if (c.outline > 0f) { val o = toon("OUTLINE COPIES"); gl.use(o.id); common(o, s); light(o, s); gl.m4(o.l("uVP"), s.eye.vp); gl.fv4(o.l("uPal"), 32, c.palette ?: white); gl.f4(o.l("uTint"), 0f, 0f, 0f, 0f); gl.f1(o.l("uOutline"), c.outline * .0024f); gl.faces(2); gl.drawElementsInstanced(c.model.indexCount, 0, c.count) } }
        s.ground?.let { g -> val p = toon(""); gl.use(p.id); common(p, s); light(p, s); gl.m4(p.l("uVP"), s.eye.vp); gl.m4(p.l("uModel"), one); gl.fv4(p.l("uPal"), 32, s.groundPalette); gl.f4(p.l("uTint"), 0f, 0f, 0f, 0f); gl.f1(p.l("uFade"), 1f); gl.f1(p.l("uFaceOn"), 0f); gl.f4(p.l("uHalo"), 0f, 0f, 0f, 0f); gl.faces(0); gl.bindVao(keep(g).vao); gl.drawElements(g.indexCount) }
        s.water?.let { g -> val p = other("water", Shaders.WATER_V, Shaders.WATER_F); gl.use(p.id); common(p, s); light(p, s); gl.m4(p.l("uVP"), s.eye.vp); gl.m4(p.l("uModel"), one); gl.f4(p.l("uDeep"), s.deep[0], s.deep[1], s.deep[2], 1f); gl.f4(p.l("uShallow"), s.shallow[0], s.shallow[1], s.shallow[2], 1f); gl.fv4(p.l("uRip"), 6, s.ripples.data); gl.bindVao(keep(g).vao); gl.drawElements(g.indexCount) }
        run { val p = other("sky", Shaders.FULL, Shaders.SKY); gl.use(p.id); gl.depth(true, false); gl.faces(0); gl.bindTexture(0, skyPic); gl.i1(p.l("uPic"), 0); gl.m4(p.l("uInv"), s.eye.inv); gl.f1(p.l("uTurn"), 0f); gl.f4(p.l("uFog"), m.fog[0], m.fog[1], m.fog[2], 0f); gl.bindVao(empty); gl.drawArrays(4, 0, 3) }
        gl.blend(3); gl.faces(0)
        for (r in s.ribbons) if (r.count > 1) { val p = other("ribbon", Shaders.RIBBON_V, Shaders.RIBBON_F); gl.use(p.id); gl.m4(p.l("uVP"), s.eye.vp); gl.bindVao(0); gl.fill(0, ribbonBuf, r.bytes(), true); gl.bindVao(ribbonVao); gl.drawElements((r.count - 1) * 6) }
        if (s.sparks.count > 0) { val p = other("spark", Shaders.SPARK_V, Shaders.SPARK_F); gl.use(p.id); gl.m4(p.l("uVP"), s.eye.vp); gl.f3(p.l("uRight"), s.eye.right[0], s.eye.right[1], s.eye.right[2]); gl.f3(p.l("uUp"), s.eye.up[0], s.eye.up[1], s.eye.up[2]); gl.f3(p.l("uCam"), s.eye.x, s.eye.y, s.eye.z); gl.bindVao(0); val b = s.sparks.bytes(); gl.fill(0, sparkBuf, b, true); gl.bindVao(sparkVao); gl.drawElementsInstanced(6, 0, s.sparks.count) }
        gl.blend(0); gl.depth(false, false); gl.resolve(multi[0], frames[0], w, h); val focus = depthOk && s.soft > .01f; var beams = if (depthOk && m.beams > .01f) sunbeams(s) else 0f; if (focus || beams > 0f) { if (!gl.resolveDepth(multi[0], frames[6], w, h)) { depthOk = false; beams = 0f } }; gl.bindFrame(multi[0]); gl.forget(false)
        // Light that spills over, narrow and wide.
        gl.bindVao(empty); pass("bright", Shaders.BRIGHT, pics[0], frames[1], 4, 1.2f / w, 1.2f / h); pass("blur", Shaders.BLUR, pics[1], frames[2], 4, 4f / w, 0f); pass("blur", Shaders.BLUR, pics[2], frames[1], 4, 0f, 4f / h); pass("blur", Shaders.BLUR, pics[1], frames[3], 12, 9f / w, 0f); pass("blur", Shaders.BLUR, pics[3], frames[4], 12, 0f, 14f / h); pass("blur", Shaders.BLUR, pics[4], frames[3], 12, 14f / w, 0f)
        // What is out of focus, twice softened at half the size; and the beams of the sun at a quarter.
        val blurred = focus && depthOk; if (blurred) { pass("soft", Shaders.SOFT, pics[0], frames[7], 2, 7.0f / w, 7.0f / h); pass("soft", Shaders.SOFT, pics[7], frames[8], 2, 4.2f / w, 4.2f / h) }
        if (beams > 0f && depthOk) { val q = other("beams", Shaders.FULL, Shaders.BEAMS); gl.bindFrame(frames[9]); gl.viewport(0, 0, max(1, w / 4), max(1, h / 4)); gl.use(q.id); gl.bindTexture(0, pics[0]); gl.bindTexture(1, pics[6]); gl.i1(q.l("uPic"), 0); gl.i1(q.l("uDepth"), 1); gl.f4(q.l("uAt"), seen[0], seen[1], w / h.toFloat(), 0f); gl.drawArrays(4, 0, 3) } else beams = 0f
        val p = other("finish", Shaders.FULL, Shaders.FINISH); gl.bindFrame(target); gl.viewport(0, 0, outW, outH); gl.use(p.id); gl.bindTexture(0, pics[0]); gl.bindTexture(1, pics[1]); gl.bindTexture(2, pics[3]); gl.bindTexture(3, paper); gl.bindTexture(4, if (blurred) pics[8] else blank); gl.bindTexture(5, if (beams > 0f) pics[9] else blank); gl.bindTexture(6, pics[6]); gl.i1(p.l("uPic"), 0); gl.i1(p.l("uGlow"), 1); gl.i1(p.l("uGlow2"), 2); gl.i1(p.l("uPaper"), 3); gl.i1(p.l("uSoft"), 4); gl.i1(p.l("uBeams"), 5); gl.i1(p.l("uDepth"), 6); gl.f4(p.l("uFocus"), s.sharpAt, if (blurred) s.soft else 0f, s.depthOf, 0f); gl.f4(p.l("uBeam"), m.sunCol[0], m.sunCol[1], m.sunCol[2], beams); gl.f3(p.l("uCool"), m.cool[0], m.cool[1], m.cool[2]); gl.f3(p.l("uWarm"), m.warm[0], m.warm[1], m.warm[2]); gl.f4(p.l("uGrade"), m.glow, m.rich, m.corner, 0f); gl.f3(p.l("uFlash"), s.flash[0], s.flash[1], s.flash[2]); gl.f1(p.l("uFlashK"), clamp(s.flash[3], 0f, .92f)); gl.f4(p.l("uBlurDir"), s.rush[0], 1f - s.rush[1], s.rush[2], 0f); gl.f1(p.l("uDark"), clamp(s.dark)); gl.drawArrays(4, 0, 3); gl.bindVao(0)
        // What no scene uses any more is given back.
        if (many.size > 90) many.keys.filter { it !in s.crowds }.forEach { many.remove(it)?.let { k -> gl.delete(intArrayOf(k[1]), IntArray(0), IntArray(0), intArrayOf(k[0]), IntArray(0), IntArray(0)) } } }
    /** Where the sun stands on the picture, into [seen]; returns how strong its beams are from here, 0 with one's back to it. */
    private fun sunbeams(s: Scene3): Float { val e = s.eye; if (!e.see(e.x + sunN[0] * 90f, e.y + sunN[1] * 90f, e.z + sunN[2] * 90f, seen)) return 0f; seen[1] = 1f - seen[1]; val off = max(abs(seen[0] - .5f), abs(seen[1] - .5f)); return s.mood.beams * clamp((1.35f - off) / .7f) }
    private fun pass(n: String, f: String, from: Int, to: Int, k: Int, x: Float, y: Float) { val p = other(n, Shaders.FULL, f); gl.bindFrame(to); gl.viewport(0, 0, max(1, w / k), max(1, h / k)); gl.use(p.id); gl.bindTexture(0, from); gl.i1(p.l("uPic"), 0); gl.f2(p.l("uStep"), x, y); gl.drawArrays(4, 0, 3) }
    fun picture(w: Int, h: Int, rgba: ByteBuffer, id: Int = gl.texture()): Int { gl.image(id, 0, w, h, rgba, false, true); return id }
}
