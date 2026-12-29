package io.atmos.weather.isle

import android.content.Context
import android.graphics.Bitmap
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.melt.RadarFilm
import io.atmos.weather.radar.RadarProjection
import io.atmos.weather.satellite.SatelliteSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The clouds over the island as the satellite sees them (Himawari-9, infrared: the same by day and by night), brought onto
 * the radar's own net. So both lie exactly over each other, and between two pictures the clouds move along their own way,
 * as the rain does.
 */
internal object Clouds {
    private const val NET = RainNowcast.CELL
    private const val EAST = RainNowcast.WEST + RainNowcast.W * NET; private const val NORTH = RainNowcast.SOUTH + RainNowcast.H * NET
    /** How much cloud a point of the picture shows, 0…1: the ground is warm and dark, high tops are cold and bright, the highest coloured. */
    fun thick(p: Int): Float { val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255; if (p ushr 24 < 40) return 0f; val hi = max(r, max(g, b)); val lo = min(r, min(g, b)); if (hi - lo > 40) return 1f; val x = (((r + g + b) / 3f - 96f) / 124f).coerceIn(0f, 1f); return x * x * (3 - 2 * x) }
    /** One picture on the radar's net, 0…60. */
    fun net(tiles: Map<SatelliteSource.Tile, Bitmap>, zoom: Int): ByteArray? { if (tiles.isEmpty()) return null; val w = RainNowcast.W; val h = RainNowcast.H; val out = ByteArray(w * h); val n = (1 shl zoom).toDouble(); val px = HashMap<SatelliteSource.Tile, IntArray>(); val size = tiles.values.first().width
        for ((t, b) in tiles) px[t] = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        fun at(x: Int, y: Int): Float { val t = SatelliteSource.Tile(zoom, Math.floorDiv(x, size), Math.floorDiv(y, size)); val a = px[t] ?: return 0f; return thick(a[Math.floorMod(y, size) * size + Math.floorMod(x, size)]) }
        val xs = DoubleArray(w) { ((RainNowcast.WEST + it * NET + .0084) + 180) / 360 * n * size - .5 }
        for (j in 0 until h) { val lat = Math.toRadians(RainNowcast.SOUTH + j * NET - .0017); val y = (1 - kotlin.math.ln(kotlin.math.tan(lat) + 1 / kotlin.math.cos(lat)) / Math.PI) / 2 * n * size - .5; val b = floor(y).toInt(); val q = (y - b).toFloat()
            for (i in 0 until w) { val a = floor(xs[i]).toInt(); val p = (xs[i] - a).toFloat(); out[j * w + i] = (((at(a, b) * (1 - p) + at(a + 1, b) * p) * (1 - q) + (at(a, b + 1) * (1 - p) + at(a + 1, b + 1) * p) * q) * 60f).toInt().toByte() } }
        return out }
    /** The last two hours, newest first asked for; [step] is given what is there each time another one has come. */
    suspend fun film(c: Context, most: Int = 7, step: suspend (RadarFilm) -> Unit) = withContext(Dispatchers.IO) { val channel = SatelliteSource.Channel.INFRARED; val times = SatelliteSource.frames(channel); val some = times.asReversed().filterIndexed { i, _ -> i % 2 == 0 }.take(most); val need = SatelliteSource.tilesFor(RainNowcast.WEST, RainNowcast.SOUTH, EAST, NORTH, 44.0, channel.maxZoom, 16); val have = ArrayList<RainRadar.Frame>()
        for ((k, t) in some.withIndex()) { val got = coroutineScope { need.map { q -> async { q to SatelliteSource.tile(c, channel, t, q) } }.awaitAll() }; if (got.any { it.second == null }) continue; val d = withContext(Dispatchers.Default) { net(got.associate { it.first to it.second!! }, need[0].z) } ?: continue; have += RainRadar.Frame(t, d)
            if (k == 0 || k == 3 || k == some.lastIndex) withContext(Dispatchers.Default) { RadarFilm.of(have.sortedBy { it.at }, salt = 7) }?.let { step(it) } } }
}
