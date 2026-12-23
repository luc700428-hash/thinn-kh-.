package io.atmos.weather.widgets.game.three

import android.graphics.Bitmap
import android.graphics.Canvas
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.WeatherBuddyArt
import io.atmos.weather.widgets.game.*
import kotlin.math.cos
import kotlin.math.sin

/** Faces for the world: painted flat, then laid on the front of a head. */
internal object FaceArt {
    /** The traveller's face on a square bitmap; see-through where there is only skin. */
    fun hero(b: Bitmap, look: Look, mien: Mien, flow: MienFlow?, t: Float, lx: Float, ly: Float, detail: Float, hair: Int) { b.eraseColor(0); val c = Canvas(b); val k = b.width / 1024f; val p = Pen().on(c); c.save(); c.translate(512f * k, 600f * k); c.scale(14.2f * k, 14.2f * k); FacePaint.draw(p, look, mien, flow, true, t, lx, ly, detail, hair); c.restore() }
    /** The companion's: its own face, or one of the seventy moving ones. [mid]: how high the face sits, 0…1 from the top. */
    fun spirit(b: Bitmap, look: Look, mien: Mien, flow: MienFlow?, moving: BuddyFace?, t: Float, lx: Float, ly: Float, detail: Float, mid: Float) { b.eraseColor(0); val c = Canvas(b); val k = b.width / 1024f; val p = Pen().on(c); c.save(); c.translate(512f * k, mid * 1024f * k)
        if (look.classic && moving != null) { c.scale(15.4f * k, 15.4f * k); c.translate(-50f, -44f); BuddyExpression.draw(c, WeatherBuddyArt.Kind.SUN, moving, t * 1000f / BuddyExpression.LOOP_MS % 1f, lx, ly) } else { c.scale(15.4f * k, 15.4f * k); FacePaint.draw(p, look, mien, flow, false, t, lx, ly, detail, 0xFF53363E.toInt()) }; c.restore() }
    /** A bunch of leaves, white with its shade in red; the painting rules give it colour. */
    fun leaves(n: Int = 256): Bitmap { val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888); val p = Pen().on(Canvas(b)); val u = n / 100f; for (i in 0 until 58) { val a = dice(i, 1) * 6.283f; val r = 38f * kotlin.math.sqrt(dice(i, 2)); val x = 50f + cos(a) * r; val y = 50f + sin(a) * r; val s = 8.5f + 5f * dice(i, 3); val v = (120 + 135 * (i / 58f)).toInt(); p.with(x * u, y * u, dice(i, 4) * 360f) { shape((0xFF shl 24) or (v shl 16) or (v shl 8) or v) { moveTo(-s * u, 0f); quadTo(-s * .1f * u, -s * .62f * u, s * u, 0f); quadTo(-s * .1f * u, s * .62f * u, -s * u, 0f); close() } } }; return b }
    /** Paper and brush in three sizes, seamless. */
    fun paper(n: Int = 256): java.nio.ByteBuffer { val d = Model.direct(n * n * 4); fun h(x: Int, y: Int, s: Int, m: Int): Float { return dice(Math.floorMod(x, m) * 131 + Math.floorMod(y, m) * 7919, s) }
        fun v(x: Float, y: Float, s: Int, m: Int): Float { val i = Math.floor(x.toDouble()).toInt(); val j = Math.floor(y.toDouble()).toInt(); val a = smooth(x - i); val b = smooth(y - j); return lerp(lerp(h(i, j, s, m), h(i + 1, j, s, m), a), lerp(h(i, j + 1, s, m), h(i + 1, j + 1, s, m), a), b) }
        for (y in 0 until n) for (x in 0 until n) { val q = x / n.toFloat(); val w = y / n.toFloat(); var r = 0f; var g = 0f; var a = .5f; var m = 4; for (o in 0..4) { r += a * v(q * m, w * m, 11 + o, m); g += a * v(q * m * 2, w * m * 2, 31 + o, m * 2); a *= .55f; m *= 2 }; val c = { z: Float -> (clamp((z / 1.08f - .5f) * 1.9f + .5f) * 255f).toInt().toByte() }; d.put(c(r)).put(c(g)).put((dice(y * n + x, 5) * 255f).toInt().toByte()).put(-1) }; d.flip(); return d }
}
