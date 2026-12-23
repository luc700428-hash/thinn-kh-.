package io.atmos.weather.widgets.game.three

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Small quick things in the world: every one a card that looks at the eye. The kinds are drawn by the painting rules. */
class Sparks3(private val most: Int = 1400) {
    companion object { const val GLOW = 0f; const val PUFF = 1f; const val STREAK = 2f; const val STAR = 3f; const val HEART = 4f; const val BUBBLE = 5f; const val PETAL = 6f; const val RING = 7f; const val GLINT = 8f; const val FLAKE = 9f }
    var count = 0; private set
    /** What shines here lights the world too. */ var lights: Lights3? = null
    private val a = FloatArray(most * N); private val r = Random(7); private val out: ByteBuffer = ByteBuffer.allocateDirect(most * 48).order(ByteOrder.nativeOrder()); private val f = FloatArray(12)
    /** [stretch] > 0: drawn long along its way. [grow]: how much bigger it is at the end. */
    fun add(kind: Float, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, size: Float, life: Float, rgb: Int, alpha: Float = 1f, fall: Float = 0f, drag: Float = 0f, grow: Float = 0f, turn: Float = 0f, stretch: Float = 0f, floor: Float = -99f) {
        if (kind == GLOW && size > .24f && alpha > .7f) lights?.flash(x, y, z + .2f, rgb, (size * 2.2f).coerceAtMost(2.4f), 1.4f + size * 4f, life.coerceIn(.06f, .8f), .01f, vx, vy, vz)
        if (count >= most) return; val o = count++ * N; a[o] = x; a[o + 1] = y; a[o + 2] = z; a[o + 3] = vx; a[o + 4] = vy; a[o + 5] = vz; a[o + 6] = size; a[o + 7] = 0f; a[o + 8] = life; a[o + 9] = ((rgb shr 16) and 255) / 255f; a[o + 10] = ((rgb shr 8) and 255) / 255f; a[o + 11] = (rgb and 255) / 255f; a[o + 12] = alpha; a[o + 13] = fall; a[o + 14] = drag; a[o + 15] = grow; a[o + 16] = r.nextFloat() * 6.28f; a[o + 17] = turn; a[o + 18] = stretch; a[o + 19] = kind; a[o + 20] = floor }
    /** [n] at once from one point, [speed] in every way, [up] added; [flat] keeps them low. */
    fun burst(kind: Float, x: Float, y: Float, z: Float, n: Int, speed: Float, up: Float, size: Float, life: Float, rgb: Int, alpha: Float = 1f, fall: Float = 0f, drag: Float = 2f, grow: Float = 0f, stretch: Float = 0f, flat: Float = 1f, floor: Float = -99f) { if (n >= 8 && (kind == GLOW || kind == STAR || kind == GLINT || kind == STREAK && speed > 4f)) lights?.flash(x, y + .1f, z + .25f, rgb, (.55f + n * .035f).coerceAtMost(2.2f), 1.8f + speed * .45f, (life * .9f).coerceIn(.18f, .9f)); for (i in 0 until n) { val q = r.nextFloat() * 6.2832f; val e = (r.nextFloat() * 2f - 1f); val c = kotlin.math.sqrt(1f - e * e); val s = speed * (.35f + .65f * r.nextFloat()); add(kind, x, y, z, cos(q) * c * s, e * s * flat + up * (.5f + .5f * r.nextFloat()), sin(q) * c * s, size * (.6f + .8f * r.nextFloat()), life * (.6f + .6f * r.nextFloat()), rgb, alpha, fall, drag, grow, (r.nextFloat() - .5f) * 8f, stretch, floor) } }
    fun update(dt: Float) { var i = 0; while (i < count) { val o = i * N; a[o + 7] += dt; if (a[o + 7] >= a[o + 8]) { val l = --count * N; System.arraycopy(a, l, a, o, N); continue }; val d = exp(-a[o + 14] * dt); a[o + 3] *= d; a[o + 4] = a[o + 4] * d - a[o + 13] * dt; a[o + 5] *= d; a[o] += a[o + 3] * dt; a[o + 1] += a[o + 4] * dt; a[o + 2] += a[o + 5] * dt; a[o + 16] += a[o + 17] * dt; if (a[o + 1] < a[o + 20]) { a[o + 1] = a[o + 20]; a[o + 4] = -a[o + 4] * .35f; a[o + 3] *= .6f; a[o + 5] *= .6f }; i++ } }
    fun clear() { count = 0 }
    fun bytes(): ByteBuffer { out.clear(); for (i in 0 until count) { val o = i * N; val u = a[o + 7] / a[o + 8]; val k = a[o + 19]; val size = a[o + 6] * (1f + a[o + 15] * u) * (if (k == PUFF || k == RING || k == BUBBLE) minOf(1f, u * 8f + .3f) else if (k == GLOW || k == STREAK || k == GLINT || k == STAR || k == HEART) 1f - u * u * .7f else 1f); val fade = if (k == PUFF || k == RING) (1f - u) * (1f - u) else minOf(1f, (1f - u) * 3.2f) * minOf(1f, u * 14f + .25f)
            f[0] = a[o]; f[1] = a[o + 1]; f[2] = a[o + 2]; f[3] = size; f[4] = a[o + 9]; f[5] = a[o + 10]; f[6] = a[o + 11]; f[7] = a[o + 12] * fade; f[8] = a[o + 16]; f[9] = 0f; f[10] = 0f; f[11] = k; val s = a[o + 18]; if (s > 0f) { f[9] = a[o + 3] * s; f[10] = a[o + 4] * s; stretchZ = a[o + 5] * s; way(f) }; for (q in 0..11) out.putFloat(f[q]) }; out.flip(); return out }
    /** The eye's sideways and up, set by the scene before drawing: a streak lies along its way as seen. */
    val right = floatArrayOf(1f, 0f, 0f); val up = floatArrayOf(0f, 1f, 0f); private var stretchZ = 0f
    private fun way(f: FloatArray) { val x = f[9]; val y = f[10]; val z = stretchZ; f[9] = x * right[0] + y * right[1] + z * right[2]; f[10] = x * up[0] + y * up[1] + z * up[2]; if (f[9] == 0f && f[10] == 0f) f[10] = 1e-3f }
    private val N get() = 21
}
/** The light a blade leaves behind: pairs of points, tip and hilt, the newest first. */
class Ribbon3 { companion object { const val MOST = 40 }
    private val p = FloatArray(MOST * 7); var count = 0; private set; var r = 1f; var g = 1f; var b = 1f; var alpha = 1f; var life = .16f; private val out = ByteBuffer.allocateDirect(MOST * 80).order(ByteOrder.nativeOrder())
    fun push(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) { System.arraycopy(p, 0, p, 7, (MOST - 1) * 7); p[0] = ax; p[1] = ay; p[2] = az; p[3] = bx; p[4] = by; p[5] = bz; p[6] = 0f; if (count < MOST) count++ }
    fun update(dt: Float) { for (i in 0 until count) p[i * 7 + 6] += dt; while (count > 0 && p[(count - 1) * 7 + 6] > life) count-- }
    fun clear() { count = 0 }
    fun bytes(): ByteBuffer { out.clear(); for (i in 0 until count) { val o = i * 7; val k = clamp(1f - p[o + 6] / life); for (e in 0..1) { out.putFloat(p[o + e * 3]).putFloat(p[o + e * 3 + 1]).putFloat(p[o + e * 3 + 2]); out.putFloat(r).putFloat(g).putFloat(b).putFloat(alpha); out.putFloat(k).putFloat(if (e == 0) 1f else 0f); out.putFloat(0f) } }; out.flip(); return out }
}
