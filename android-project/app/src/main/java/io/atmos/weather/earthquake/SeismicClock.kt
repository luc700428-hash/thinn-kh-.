package io.atmos.weather.earthquake

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/**
 * The right time for everything an earthquake is counted by. A phone whose clock is five seconds slow used to count five
 * seconds too many, and one more than fifteen seconds slow took a warning for one from the future and stayed silent.
 * The time is asked of a time server and then runs on by the phone's steady counter, so changing the phone's clock changes
 * nothing. Until an answer has come, the phone's own clock is used.
 */
internal object SeismicClock {
    private class Set(val wall: Long, val steady: Long)
    @Volatile private var set: Set? = null
    @Volatile private var asked = 0L
    private const val AGAIN = 30 * 60_000L
    fun now(): Long { val s = set ?: return System.currentTimeMillis(); return runCatching { s.wall + (SystemClock.elapsedRealtime() - s.steady) }.getOrDefault(System.currentTimeMillis()) }
    /** How far the phone's own clock is off, in milliseconds; null while that is not known. */
    val offMs: Long? get() = set?.let { System.currentTimeMillis() - now() }

    suspend fun sync(force: Boolean = false) = withContext(Dispatchers.IO) {
        val at = SystemClock.elapsedRealtime(); if (!force && set != null && at - (set?.steady ?: 0) < AGAIN) return@withContext
        if (!force && asked != 0L && at - asked < 20_000L) return@withContext; asked = at
        val told = HOSTS.firstNotNullOfOrNull { runCatching { ntp(it) }.getOrNull() } ?: system() ?: runCatching { web() }.getOrNull()
        if (told != null) take(told.first, told.second)
    }
    /** Two sources a day apart are not both right; a time outside these years is no time. */
    internal fun take(wall: Long, steady: Long) { if (wall in 1_767_000_000_000L..4_102_444_800_000L) set = Set(wall, steady) }
    internal fun forget() { set = null; asked = 0L }

    private val HOSTS = listOf("time.google.com", "tock.stdtime.gov.tw", "time.cloudflare.com")
    /** Simple Network Time Protocol, RFC 4330: the way there and back is halved. */
    private fun ntp(host: String): Pair<Long, Long>? = DatagramSocket().use { socket ->
        socket.soTimeout = 1500; val b = ByteArray(48); b[0] = 0x1B; val out = SystemClock.elapsedRealtime()
        socket.send(DatagramPacket(b, 48, InetAddress.getByName(host), 123)); val answer = DatagramPacket(ByteArray(48), 48); socket.receive(answer); val back = SystemClock.elapsedRealtime()
        if (back - out > 1200) null else read(answer.data, back - out)?.let { it to back }
    }
    internal fun read(b: ByteArray, tripMs: Long): Long? {
        if (b.size < 48 || (b[0].toInt() and 7) != 4 || (b[0].toInt() shr 6 and 3) == 3 || (b[1].toInt() and 255) !in 1..15) return null
        fun stamp(o: Int): Long { var s = 0L; for (i in 0..3) s = s shl 8 or (b[o + i].toLong() and 255); var f = 0L; for (i in 4..7) f = f shl 8 or (b[o + i].toLong() and 255); return (s - 2_208_988_800L) * 1000 + (f * 1000 shr 32) }
        val came = stamp(32); val left = stamp(40); if (left < came) return null; return left + (tripMs - (left - came)).coerceAtLeast(0) / 2
    }
    private fun system(): Pair<Long, Long>? = if (android.os.Build.VERSION.SDK_INT < 33) null else runCatching { SystemClock.currentNetworkTimeClock().millis() to SystemClock.elapsedRealtime() }.getOrNull()
    /** The Date of a web answer has whole seconds only: half a second is added, so it is off by half a second at most. */
    private fun web(): Pair<Long, Long>? { val c = URL("https://www.cwa.gov.tw/").openConnection() as HttpURLConnection; return try { c.requestMethod = "HEAD"; c.connectTimeout = 4000; c.readTimeout = 4000; val out = SystemClock.elapsedRealtime(); val d = c.date; val back = SystemClock.elapsedRealtime(); if (d <= 0) null else d + 500 + (back - out) / 2 to back } finally { c.disconnect() } }
    /** Asked again and again while a page that counts is open, or the watch for earthquakes runs. */
    suspend fun keep() { while (true) { withTimeoutOrNull(12_000) { runCatching { sync() } }; kotlinx.coroutines.delay(if (set == null) 30_000L else AGAIN) } }
}
