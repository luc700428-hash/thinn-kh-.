package io.atmos.weather.earthquake

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 日本氣象廳 earthquake information (震源・震度情報) for people in Japan, relayed by the public Wolfx
 * list (jma_eqlist): place, time, magnitude, depth and the maximum 震度. Shown in 地震報告 when the
 * phone is in Japan, alongside the JMA early warnings the monitor already receives.
 */
object JmaEarthquakeReports {
    private const val URL_LIST = "https://api.wolfx.jp/jma_eqlist.json"
    const val OFFICIAL = "https://www.jma.go.jp/bosai/map.html#contents=earthquake_map"
    private val tokyo = ZoneId.of("Asia/Tokyo")

    suspend fun latest(limit: Int = 30): List<EarthquakeReport> = withContext(Dispatchers.IO) {
        try {
            val c = URL(URL_LIST).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 10000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "thinn-khi Android earthquake reports")
            val body = try {
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                c.inputStream.bufferedReader().use { it.readText() }
            } finally { c.disconnect() }
            parse(body, limit)
        } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
    }

    /** {"No1": {...}, "No2": {...}}; unreadable entries are skipped. */
    internal fun parse(raw: String, limit: Int = 30): List<EarthquakeReport> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val keys = root.keys().asSequence().filter { it.startsWith("No") }.sortedBy { it.removePrefix("No").toIntOrNull() ?: 9999 }.toList()
        return keys.mapNotNull { k ->
            val o = root.optJSONObject(k) ?: return@mapNotNull null
            val time = o.optString("time").ifBlank { o.optString("Time") }
            val origin = runCatching { LocalDateTime.parse(time.replace('-', '/'), DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm[:ss]")).atZone(tokyo).toInstant() }
                .getOrNull() ?: return@mapNotNull null
            val mag = o.optString("magnitude").toDoubleOrNull() ?: return@mapNotNull null
            val place = o.optString("location").ifBlank { o.optString("Hypocenter") }.ifBlank { return@mapNotNull null }
            val shindo = o.optString("shindo").ifBlank { o.optString("MaxIntensity") }.takeIf { it.isNotBlank() && it != "-" }
            val depth = o.optString("depth").filter { it.isDigit() || it == '.' }.toDoubleOrNull()
            EarthquakeReport(
                id = "jma-" + o.optString("EventID").ifBlank { k + time },
                origin = origin, location = place, magnitude = mag, depthKm = depth,
                latitude = o.optString("latitude").toDoubleOrNull(), longitude = o.optString("longitude").toDoubleOrNull(),
                maxIntensity = shindo?.let { AbroadEew.cwaGrade(it) },
                reportText = o.optString("info").ifBlank { "日本氣象廳 震源・震度情報" },
                officialUrl = OFFICIAL, category = "日本氣象廳",
            )
        }.take(limit)
    }
}
