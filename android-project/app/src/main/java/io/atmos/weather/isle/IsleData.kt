package io.atmos.weather.isle

import android.content.Context
import io.atmos.weather.comfort.RainGauges
import io.atmos.weather.data.remote.CwaSurfaceObservations
import io.atmos.weather.earthquake.CwaEarthquakeRepository
import io.atmos.weather.earthquake.ExpTechPublicEarthquakeReports
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

/** Everything the island shows was measured: the Weather Administration's stations and gauges, and a year of earthquakes. */
internal object IsleData {
    private var stations: CwaSurfaceObservations? = null
    private suspend fun <T> calmly(f: suspend () -> T): T? = try { f() } catch (c: CancellationException) { throw c } catch (_: Exception) { null }

    /** Null: neither stations nor gauges could be reached. */
    suspend fun measured(c: Context, now: Instant = Instant.now()): Measured? = coroutineScope { val from = stations ?: CwaSurfaceObservations(c.applicationContext).also { stations = it }
        val s = async { calmly { from.all(now) }.orEmpty() }; val g = async { calmly { RainGauges.readAll(23.7, 120.95, now).second }.orEmpty().filter { now.epochSecond - it.at.epochSecond in -120L..3600L } }
        val a = s.await(); val b = g.await(); if (a.isEmpty() && b.isEmpty()) null else Measured(a.map { Spot(it.name, it.lat, it.lon, it.altitude, it.temperature, it.windMs, it.direction) }, a.maxOfOrNull { it.at.epochSecond } ?: 0L, b.map { Wet(it.name, it.lat, it.lon, it.pastHourMm) }, b.maxOfOrNull { it.at.epochSecond } ?: 0L) }

    @Volatile private var under: Underground? = null
    /** The plates and faults, read once. Not on the main thread. */ fun ground(c: Context): Underground = under ?: Underground(c.assets.open("isle/deep.txt").bufferedReader().use { it.readText() }).also { under = it }

    private const val YEAR = 365L * 86_400L
    private fun file(c: Context) = File(c.cacheDir, "isle_quakes.json")
    /** Magnitude 4 and more round Taiwan within the last year (USGS), read again twice a day; without a network what came with the app. */
    suspend fun year(c: Context, now: Instant = Instant.now()): List<Quake> = withContext(Dispatchers.IO) { val f = file(c); val since = now.epochSecond - YEAR
        val text = f.takeIf { it.isFile && System.currentTimeMillis() - it.lastModified() in 0..43_200_000L }?.readText() ?: runCatching { val u = URL("https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson&minlatitude=20.5&maxlatitude=26.5&minlongitude=118.5&maxlongitude=124.5&minmagnitude=4&orderby=time&limit=600&starttime=${Instant.ofEpochSecond(since)}"); val h = (u.openConnection() as HttpsURLConnection).apply { connectTimeout = 8000; readTimeout = 12_000; setRequestProperty("User-Agent", "thinn-khi") }; try { check(h.responseCode == 200); h.inputStream.bufferedReader().use { it.readText() } } finally { h.disconnect() } }.getOrNull()?.takeIf { parse(it).isNotEmpty() }?.also { t -> runCatching { f.writeText(t) } } ?: f.takeIf { it.isFile }?.let { runCatching { it.readText() }.getOrNull() }
        (text?.let(::parse)?.takeIf { it.isNotEmpty() } ?: packed(c)).filter { it.at >= since }.sortedBy { it.at } }
    fun parse(text: String): List<Quake> = runCatching { val a = JSONObject(text).getJSONArray("features"); (0 until a.length()).mapNotNull { i -> val o = a.getJSONObject(i); val p = o.getJSONObject("properties"); val g = o.getJSONObject("geometry").getJSONArray("coordinates"); val m = p.optDouble("mag"); val d = g.optDouble(2); if (!m.isFinite() || !d.isFinite()) null else Quake(g.getDouble(1), g.getDouble(0), d.coerceIn(0.0, 700.0), m, p.getLong("time") / 1000) } }.getOrDefault(emptyList())
    fun packed(c: Context): List<Quake> = c.assets.open("isle/quakes.txt").bufferedReader().useLines { l -> l.filter { it.isNotBlank() }.map { r -> r.split(' ').let { Quake(it[1].toDouble(), it[0].toDouble(), it[2].toDouble(), it[3].toDouble(), it[4].toLong()) } }.toList() }

    /** The last earthquake reported in Taiwan that began within the picture. */
    suspend fun latest(c: Context): Quake? = withContext(Dispatchers.IO) { val r = calmly { CwaEarthquakeRepository.latest(c) }.orEmpty().ifEmpty { calmly { ExpTechPublicEarthquakeReports.latest() }.orEmpty() }; r.sortedByDescending { it.origin }.firstNotNullOfOrNull { q -> val la = q.latitude; val lo = q.longitude; if (la == null || lo == null || la !in 21.4..25.9 || lo !in 119.0..123.0) null else Quake(la, lo, q.depthKm ?: 10.0, q.magnitude, q.origin.epochSecond, q.shortLocation) } }
}
