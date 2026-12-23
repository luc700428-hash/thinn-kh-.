package io.atmos.weather.widgets.game.three

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A shape from the workshop (tools/models3d): points with colour, softness for the outline, bones and named parts. */
class Model(val name: String, val bones: List<Bone>, val anchors: Map<String, Anchor>, val parts: List<Part>, val points: ByteBuffer, val pointCount: Int, val index: ByteBuffer, val indexCount: Int) {
    class Bone(val name: String, val parent: Int, val x: Float, val y: Float, val z: Float)
    class Anchor(val bone: Int, val x: Float, val y: Float, val z: Float)
    class Part(val name: String, val first: Int, val count: Int)
    /** Counts up when the points were moved, so the chip gets them again. */ @Volatile var revision = 0; private set
    fun touched() { revision++ }
    fun bone(n: String): Int = bones.indexOfFirst { it.name == n }
    fun part(n: String): Part? = parts.firstOrNull { it.name == n }
    companion object {
        const val STRIDE = 40
        fun read(stream: InputStream): Map<String, Model> = DataInputStream(stream.buffered(1 shl 16)).use { d ->
            require(d.readInt() == 0x54334433) { "not a model file" }; val n = d.readUnsignedShort(); val out = LinkedHashMap<String, Model>()
            repeat(n) { val name = d.readUTF(); val bones = List(d.readUnsignedShort()) { Bone(d.readUTF(), d.readShort().toInt(), d.readFloat(), d.readFloat(), d.readFloat()) }; val anchors = LinkedHashMap<String, Anchor>(); repeat(d.readUnsignedShort()) { anchors[d.readUTF()] = Anchor(d.readShort().toInt(), d.readFloat(), d.readFloat(), d.readFloat()) }; val parts = List(d.readUnsignedShort()) { Part(d.readUTF(), d.readInt(), d.readInt()) }
                val pc = d.readInt(); val ic = d.readInt(); val lo = FloatArray(3) { d.readFloat() }; val size = FloatArray(3) { d.readFloat() }; val c = ByteArray(pc * 34); d.readFully(c); val x = ByteArray(ic * 3); d.readFully(x)
                // Every column holds the steps from one point to the next.
                val p = ByteArray(pc * STRIDE); val f = ByteBuffer.wrap(p).order(ByteOrder.nativeOrder()); for (a in 0..2) { var q = 0; val k = size[a] / 65535f; for (i in 0 until pc) { q = (q + ((c[a * pc + i].toInt() and 255) shl 8) + (c[(a + 3) * pc + i].toInt() and 255)) and 0xFFFF; f.putFloat(i * STRIDE + a * 4, lo[a] + q * k) } }
                for (a in 0 until 28) { var q = 0; var o = 12 + a; val from = (6 + a) * pc; for (i in 0 until pc) { q += c[from + i]; p[o] = q.toByte(); o += STRIDE } }
                val pb = direct(p.size); pb.put(p); pb.flip(); val xb = direct(ic * 4); var at = 0; for (i in 0 until ic) { val z = (x[i].toInt() and 255) or ((x[ic + i].toInt() and 255) shl 8) or ((x[2 * ic + i].toInt() and 255) shl 16); at += if (z and 1 == 0) z ushr 1 else -((z + 1) ushr 1); xb.putInt(at) }; xb.flip()
                out[name] = Model(name, bones, anchors, parts, pb, pc, xb, ic) }
            out }
        fun direct(n: Int): ByteBuffer = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
    }
}

/** Puts together shapes the app makes itself: the ground, water, simple things. */
class Shaper(points: Int = 1024) {
    private var b = Model.direct(points * Model.STRIDE); private var idx = IntArray(points * 3); var points = 0; private set; var count = 0; private set
    /** One point; colours 0…1, [kind] as in the painting rules. Returns its number. */
    fun point(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, r: Float, g: Float, bl: Float, ao: Float = 1f, u: Float = 0f, v: Float = 0f, kind: Int = 0, pal: Int = 0, glow: Float = 0f, sway: Float = 0f): Int {
        if (b.remaining() < Model.STRIDE) { val n = Model.direct(b.capacity() * 2); b.flip(); n.put(b); b = n }
        fun s(q: Float) = (clamp(q, -1f, 1f) * 127f).toInt().toByte()
        fun c(q: Float) = (clamp(q) * 255f + .5f).toInt().toByte()
        b.putFloat(x).putFloat(y).putFloat(z); b.put(s(nx)).put(s(ny)).put(s(nz)).put(0); b.put(s(nx)).put(s(ny)).put(s(nz)).put(0); b.put(c(r)).put(c(g)).put(c(bl)).put(c(ao)); b.putShort((clamp(u) * 65535f).toInt().toShort()).putShort((clamp(v) * 65535f).toInt().toShort()); b.putInt(0); b.put(-1).put(0).put(0).put(0); b.put(pal.toByte()).put(kind.toByte()).put(c(glow)).put(c(sway)); return points++ }
    fun tri(a: Int, c: Int, d: Int) { if (count + 3 > idx.size) idx = idx.copyOf(idx.size * 2); idx[count++] = a; idx[count++] = c; idx[count++] = d }
    fun quad(a: Int, c: Int, d: Int, e: Int) { tri(a, c, d); tri(a, d, e) }
    fun build(name: String): Model { val x = Model.direct(count * 4); for (i in 0 until count) x.putInt(idx[i]); x.flip(); b.flip(); return Model(name, emptyList(), emptyMap(), listOf(Model.Part("all", 0, count)), b, points, x, count) }
}

/** Something with bones, drawn alone: the hero, the companion, a beast, a thing in a hand. */
class Figure(val model: Model) {
    val at = M4.new(); val bones = FloatArray(BONES * 12); val palette = FloatArray(32 * 4) { 1f }; val tint = FloatArray(4); val rim = floatArrayOf(1f, 1f, 1f, .35f)
    /** Which parts are drawn; null: all of them. */
    var shown: Set<String>? = null; var face: Int = 0; var outline = 1f; var fade = 1f; var visible = true; var shadow = true; var halo = 0f; var cards = false
    /** Hair: the colour of its ends and how much of it, streaks of that colour, and how much it shines. */ val tip = floatArrayOf(1f, 1f, 1f, 0f); val sheen = floatArrayOf(0f, 1f)
    private val world = Array(model.bones.size) { M4.new() }; private val rest = Array(model.bones.size) { i -> model.bones[i] }
    init { require(model.bones.size <= BONES); still() }
    fun color(i: Int, rgb: Int, light: Float = 1f) { palette[i * 4] = light * lin(rgb shr 16); palette[i * 4 + 1] = light * lin(rgb shr 8); palette[i * 4 + 2] = light * lin(rgb) }
    private fun lin(c: Int) = (c and 255) / 255f
    /** All bones at rest. */
    fun still() { for (i in rest.indices) { M4.one(world[i]); M4.move(world[i], rest[i].x, rest[i].y, rest[i].z); put(i) } }
    /** Where bone [i] is (in the figure's own space); change it and then [put] it. */
    fun bone(i: Int): FloatArray = world[i]
    /** Bone [i] hangs on its parent the way it was built, before it is turned. */
    fun hang(i: Int): FloatArray { val b = rest[i]; val m = world[i]; if (b.parent < 0) { M4.one(m); M4.move(m, b.x, b.y, b.z) } else { val p = rest[b.parent]; M4.copy(world[b.parent], m); M4.move(m, b.x - p.x, b.y - p.y, b.z - p.z) }; return m }
    /** Hands bone [i] to the picture. */
    fun put(i: Int) { val m = world[i]; val b = rest[i]; val o = i * 12; for (r in 0..2) { bones[o + r * 4] = m[r]; bones[o + r * 4 + 1] = m[4 + r]; bones[o + r * 4 + 2] = m[8 + r]; bones[o + r * 4 + 3] = m[12 + r] - (m[r] * b.x + m[4 + r] * b.y + m[8 + r] * b.z) } }
    private val v = FloatArray(4)
    /** Where a named place on it is in the world. */
    fun anchor(n: String, out: FloatArray = FloatArray(4)): FloatArray { val a = model.anchors[n]; if (a == null) { M4.point(at, 0f, 0f, 0f, out); return out }; val b = rest[a.bone]; M4.point(world[a.bone], a.x - b.x, a.y - b.y, a.z - b.z, v); return M4.point(at, v[0], v[1], v[2], out) }
    companion object { const val BONES = 64 }
}
/** Many of the same thing at once. [data]: x, y, z, size, turn, height, warmth, freshness for each. */
class Crowd(val model: Model, var data: FloatArray, var count: Int = data.size / 8, val cards: Boolean = false, val shadow: Boolean = true, val outline: Float = 0f, val palette: FloatArray? = null) { @Volatile var changed = true; /** Grass: a phone that has to work hard draws fewer blades. */ var thins = false; var far = 1e9f
    constructor(model: Model, most: Int) : this(model, FloatArray(most * 8), 0)
    /** One of many: where, how large, turned how far; [warm] changes its colour a little. */
    fun set(i: Int, x: Float, y: Float, z: Float, size: Float, turn: Float = 0f, warm: Float = 0f) { val o = i * 8; if (o + 8 > data.size) return; data[o] = x; data[o + 1] = y; data[o + 2] = z; data[o + 3] = size; data[o + 4] = turn; data[o + 5] = 1f; data[o + 6] = warm; data[o + 7] = 0f } }
