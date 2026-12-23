package io.atmos.weather.widgets.game.three

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal const val RAD = (PI / 180.0).toFloat()
internal fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
internal fun clamp(x: Float, a: Float = 0f, b: Float = 1f) = if (x < a) a else if (x > b) b else x
internal fun smooth(x: Float): Float { val k = clamp(x); return k * k * (3f - 2f * k) }
internal fun step(a: Float, b: Float, x: Float) = smooth((x - a) / (b - a))
/** The same dice for the same number, 0…1. */
internal fun dice(i: Int, seed: Int): Float { var h = i * 374761393 + seed * 668265263; h = (h xor (h ushr 13)) * 1274126177; h = h xor (h ushr 16); return (h and 0xFFFFFF) / 16777216f }

/** 4×4 matrices as sixteen floats, column after column; nothing here makes garbage once it runs. */
internal object M4 {
    fun new() = FloatArray(16).also { one(it) }
    fun one(m: FloatArray): FloatArray { m.fill(0f); m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f; return m }
    fun copy(from: FloatArray, to: FloatArray): FloatArray { System.arraycopy(from, 0, to, 0, 16); return to }
    private val tmp = ThreadLocal.withInitial { FloatArray(16) }
    fun mul(out: FloatArray, a: FloatArray, b: FloatArray): FloatArray { val t = tmp.get()!!; for (c in 0..3) for (r in 0..3) t[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3]; System.arraycopy(t, 0, out, 0, 16); return out }
    fun move(m: FloatArray, x: Float, y: Float, z: Float): FloatArray { for (r in 0..3) m[12 + r] += m[r] * x + m[4 + r] * y + m[8 + r] * z; return m }
    fun scale(m: FloatArray, x: Float, y: Float = x, z: Float = x): FloatArray { for (r in 0..3) { m[r] *= x; m[4 + r] *= y; m[8 + r] *= z }; return m }
    private fun turn(m: FloatArray, a: Float, i: Int, j: Int): FloatArray { val s = sin(a); val c = cos(a); for (r in 0..3) { val p = m[i * 4 + r]; val q = m[j * 4 + r]; m[i * 4 + r] = p * c + q * s; m[j * 4 + r] = q * c - p * s }; return m }
    fun rotX(m: FloatArray, a: Float) = turn(m, a, 1, 2); fun rotY(m: FloatArray, a: Float) = turn(m, a, 2, 0); fun rotZ(m: FloatArray, a: Float) = turn(m, a, 0, 1)
    /** Yaw, then pitch, then roll. */ fun euler(m: FloatArray, yaw: Float, pitch: Float, roll: Float) = rotZ(rotX(rotY(m, yaw), pitch), roll)
    fun perspective(m: FloatArray, fov: Float, aspect: Float, near: Float, far: Float): FloatArray { m.fill(0f); val f = 1f / tan(fov / 2f); m[0] = f / aspect; m[5] = f; m[10] = (far + near) / (near - far); m[11] = -1f; m[14] = 2f * far * near / (near - far); return m }
    fun ortho(m: FloatArray, w: Float, h: Float, near: Float, far: Float): FloatArray { m.fill(0f); m[0] = 1f / w; m[5] = 1f / h; m[10] = -2f / (far - near); m[14] = -(far + near) / (far - near); m[15] = 1f; return m }
    fun look(m: FloatArray, ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float, ux: Float = 0f, uy: Float = 1f, uz: Float = 0f): FloatArray {
        var fx = tx - ex; var fy = ty - ey; var fz = tz - ez; var l = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f); fx /= l; fy /= l; fz /= l; var sx = fy * uz - fz * uy; var sy = fz * ux - fx * uz; var sz = fx * uy - fy * ux; l = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f); sx /= l; sy /= l; sz /= l; val vx = sy * fz - sz * fy; val vy = sz * fx - sx * fz; val vz = sx * fy - sy * fx
        m[0] = sx; m[4] = sy; m[8] = sz; m[1] = vx; m[5] = vy; m[9] = vz; m[2] = -fx; m[6] = -fy; m[10] = -fz; m[3] = 0f; m[7] = 0f; m[11] = 0f; m[12] = -(sx * ex + sy * ey + sz * ez); m[13] = -(vx * ex + vy * ey + vz * ez); m[14] = fx * ex + fy * ey + fz * ez; m[15] = 1f; return m }
    /** Where a point goes, into [out]. */
    fun point(m: FloatArray, x: Float, y: Float, z: Float, out: FloatArray): FloatArray { out[0] = m[0] * x + m[4] * y + m[8] * z + m[12]; out[1] = m[1] * x + m[5] * y + m[9] * z + m[13]; out[2] = m[2] * x + m[6] * y + m[10] * z + m[14]; if (out.size > 3) out[3] = m[3] * x + m[7] * y + m[11] * z + m[15]; return out }
    /** Turns that leave lengths alone: the inverse of such a matrix. */
    fun invRigid(out: FloatArray, m: FloatArray): FloatArray { val x = m[12]; val y = m[13]; val z = m[14]; val a = m[1]; val b = m[2]; val c = m[6]; out[0] = m[0]; out[5] = m[5]; out[10] = m[10]; val d = m[4]; val e = m[8]; val f = m[9]; out[1] = d; out[2] = e; out[6] = f; out[4] = a; out[8] = b; out[9] = c; out[3] = 0f; out[7] = 0f; out[11] = 0f; out[15] = 1f; out[12] = -(out[0] * x + out[4] * y + out[8] * z); out[13] = -(out[1] * x + out[5] * y + out[9] * z); out[14] = -(out[2] * x + out[6] * y + out[10] * z); return out }
    /** The axes of a matrix from the way −y should point and a hint for forward (+z). */
    fun aim(m: FloatArray, px: Float, py: Float, pz: Float, dx: Float, dy: Float, dz: Float, hx: Float, hy: Float, hz: Float): FloatArray { val l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f); val yx = -dx / l; val yy = -dy / l; val yz = -dz / l; var d = hx * yx + hy * yy + hz * yz; var zx = hx - yx * d; var zy = hy - yy * d; var zz = hz - yz * d; d = sqrt(zx * zx + zy * zy + zz * zz); if (d < 1e-4f) { zx = 0f; zy = 0f; zz = 1f; if (abs(yz) > .9f) { zy = 1f; zz = 0f }; d = 1f }; zx /= d; zy /= d; zz /= d
        m[4] = yx; m[5] = yy; m[6] = yz; m[8] = zx; m[9] = zy; m[10] = zz; m[0] = yy * zz - yz * zy; m[1] = yz * zx - yx * zz; m[2] = yx * zy - yy * zx; m[3] = 0f; m[7] = 0f; m[11] = 0f; m[12] = px; m[13] = py; m[14] = pz; m[15] = 1f; return m }
}
/** Two bones that must reach a point: the elbow (or knee) goes where [px],[py],[pz] pulls it. Returns the joint in [out]. */
internal fun reach(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float, l1: Float, l2: Float, px: Float, py: Float, pz: Float, out: FloatArray): FloatArray {
    var dx = bx - ax; var dy = by - ay; var dz = bz - az; var d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f); dx /= d; dy /= d; dz /= d; d = d.coerceIn(abs(l1 - l2) + 1e-3f, (l1 + l2) * .9995f); val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d); val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f)); var qx = px - dx * (px * dx + py * dy + pz * dz); var qy = py - dy * (px * dx + py * dy + pz * dz); var qz = pz - dz * (px * dx + py * dy + pz * dz); val q = sqrt(qx * qx + qy * qy + qz * qz).coerceAtLeast(1e-5f); qx /= q; qy /= q; qz /= q
    out[0] = ax + dx * a + qx * h; out[1] = ay + dy * a + qy * h; out[2] = az + dz * a + qz * h; out[3] = ax + dx * d; out[4] = ay + dy * d; out[5] = az + dz * d; return out }
