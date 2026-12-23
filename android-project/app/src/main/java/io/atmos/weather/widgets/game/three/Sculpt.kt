package io.atmos.weather.widgets.game.three

import kotlin.math.abs
import kotlin.math.exp

/** What of the head and body can be pulled into another form; −1…1 unless said otherwise. The order is that of [Sculpt.of]. */
enum class Clay { FACE_WIDE, FACE_LONG, FOREHEAD, TEMPLE, CHEEKBONE, CHEEK, JAW, CHIN_LONG, CHIN_WIDE, CHIN_OUT, EYE_DEEP, LIP_OUT, HEAD_BACK, EAR_SIZE, EAR_OUT, EAR_HIGH, NOSE_OUT, NOSE_TIP, NOSE_WIDE, HAIR_PUFF, HAIR_FRINGE, HAIR_LONG, HAIR_WIDE, HEAD_SIZE, NECK_LONG, SHOULDERS, CHEST, WAIST, HIPS, ARM_LONG, ARM_THICK, LEG_LONG, LEG_THICK
    ; /** What leaves everything as it was modelled. */ val usual: Float get() = when (this) { EAR_SIZE, HAIR_LONG, HEAD_SIZE, SHOULDERS, CHEST, WAIST, HIPS, ARM_LONG, ARM_THICK, LEG_LONG, LEG_THICK -> 1f; else -> 0f } }

/**
 * The traveller's head is not chosen from a few: skull, brow, cheeks, jaw, chin, nose and ears are pushed
 * and pulled like clay, and the hair goes with them. Works on the points of the model itself, so it costs
 * nothing once it is done; done again only when a slider moves.
 */
class Sculpt(private val from: Model) {
    /** The model that is shown: the same shape with points of its own. */
    val model = Model(from.name, from.bones, from.anchors, from.parts, copyOf(from.points), from.pointCount, from.index, from.indexCount)
    private var last = usual(); private val headFamily = BooleanArray(from.bones.size) { i -> from.bones[i].name.let { it == "head" || it.startsWith("back") || it.startsWith("side") } }
    /** Only what is [shown] is worked on; the rest of the wardrobe waits until somebody puts it on. */
    fun shape(v: FloatArray, shown: Set<String>? = null) { if (v.contentEquals(last) && shown == lastShown) return; val plain = v.contentEquals(usual()); if (plain && !worked) { last = v.copyOf(); lastShown = shown; return }; worked = true; last = v.copyOf(); lastShown = shown; val head = Clay.entries.take(Clay.HEAD_SIZE.ordinal).any { it != Clay.HAIR_LONG && abs(v[it.ordinal] - it.usual) > 1e-4f }; val a = from.points; val b = model.points; val st = Model.STRIDE; fun g(c: Clay): Float { return v[c.ordinal] }
        val fw = g(Clay.FACE_WIDE); val fl = g(Clay.FACE_LONG); val fh = g(Clay.FOREHEAD); val te = g(Clay.TEMPLE); val cb = g(Clay.CHEEKBONE); val ck = g(Clay.CHEEK); val ja = g(Clay.JAW); val cl = g(Clay.CHIN_LONG); val cw = g(Clay.CHIN_WIDE); val co = g(Clay.CHIN_OUT); val ed = g(Clay.EYE_DEEP); val lo = g(Clay.LIP_OUT); val hb = g(Clay.HEAD_BACK); val es = g(Clay.EAR_SIZE); val eo = g(Clay.EAR_OUT); val eh = g(Clay.EAR_HIGH); val no = g(Clay.NOSE_OUT); val nt = g(Clay.NOSE_TIP); val nw = g(Clay.NOSE_WIDE); val hp = g(Clay.HAIR_PUFF); val hf = g(Clay.HAIR_FRINGE); val hw = g(Clay.HAIR_WIDE)
        for ((lo0, hi0) in pieces(shown)) for (i in lo0..hi0) { val o = i * st; if (!headFamily[a.get(o + 28).toInt() and 255]) continue; var x = a.getFloat(o); var y = a.getFloat(o + 4); var z = a.getFloat(o + 8); if (!head) { b.putFloat(o, x); b.putFloat(o + 4, y); b.putFloat(o + 8, z); continue }
            val kind = a.get(o + 37).toInt() and 255; val hair = kind == 2; val u = (y - CY) / .168f; val s = abs(x) / .1455f; val f = step(-.2f, .35f, (z - CZ) / .150f)
            // The skull: how wide it is at every height.
            var k = 1f + .11f * fw * bell(u + .15f, 1.05f) + .075f * te * bell(u - .20f, .30f) + .065f * cb * bell(u + .27f, .17f) + .10f * ck * bell(u + .52f, .24f) + .15f * ja * bell(u + .76f, .22f); val chin = step(-.76f, -1.0f, u); k += .38f * cw * chin * f; x *= k
            if (z < CZ) z = CZ + (z - CZ) * (1f + .13f * hb * bell(u - .1f, .9f))
            z += f * (.011f * fh * bell(u - .46f, .36f) * bell(s, .9f) + .0045f * cb * bell(u + .27f, .16f) * bell(s - .62f, .26f) + .0065f * ck * bell(u + .52f, .22f) * bell(s - .48f, .30f) - .0080f * ed * bell(s - .42f, .24f) * bell(u + .10f, .20f) + .0080f * lo * bell(s, .32f) * bell(u + .62f, .14f) + .015f * co * step(-.66f, -.95f, u) * bell(s, .5f))
            // The nose is small and stays in the middle.
            if (kind == 1 || kind == 5) { val nose = bell(s, .115f) * f; z += nose * (.0125f * no * bell(u + .20f, .17f) + .0040f * abs(nt) * bell(u + .30f, .085f)); y += .0065f * nt * nose * bell(u + .31f, .10f); x *= 1f + .85f * nw * bell(u + .31f, .085f) * bell(s, .20f) * f }
            y -= .022f * cl * step(-.55f, -1.0f, u) * f; if (u < 0f) y = CY + (y - CY) * (1f + .13f * fl) else y = CY + (y - CY) * (1f + .035f * fl)
            // Ears: only what was modelled there.
            val ax = abs(a.getFloat(o)); val ay = a.getFloat(o + 4); val az = a.getFloat(o + 8); if (!hair && ax > .1335f && abs(ay - 1.283f) < .034f && abs(az + .006f) < .022f) { val q = if (x < 0f) -1f else 1f; val ex = .1435f * k * q; x = ex + (x - ex) * es + q * .010f * eo * step(.140f, .156f, ax); y = 1.283f + (y - 1.283f) * es + .014f * eh; z = -.008f + (z + .008f) * es - .010f * eo * step(.140f, .156f, ax) }
            if (hair) { val dx = x; val dy = y - CY; val dz = z - CZ; val r = kotlin.math.sqrt(dx * dx + dy * dy * .75f + dz * dz); val puff = 1f + .11f * hp * step(.150f, .185f, r) * step(-1.6f, -.3f, u); x *= puff; z = CZ + dz * puff; y = CY + dy * (1f + (puff - 1f) * .8f)
                if (hf != 0f && az > .035f && u < .62f && u > -1.5f) { val top = CY + .62f * .168f; y = top + (y - top) * (1f + (if (hf > 0f) .42f else .46f) * hf * step(.035f, .075f, az)) }; if (hw != 0f) { val spread = hw * .16f * step(.2f, -.9f, u); x *= 1f + spread; if (z < CZ) z = CZ + (z - CZ) * (1f + spread * .4f) } }
            b.putFloat(o, x); b.putFloat(o + 4, y); b.putFloat(o + 8, z) }
        model.touched() }
    private var worked = false; private var lastShown: Set<String>? = null; private val spans = HashMap<String, Pair<Int, Int>>()
    /** From which point to which each part reaches. */
    private fun pieces(shown: Set<String>?): List<Pair<Int, Int>> = from.parts.filter { shown == null || it.name in shown }.map { p -> spans.getOrPut(p.name + p.first) { var a = Int.MAX_VALUE; var b = -1; for (k in p.first until p.first + p.count) { val i = from.index.getInt(k * 4); if (i < a) a = i; if (i > b) b = i }; a to b } }.filter { it.second >= it.first }
    companion object { private const val CY = 1.300f; private const val CZ = -.004f; private fun bell(x: Float, w: Float) = exp(-(x / w) * (x / w))
        fun usual() = FloatArray(Clay.entries.size) { Clay.entries[it].usual }
        private fun copyOf(b: java.nio.ByteBuffer): java.nio.ByteBuffer { val s = b.duplicate().order(java.nio.ByteOrder.nativeOrder()); s.position(0); val n = Model.direct(s.limit()); n.put(s); n.flip(); return n } }
}
