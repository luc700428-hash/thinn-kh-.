package io.atmos.weather.snow

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.net.ssl.HttpsURLConnection

/** Where people in Taiwan go to see snow, each at its real height: the forecast is asked for that height. */
enum class Peak(val label: String, val lat: Double, val lon: Double, val high: Int) {
    DATUN("陽明山", 25.176, 121.522, 1092), LALA("拉拉山", 24.712, 121.431, 1650), TAIPING("太平山", 24.494, 121.535, 1950), XUESHAN("雪山", 24.383, 121.232, 3886), SIYUAN("思源埡口", 24.391, 121.354, 1948), HEHUAN("合歡山", 24.143, 121.272, 3275), ALISHAN("阿里山", 23.510, 120.803, 2216), YUSHAN("玉山", 23.470, 120.957, 3952)
}
/** [snow] and [ice]: the highest chance (%) in an hour of the next day; [at] when; [low] the lowest temperature. */
class PeakSnow(val peak: Peak, val snow: Int, val ice: Int, val at: Instant?, val low: Double)

object SnowPeaks {
    internal fun url() = "https://api.open-meteo.com/v1/forecast?latitude=${Peak.entries.joinToString(",") { "${it.lat}" }}&longitude=${Peak.entries.joinToString(",") { "${it.lon}" }}&elevation=${Peak.entries.joinToString(",") { "${it.high}" }}&hourly=temperature_2m,relative_humidity_2m,precipitation_probability,snowfall&forecast_days=3&timezone=GMT"
    internal fun parse(text: String, now: Instant): List<PeakSnow> { val a = if (text.trimStart().startsWith("[")) JSONArray(text) else JSONArray().put(JSONObject(text)); if (a.length() != Peak.entries.size) return emptyList()
        return Peak.entries.mapIndexedNotNull { i, p -> runCatching { val h = a.getJSONObject(i).getJSONObject("hourly"); val time = h.getJSONArray("time"); val t = h.getJSONArray("temperature_2m"); val rh = h.getJSONArray("relative_humidity_2m"); val wet = h.getJSONArray("precipitation_probability"); val cm = h.optJSONArray("snowfall")
            var snow = 0; var ice = 0; var at: Instant? = null; var low = 99.0
            for (k in 0 until time.length()) { val when0 = LocalDateTime.parse(time.getString(k)).toInstant(ZoneOffset.UTC); if (when0.isBefore(now.minusSeconds(3600)) || when0.isAfter(now.plusSeconds(24 * 3600))) continue; val c = t.optDouble(k); if (!c.isFinite()) continue; low = minOf(low, c); val r = rh.optInt(k, 85); val w = wet.optInt(k, -1).takeIf { it >= 0 } ?: continue
                val s = SnowChance.of(c, r, w, cm?.optDouble(k)?.takeIf { it.isFinite() }) ?: 0; val e = maxOf(s, SnowChance.ice(c, r, w) ?: 0); if (s > snow || snow == 0 && e > ice) at = when0; snow = maxOf(snow, s); ice = maxOf(ice, e) }
            if (low > 90) null else PeakSnow(p, snow, ice, at, low) }.getOrNull() } }

    private val lock = Mutex(); private var kept: Pair<Long, String>? = null
    /** Read again every half hour; empty when it cannot be reached. */
    suspend fun read(now: Instant = Instant.now()): List<PeakSnow> = lock.withLock { withContext(Dispatchers.IO) { val old = kept?.takeIf { now.toEpochMilli() - it.first in 0..1_800_000L }?.second
        val text = old ?: try { val h = URL(url()).openConnection() as HttpsURLConnection; h.connectTimeout = 8000; h.readTimeout = 10_000; try { if (h.responseCode == 200) h.inputStream.bufferedReader().use { it.readText() } else null } finally { h.disconnect() } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }?.also { kept = now.toEpochMilli() to it }
        text?.let { runCatching { parse(it, now) }.getOrNull() }.orEmpty() } }
}
