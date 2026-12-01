package io.atmos.weather.life

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * 天文模式 — for a phone on a tripod. A sensor can only expose for seconds, so the night sky is
 * built like Pixel's astrophotography: many long frames (up to 5 minutes in all), each aligned on
 * the stars (which drift as the Earth turns) while the ground stays put, then averaged and
 * stretched so the Milky Way shows.
 */
object AstroStack {
    /** Total exposure choices, in seconds. */
    val TOTALS = listOf(30, 60, 120, 240, 300)

    /** How the burst is planned from the camera's limits: per-frame exposure (ns), ISO and frame count. */
    data class Plan(val frameNs: Long, val iso: Int, val frames: Int) { val totalSeconds get() = frameNs * frames / 1_000_000_000.0 }

    fun plan(totalSeconds: Int, maxExposureNs: Long?, isoRange: android.util.Range<Int>?): Plan {
        val longest = (maxExposureNs ?: 250_000_000L).coerceAtMost(16_000_000_000L).coerceAtLeast(30_000_000L)
        val frames = ((totalSeconds * 1_000_000_000.0) / longest).roundToInt().coerceIn(4, 120)
        val iso = (isoRange?.let { (if (longest >= 4_000_000_000L) 1600 else 3200).coerceIn(it.lower, it.upper) } ?: 1600)
        return Plan(longest, iso, frames)
    }

    /** Stacks frames two ways at once: aligned on the stars (the sky) and left in place (the ground). */
    class Stacker {
        private var w = 0; private var h = 0; var used = 0; private set
        private lateinit var sr: ShortArray; private lateinit var sg: ShortArray; private lateinit var sb: ShortArray
        private lateinit var gr: ShortArray; private lateinit var gg: ShortArray; private lateinit var gb: ShortArray
        private var stars: List<IntArray> = emptyList()       // brightest points of the first frame, quarter size
        private lateinit var refHp: FloatArray
        private var qw = 0; private var qh = 0

        fun add(frame: Bitmap) {
            val f = if (used > 0 && (frame.width != w || frame.height != h)) Bitmap.createScaledBitmap(frame, w, h, true) else frame
            val px = IntArray(f.width * f.height); f.getPixels(px, 0, f.width, 0, 0, f.width, f.height)
            if (used == 0) {
                w = f.width; h = f.height
                sr = ShortArray(w * h); sg = ShortArray(w * h); sb = ShortArray(w * h)
                gr = ShortArray(w * h); gg = ShortArray(w * h); gb = ShortArray(w * h)
                qw = max(16, w / 4); qh = max(16, h / 4)
                refHp = highPass(f)
                stars = brightest(refHp, qw, qh, 220)
                add(px, 0, 0); used = 1; return
            }
            var dx = 0; var dy = 0
            if (stars.size >= 6) {
                val hp = highPass(f)
                val (bx, by) = bestShift(hp)
                dx = bx * 4; dy = by * 4
            }
            add(px, dx, dy); used++
        }

        private fun add(px: IntArray, dx: Int, dy: Int) {
            for (y in 0 until h) {
                val sy = y + dy
                for (x in 0 until w) {
                    val i = y * w + x; val c = px[i]
                    gr[i] = (gr[i] + ((c shr 16) and 255)).toShort(); gg[i] = (gg[i] + ((c shr 8) and 255)).toShort(); gb[i] = (gb[i] + (c and 255)).toShort()
                    val sx = x + dx
                    val s = if (sy in 0 until h && sx in 0 until w) px[sy * w + sx] else c
                    sr[i] = (sr[i] + ((s shr 16) and 255)).toShort(); sg[i] = (sg[i] + ((s shr 8) and 255)).toShort(); sb[i] = (sb[i] + (s and 255)).toShort()
                }
            }
        }

        /** Quarter-size grey picture minus its local average: stars stand out, the sky glow is gone. */
        private fun highPass(b: Bitmap): FloatArray {
            val small = Bitmap.createScaledBitmap(b, qw, qh, true)
            val px = IntArray(qw * qh); small.getPixels(px, 0, qw, 0, 0, qw, qh); if (small !== b) small.recycle()
            val blur = BeautyFx.boxBlur(px, qw, qh, 4)
            return FloatArray(px.size) { i ->
                val c = px[i]; val q = blur[i]
                val g = .3f * ((c shr 16) and 255) + .59f * ((c shr 8) and 255) + .11f * (c and 255)
                val bg = .3f * ((q shr 16) and 255) + .59f * ((q shr 8) and 255) + .11f * (q and 255)
                (g - bg).coerceAtLeast(0f)
            }
        }

        private fun brightest(hp: FloatArray, w: Int, h: Int, n: Int): List<IntArray> {
            val out = ArrayList<Triple<Int, Int, Float>>()
            for (y in 2 until h - 2) for (x in 2 until w - 2) {
                val v = hp[y * w + x]
                if (v < 12f) continue
                var peak = true
                for (k in -1..1) { for (j in -1..1) if ((j != 0 || k != 0) && hp[(y + k) * w + x + j] > v) { peak = false; break }; if (!peak) break }
                if (peak) out += Triple(x, y, v)
            }
            return out.sortedByDescending { it.third }.take(n).map { intArrayOf(it.first, it.second) }
        }

        /** The shift that puts the most starlight back where the first frame's stars were. */
        private fun bestShift(hp: FloatArray): Pair<Int, Int> {
            var best = -1f; var bx = 0; var by = 0
            val range = 28
            for (dy in -range..range) for (dx in -range..range) {
                var s = 0f
                for (p in stars) {
                    val x = p[0] + dx; val y = p[1] + dy
                    if (x in 0 until qw && y in 0 until qh) s += hp[y * qw + x]
                }
                if (s > best) { best = s; bx = dx; by = dy }
            }
            return bx to by
        }

        /**
         * Sky from the star-aligned stack, ground from the fixed stack (picked where the picture is
         * dark and plain, softened at the join), then lifted: the sky glow set to near black and the
         * light stretched so faint stars and the Milky Way show without burning bright ones.
         */
        fun result(): Bitmap? {
            if (used == 0) return null
            val n = used.toFloat()
            // Sky or ground, block by block: whichever stack is sharper there wins (stars are sharp in the
            // star-aligned stack, buildings and trees in the fixed one); plain blocks go by darkness.
            val mw = max(8, w / 16); val mh = max(8, h / 16)
            val mask = FloatArray(mw * mh)
            fun lum(r: ShortArray, g: ShortArray, b: ShortArray, i: Int) = (r[i] + g[i] + b[i]) / (3f * n)
            for (y in 0 until mh) for (x in 0 until mw) {
                var ea = 0f; var ef = 0f; var sum = 0f; var cnt = 0
                val x0 = x * w / mw; val x1 = min(w - 1, (x + 1) * w / mw); val y0 = y * h / mh; val y1 = min(h - 1, (y + 1) * h / mh)
                var yy = y0
                while (yy < y1) {
                    var xx = x0
                    while (xx < x1) {
                        val i = yy * w + xx
                        val a0 = lum(sr, sg, sb, i); val f0 = lum(gr, gg, gb, i)
                        ea += abs(a0 - lum(sr, sg, sb, i + 1)) + abs(a0 - lum(sr, sg, sb, i + w))
                        ef += abs(f0 - lum(gr, gg, gb, i + 1)) + abs(f0 - lum(gr, gg, gb, i + w))
                        sum += f0; cnt++; xx += 2
                    }
                    yy += 2
                }
                val mean = sum / max(1, cnt)
                val dark = (1f - (mean - 40f) / 60f).coerceIn(0f, 1f)
                val total = ea + ef
                val detail = (total / max(1, cnt) / 6f).coerceIn(0f, 1f) // how much there is to judge by
                val score = if (total > 0f) .5f + (ea - ef) / total * 2.5f else .5f
                mask[y * mw + x] = (score.coerceIn(0f, 1f) * detail + dark * (1f - detail)).coerceIn(0f, 1f)
            }
            // Soften the mask.
            val soft = FloatArray(mask.size)
            for (y in 0 until mh) for (x in 0 until mw) {
                var s = 0f; var c = 0
                for (k in -2..2) for (j in -2..2) { val xx = x + j; val yy = y + k; if (xx in 0 until mw && yy in 0 until mh) { s += mask[yy * mw + xx]; c++ } }
                soft[y * mw + x] = s / c
            }
            // Black level and stretch from the sky's own statistics.
            val hist = IntArray(256)
            for (i in sr.indices step 5) hist[(((sr[i] + sg[i] + sb[i]) / (3f * n)).roundToInt()).coerceIn(0, 255)]++
            val total = hist.sum().toFloat()
            fun pct(p: Float): Int { var acc = 0f; for (v in 0..255) { acc += hist[v]; if (acc / total >= p) return v }; return 255 }
            val black = pct(.25f).toFloat() * .92f; val white = max(black + 30f, pct(.998f).toFloat())
            val out = IntArray(w * h)
            fun stretch(v: Float): Int {
                val x = ((v - black) / (white - black)).coerceIn(0f, 1.5f)
                val y = (kotlin.math.ln(1f + 9f * x) / kotlin.math.ln(10f)).coerceIn(0f, 1f) // log stretch, like an astro camera
                return (y.pow(1.05f) * 255f).roundToInt().coerceIn(0, 255)
            }
            for (y in 0 until h) {
                val my = min(mh - 1, y * mh / h)
                for (x in 0 until w) {
                    val i = y * w + x
                    val k = soft[my * mw + min(mw - 1, x * mw / w)]
                    val r = (sr[i] * k + gr[i] * (1 - k)) / n; val g = (sg[i] * k + gg[i] * (1 - k)) / n; val b = (sb[i] * k + gb[i] * (1 - k)) / n
                    out[i] = -0x1000000 or (stretch(r) shl 16) or (stretch(g) shl 8) or stretch(b)
                }
            }
            return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        }
    }
}

/**
 * True while the phone has been perfectly still for about two seconds (on a tripod or propped up),
 * from the gyroscope; false when held. Used to offer 天文模式 automatically.
 */
@Composable
fun rememberOnTripod(enabled: Boolean): Boolean {
    val ctx = LocalContext.current
    var still by remember { mutableStateOf(false) }
    DisposableEffect(enabled) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val gyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (!enabled || sm == null || gyro == null) { still = false; return@DisposableEffect onDispose { } }
        var calmSince = 0L
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val speed = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                val now = System.currentTimeMillis()
                if (speed > .015f) { calmSince = 0L; if (still) still = false }
                else { if (calmSince == 0L) calmSince = now; if (!still && now - calmSince > 2000) still = true }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(l, gyro, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    return still
}
