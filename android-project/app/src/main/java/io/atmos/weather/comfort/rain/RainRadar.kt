package io.atmos.weather.comfort.rain

import android.content.Context
import android.graphics.BitmapFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.net.ssl.HttpsURLConnection
import kotlin.math.floor

/**
 * The last radar pictures of Taiwan as numbers: CWA's 1000-dot composite (about 270 KB each, every
 * ten minutes), read back into dBZ on the radar's own 0.0125° grid. Every picture is loaded once
 * and kept for a little over two hours, so a refresh costs one picture at most.
 */
object RainRadar {
    class Frame(val at: Instant, val dbz: ByteArray)

    private const val PIXELS = 1000
    private const val DOT = 2.083333
    private const val LIMIT = 3_000_000
    /** Newer than this many seconds a picture is not published yet; older than [OLD] it says nothing about now. */
    private const val SOON = 4 * 60L
    const val OLD = 32 * 60L
    private const val KEEP = 135 * 60L

    /** CWA's own scale, 0 to 65 dBZ. */
    private val scale = intArrayOf(0x00FFFF, 0x00ECFF, 0x00DAFF, 0x00C8FF, 0x00B6FF, 0x00A3FF, 0x0091FF, 0x007FFF, 0x006DFF, 0x005BFF, 0x0048FF, 0x0036FF, 0x0024FF, 0x0012FF, 0x0000FF,
        0x00FF00, 0x00F400, 0x00E900, 0x00DE00, 0x00D300, 0x00C800, 0x00BE00, 0x00B400, 0x00AA00, 0x00A000, 0x009600, 0x33AB00, 0x66C000, 0x99D500, 0xCCEA00,
        0xFFFF00, 0xFFF400, 0xFFE900, 0xFFDE00, 0xFFD300, 0xFFC800, 0xFFB800, 0xFFA800, 0xFF9800, 0xFF8800, 0xFF7800, 0xFF6000, 0xFF4800, 0xFF3000, 0xFF1800,
        0xFF0000, 0xF40000, 0xE90000, 0xDE0000, 0xD30000, 0xC80000, 0xBE0000, 0xB40000, 0xAA0000, 0xA00000, 0x960000, 0xAB0033, 0xC00066, 0xD50099, 0xEA00CC,
        0xFF00FF, 0xEA00FF, 0xD500FF, 0xC000FF, 0xAB00FF, 0x9600FF)
    private val level = HashMap<Int, Int>(160).apply { scale.forEachIndexed { i, c -> put(c, i) } }
    /** dBZ of a colour of the scale, or null. */
    internal fun level(rgb: Int): Int? = level[rgb]

    /** [pixels]: the 1000 × 1000 picture. Coast lines, borders and the grid are filled from beside them; the printed legends count as no echo. */
    fun decode(pixels: IntArray): ByteArray {
        require(pixels.size == PIXELS * PIXELS); val w = RainNowcast.W; val h = RainNowcast.H
        fun value(x: Int, y: Int): Int { val c = pixels[y * PIXELS + x] and 0xFFFFFF; return level[c] ?: if (c == 0xFFFFFF || c == 0xE5E5E5) -1 else -2 }
        val g = IntArray(w * h)
        for (j in 0 until h) { val y = floor(PIXELS - j * DOT - .25).toInt().coerceIn(0, PIXELS - 1)
            for (i in 0 until w) { val x = floor(i * DOT + .25).toInt().coerceIn(0, PIXELS - 1); var v = value(x, y)
                if (v == -2) { val e = ArrayList<Int>(9); var none = 0; for (b in maxOf(0, y - 1)..minOf(PIXELS - 1, y + 1)) for (a in maxOf(0, x - 1)..minOf(PIXELS - 1, x + 1)) { val q = value(a, b); if (q >= 0) e += q else if (q == -1) none++ }; v = if (e.isNotEmpty() && e.size >= none) e.sorted()[e.size / 2] else if (none > 0) -1 else -2 }
                g[j * w + i] = v } }
        fun blank(x0: Int, x1: Int, y0: Int, y1: Int) { for (y in maxOf(0, y0) until minOf(h, y1)) for (x in maxOf(0, x0) until minOf(w, x1)) g[y * w + x] = -1 }
        blank(0, 165, h - 101, h); blank(367, w, h - 34, h); blank(446, w, 0, 158); blank(0, 67, 0, 48)
        repeat(4) { val was = g.copyOf(); for (y in 0 until h) for (x in 0 until w) if (was[y * w + x] == -2) { var sum = 0; var n = 0; var none = 0; for (b in maxOf(0, y - 1)..minOf(h - 1, y + 1)) for (a in maxOf(0, x - 1)..minOf(w - 1, x + 1)) { val q = was[b * w + a]; if (q >= 0) { sum += q; n++ } else if (q == -1) none++ }; g[y * w + x] = if (n > 0 && n >= none) (sum + n / 2) / n else if (none > 0) -1 else -2 } }
        return ByteArray(w * h) { if (g[it] < 0) RainNowcast.NONE else g[it].toByte() }
    }

    private val name = DateTimeFormatter.ofPattern("uuuuMMddHHmm").withZone(ZoneId.of("Asia/Taipei"))
    fun address(at: Instant) = "https://www.cwa.gov.tw/Data/radar/CV1_TW_1000_${name.format(at)}.png"
    /** The newest time that can be there by [now]. */
    fun newest(now: Instant): Instant = Instant.ofEpochSecond((now.epochSecond - SOON) / 600 * 600)

    private val lock = Mutex(); private val kept = HashMap<Long, Frame>(); private val missing = HashMap<Long, Long>(); private var folder: File? = null
    fun attach(c: Context) { if (folder == null) folder = File(c.applicationContext.cacheDir, "rain-radar") }

    /** The pictures up to [now], newest first and ten minutes apart; fewer than two when there is nothing to work with. */
    suspend fun recent(now: Instant = Instant.now()): List<Frame> = lock.withLock { withContext(Dispatchers.IO) {
        val top = newest(now).epochSecond; kept.keys.removeAll { top - it > KEEP }; missing.entries.removeAll { now.epochSecond - it.value > 60 }
        // The newest that is there: at most two steps back, the publisher is late now and then.
        val first = listOf(top, top - 600, top - 1200).firstOrNull { frame(it, now) != null } ?: return@withContext emptyList()
        coroutineScope { (1..3).map { k -> async { frame(first - 600L * k, now) } }.awaitAll() }
        val out = ArrayList<Frame>(); var t = first; while (out.size < 4) { out += kept[t] ?: break; t -= 600 }; trim(top); out } }

    /** The pictures of the last two hours that [recent] leaves out, oldest first, three at a time so that nobody waits long for the lock. A picture that is not there is left out. */
    suspend fun film(now: Instant = Instant.now(), step: suspend (List<Frame>) -> Unit): List<Frame> { var have = recent(now); if (have.isEmpty()) return emptyList(); step(have.asReversed()); val first = have[0].at.epochSecond
        for (a in 1..12 step 3) { val more = lock.withLock { withContext(Dispatchers.IO) { coroutineScope { (a..a + 2).filter { k -> have.none { it.at.epochSecond == first - 600L * k } }.map { k -> async { frame(first - 600L * k, now) } }.awaitAll() }.filterNotNull() } }; if (more.isNotEmpty()) { have = (have + more).sortedByDescending { it.at }; step(have.asReversed()) } }
        return have.asReversed() }

    /** The newest picture alone, for a first look; it is kept, so a closer look does not load it again. */
    suspend fun glance(now: Instant = Instant.now()): Frame? = lock.withLock { withContext(Dispatchers.IO) { val top = newest(now).epochSecond; missing.entries.removeAll { now.epochSecond - it.value > 60 }; listOf(top, top - 600, top - 1200).firstNotNullOfOrNull { frame(it, now) } } }

    private suspend fun frame(at: Long, now: Instant): Frame? {
        synchronized(kept) { kept[at] }?.let { return it }; if (synchronized(missing) { missing.containsKey(at) }) return null
        val file = folder?.let { File(it, "$at.gz") }
        val cells = file?.takeIf { it.isFile }?.let { f -> runCatching { GZIPInputStream(f.inputStream()).use { it.readBytes() } }.getOrNull()?.takeIf { it.size == RainNowcast.W * RainNowcast.H } }
            ?: load(Instant.ofEpochSecond(at))?.also { c -> if (file != null) runCatching { file.parentFile!!.mkdirs(); val part = File(file.path + ".part"); GZIPOutputStream(part.outputStream()).use { it.write(c) }; part.renameTo(file) } }
        if (cells == null) { synchronized(missing) { missing[at] = now.epochSecond }; return null }
        return Frame(Instant.ofEpochSecond(at), cells).also { synchronized(kept) { kept[at] = it } }
    }
    private fun trim(top: Long) { folder?.listFiles()?.forEach { f -> val t = f.name.removeSuffix(".gz").toLongOrNull(); if (t == null || top - t > KEEP) f.delete() } }

    private fun load(at: Instant): ByteArray? = try {
        val c = URL(address(at)).openConnection() as HttpsURLConnection; c.connectTimeout = 6000; c.readTimeout = 9000; c.instanceFollowRedirects = false
        try { if (c.responseCode != 200 || c.contentLengthLong > LIMIT) null else { val b = ByteArrayOutputStream(300_000); c.inputStream.use { i -> val q = ByteArray(16384); while (true) { val n = i.read(q); if (n < 0) break; if (b.size() + n > LIMIT) return null; b.write(q, 0, n) } }; picture(b.toByteArray()) } } finally { c.disconnect() }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    internal fun picture(png: ByteArray): ByteArray? { val b = BitmapFactory.decodeByteArray(png, 0, png.size, BitmapFactory.Options().apply { inScaled = false }) ?: return null; try { if (b.width != PIXELS || b.height != PIXELS) return null; val p = IntArray(PIXELS * PIXELS); b.getPixels(p, 0, PIXELS, 0, 0, PIXELS, PIXELS); return decode(p) } finally { b.recycle() } }
}
