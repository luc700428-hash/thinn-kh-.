package io.atmos.weather.melt

import android.content.Context
import android.graphics.Bitmap
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.isle.Island
import io.atmos.weather.isle.Measured
import io.atmos.weather.isle.Spot
import io.atmos.weather.radar.RadarFrame
import io.atmos.weather.radar.RadarRepository
import io.atmos.weather.radar.RadarTile
import io.atmos.weather.satellite.ForecastStep
import io.atmos.weather.satellite.WeatherField
import io.atmos.weather.sky.SkyEphemeris
import io.atmos.weather.sky.StarSky
import io.atmos.weather.typhoon.StormTimeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The radar pictures of the last two hours in one texture, and which way the rain went between each two of them. */
internal class RadarFilm(val times: LongArray, val cells: List<ByteArray>, val pixels: ByteArray, val flow: ByteArray, val cols: Int, val rows: Int) {
    val count get() = times.size; val width get() = cols * RainNowcast.W; val height get() = rows * RainNowcast.H
    /** Between which two pictures second [at] lies: the first, the second, how far, and how many ten minutes past the newest. */
    fun at(at: Double, out: FloatArray) { val n = count; if (n == 0) { out.fill(0f); return }; if (at >= times[n - 1]) { out[0] = n - 1f; out[1] = n - 1f; out[2] = 0f; out[3] = (((at - times[n - 1]) / 600.0).coerceAtMost(9.0) + 1e-4).toFloat(); return }
        var k = 0; while (k < n - 2 && times[k + 1] <= at) k++; if (n == 1) { out[0] = 0f; out[1] = 0f; out[2] = 0f; out[3] = 1e-4f; return }; out[0] = k.toFloat(); out[1] = k + 1f; out[2] = ((at - times[k]) / (times[k + 1] - times[k])).toFloat().coerceIn(0f, 1f); out[3] = 0f }
    /** Where the first cell lies on the island and how large a cell is. */
    fun geo(l: Island) = floatArrayOf(l.x(lon(0f)), l.z(lat(0f)), l.x(lon(1f)) - l.x(lon(0f)), l.z(lat(1f)) - l.z(lat(0f)))
    /** The echo over a place at second [at], in dBZ; 0 where there is none. The same way through the pictures as the painter's. */
    fun echo(lat: Double, lon: Double, at: Double): Float { if (count == 0) return 0f; val t = FloatArray(4); at(at, t); var x = RainNowcast.cellX(lon); var y = RainNowcast.cellY(lat); val k = t[1].toInt(); val v = FloatArray(2)
        if (t[3] > 0f) { repeat(3) { way(k, x, y, v); x -= v[0] * t[3] / 3; y -= v[1] * t[3] / 3 }; return cell(k, x, y) }
        way(k, x, y, v); return cell(t[0].toInt(), x - v[0] * t[2], y - v[1] * t[2]) * (1 - t[2]) + cell(k, x + v[0] * (1 - t[2]), y + v[1] * (1 - t[2])) * t[2] }
    private fun cell(k: Int, x: Float, y: Float): Float { val i = floor(x).toInt(); val j = floor(y).toInt(); if (i < 0 || j < 0 || i >= RainNowcast.W - 1 || j >= RainNowcast.H - 1) return 0f; val c = cells[k]; val p = x - i; val q = y - j; fun e(a: Int, b: Int): Float { val d = c[b * RainNowcast.W + a]; return if (d <= 0) 0f else d.toFloat() }; return (e(i, j) * (1 - p) + e(i + 1, j) * p) * (1 - q) + (e(i, j + 1) * (1 - p) + e(i + 1, j + 1) * p) * q }
    private fun way(k: Int, x: Float, y: Float, out: FloatArray) { val i = (x / 12f - .5f).coerceIn(0f, 38.99f); val j = (y / 12f - .5f).coerceIn(0f, 38.99f); val a = i.toInt(); val b = j.toInt(); val p = i - a; val q = j - b; fun f(c: Int, d: Int, n: Int) = ((flow[((d + k * 40) * 40 + c) * 4 + n].toInt() and 255) - 128) / 8f
        for (n in 0..1) out[n] = (f(a, b, n) * (1 - p) + f(a + 1, b, n) * p) * (1 - q) + (f(a, b + 1, n) * (1 - p) + f(a + 1, b + 1, n) * p) * q }

    companion object {
        /** The other way round from [RainNowcast.cellX] and cellY. */ private fun lon(i: Float) = RainNowcast.WEST + i * RainNowcast.CELL + .0084; private fun lat(j: Float) = RainNowcast.SOUTH + j * RainNowcast.CELL - .0017
        private val ways = object : LinkedHashMap<Long, ByteArray>(20, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Long, ByteArray>) = size > 26 }
        /** [frames] oldest first. Takes a while the first time: not on the main thread. */
        fun of(frames: List<RainRadar.Frame>, /** Tells the ways of the rain from those of the clouds. */ salt: Long = 0): RadarFilm? { if (frames.isEmpty()) return null; val f = frames.takeLast(16); val n = f.size; val cols = minOf(4, n); val rows = ceil(n / cols.toFloat()).toInt(); val w = RainNowcast.W; val px = ByteArray(cols * w * rows * RainNowcast.H); val flow = ByteArray(40 * 40 * 4 * n)
            for (k in 0 until n) { val d = f[k].dbz; val ox = k % cols * w; val oy = k / cols * RainNowcast.H; for (y in 0 until RainNowcast.H) { val o = (oy + y) * cols * w + ox; for (x in 0 until w) { val q = d[y * w + x]; if (q > 0) px[o + x] = minOf(255, q * 4).toByte() } }
                val way = if (k == 0) null else synchronized(ways) { ways[(f[k].at.epochSecond * 20 + (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600) * 10 + salt] } ?: turn(f, k); if (way != null) { synchronized(ways) { ways[(f[k].at.epochSecond * 20 + (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600) * 10 + salt] = way }; way.copyInto(flow, k * 6400) } else for (i in 0 until 1600) { val o = k * 6400 + i * 4; flow[o] = -128; flow[o + 1] = -128; flow[o + 3] = -1 } }
            return RadarFilm(LongArray(n) { f[it].at.epochSecond }, f.map { it.dbz }, px, flow, cols, rows) }
        /** The shift between picture k-1 and picture k, in eighths of a cell round 128. */
        private fun turn(f: List<RainRadar.Frame>, k: Int): ByteArray { val steps = (f[k].at.epochSecond - f[k - 1].at.epochSecond) / 600f; val near = ArrayList<ByteArray>(); near += f[k].dbz; var i = k - 1; while (i >= 0 && near.size < 3 && f[i + 1].at.epochSecond - f[i].at.epochSecond == 600L) near += f[i--].dbz; if (near.size < 2) near += f[k - 1].dbz; val m = RainNowcast.motion(near); val s = if (near.size == 2 && steps > 1.5f) 1f else steps.coerceAtMost(3f)
            return ByteArray(6400) { q -> val c = q / 4; when (q % 4) { 0 -> eighth(m.vx[c] * s); 1 -> eighth(m.vy[c] * s); 3 -> -1; else -> 0 } } }
        private fun eighth(v: Float) = (v * 8 + 128).toInt().coerceIn(0, 255).toByte()
    }
}
