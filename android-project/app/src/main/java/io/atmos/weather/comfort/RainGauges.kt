package io.atmos.weather.comfort

import io.atmos.weather.data.remote.CwaFile
import io.atmos.weather.data.remote.CwaParts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import javax.net.ssl.HttpsURLConnection
import kotlin.math.*

/**
 * r120: is it raining here right now, measured on the ground.
 *
 * The 15-minute rain forecast is a model; when a shower arrives earlier than the model said, the
 * app kept counting down 「1 分鐘後開始下雨」 while it was already pouring. CWA's automatic rain
 * gauges (O-A0002-001, every 10 minutes, about 1,300 of them across Taiwan) say what actually
 * fell in the last ten minutes. A gauge that measured rain close by makes the app say it is
 * raining now, everywhere: the 即時降雨 card, the home page line, the sky and the widgets.
 *
 * Gauges only prove rain, never its absence: a tipping bucket needs 0.5 mm, so drizzle reads 0.
 * A dry gauge therefore never cancels rain the forecast expects.
 */
object RainGauges {
    data class Gauge(val id: String, val name: String, val lat: Double, val lon: Double, val at: Instant, val past10MinMm: Double,
                     /** 26.1.006: what fell in the last hour; light rain needs that long to tip a gauge. */ val pastHourMm: Double = past10MinMm)

    data class Observed(val raining: Boolean, val mmPerHour: Double, val station: String, val distanceKm: Double, val at: Instant)

    /**
     * r121: a band of rain the gauges watched move toward this place, and when it gets here.
     * [fromDeg] is where it comes from (0 = north, 90 = east), like a wind direction.
     */
    data class Approach(val minutes: Int, val mmPerHour: Double, val speedKmh: Double, val fromDeg: Int,
                        /** r121: 1 for 第一波, 2 for 第二波…, when several bands are on their way. */
                        val wave: Int = 1,
                        /** Minutes until this band has passed, when the gauges show its back edge. */
                        val untilMinutes: Int? = null)

    /** What the gauges say for one place: raining here now, and/or rain on its way (each band, soonest first). */
    data class Reading(val observed: Observed?, val waves: List<Approach>) {
        val approach: Approach? get() = waves.firstOrNull()
    }

    /** The gauges that measured rain at one ten-minute reading (kept to see where the rain moves). */
    data class Field(val at: Instant, val wet: List<Wet>)
    data class Wet(val lat: Double, val lon: Double, val mm: Double)

    /** One tip of a CWA gauge. */
    const val TIP_MM = 0.5
    /** The nearest gauge counts within this distance; showers are small. */
    const val NEAR_KM = 6.0
    /** Older readings say nothing about now. */
    const val FRESH_SECONDS = 25 * 60L

    const val SOURCE_URL = "https://opendata.cwa.gov.tw/fileapi/v1/opendataapi/O-A0002-001?Authorization=rdec-key-123-45678-011121314&format=JSON"
    /** CWA answers the file API with a 302 to its public S3 copy; follow only that host. */
    const val MIRROR_HOST = "cwaopendata.s3.ap-northeast-1.amazonaws.com"
    private const val LIMIT = 6_000_000

    /** Taiwan, Penghu, Kinmen and Matsu: where CWA gauges exist. */
    fun covers(lat: Double, lon: Double) = lat in 21.7..26.5 && lon in 118.0..122.2

    fun parse(raw: String): List<Gauge> {
        require(raw.length <= LIMIT)
        val root = JSONObject(raw)
        val data = root.optJSONObject("cwaopendata")?.let { it.optJSONObject("dataset") ?: it.optJSONObject("Dataset") }
            ?: root.optJSONObject("records") ?: return emptyList()
        val stations = data.optJSONArray("Station") ?: return emptyList()
        fun number(v: Any?): Double? = v?.toString()?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }
        return (0 until minOf(stations.length(), 4000)).mapNotNull { i ->
            val s = stations.optJSONObject(i) ?: return@mapNotNull null
            val geo = s.optJSONObject("GeoInfo") ?: return@mapNotNull null
            val coordinates = geo.optJSONArray("Coordinates") ?: return@mapNotNull null
            val point = (0 until coordinates.length()).mapNotNull { coordinates.optJSONObject(it) }
                .firstOrNull { it.optString("CoordinateName").equals("WGS84", true) } ?: return@mapNotNull null
            val lat = number(point.opt("StationLatitude"))?.takeIf { it in 20.0..27.0 } ?: return@mapNotNull null
            val lon = number(point.opt("StationLongitude"))?.takeIf { it in 117.0..123.0 } ?: return@mapNotNull null
            val at = runCatching { OffsetDateTime.parse(s.optJSONObject("ObsTime")?.optString("DateTime")).toInstant() }.getOrNull()
                ?: return@mapNotNull null
            val rain = s.optJSONObject("RainfallElement") ?: return@mapNotNull null
            // "Past10Min": {"Precipitation": 1.5}; the key's spelling is matched loosely.
            val key = rain.keys().asSequence().firstOrNull { it.lowercase().replace("_", "") == "past10min" } ?: return@mapNotNull null
            val raw10 = rain.optJSONObject(key)?.opt("Precipitation") ?: rain.opt(key)
            val mm = number(raw10) ?: return@mapNotNull null
            // CWA writes -998 for "no rain in this period"; other negatives are missing readings.
            val past10 = when { mm >= 0 && mm <= 200 -> mm; mm == -998.0 -> 0.0; else -> return@mapNotNull null }
            val hourKey = rain.keys().asSequence().firstOrNull { it.lowercase().replace("_", "") in setOf("past1hr", "past1hour") }
            val hour = hourKey?.let { number(rain.optJSONObject(it)?.opt("Precipitation") ?: rain.opt(it)) }?.takeIf { it in 0.0..600.0 } ?: past10
            Gauge(s.optString("StationId").take(30), s.optString("StationName").take(40), lat, lon, at, past10, maxOf(hour, past10))
        }
    }

    /**
     * What the gauges around ([lat], [lon]) say about now. Raining when the nearest fresh gauge
     * within [NEAR_KM] measured at least one tip in the last ten minutes, or when at least two of
     * the fresh gauges within that distance did. Null when no fresh gauge is near enough to tell.
     */
    fun observe(gauges: List<Gauge>, lat: Double, lon: Double, now: Instant): Observed? {
        if (!lat.isFinite() || !lon.isFinite()) return null
        val near = gauges.mapNotNull { g ->
            val age = now.epochSecond - g.at.epochSecond
            val d = distanceKm(lat, lon, g.lat, g.lon)
            if (age !in -120L..FRESH_SECONDS || d > NEAR_KM) null else g to d
        }.sortedBy { it.second }
        val (nearest, nearestKm) = near.firstOrNull() ?: return null
        val wet = near.filter { it.first.past10MinMm >= TIP_MM }
        val raining = nearest.past10MinMm >= TIP_MM || wet.size >= 2
        val (gauge, km) = if (raining) (if (nearest.past10MinMm >= TIP_MM) nearest to nearestKm else wet.first()) else nearest to nearestKm
        return Observed(raining, if (raining) gauge.past10MinMm * 6 else 0.0, gauge.name, km, gauge.at)
    }

    /** The gauge next door, and the one that has to agree with it. */
    private const val DOOR_KM = 3.0
    private const val AGREE_KM = 5.0
    /**
     * 26.1.015: the nearest gauge and another one close by both measured rain in the same ten minutes. One
     * wet gauge says little about the next village (right in 37 % of the cases); two that agree say more.
     */
    fun agree(gauges: List<Gauge>, lat: Double, lon: Double, now: Instant): Boolean {
        val near = gauges.filter { now.epochSecond - it.at.epochSecond in -120L..FRESH_SECONDS }.map { it to distanceKm(lat, lon, it.lat, it.lon) }.filter { it.second <= AGREE_KM }.sortedBy { it.second }
        return near.size >= 2 && near[0].second <= DOOR_KM && near[0].first.past10MinMm >= TIP_MM && near.drop(1).any { it.first.past10MinMm >= TIP_MM }
    }

    fun distanceKm(lat: Double, lon: Double, y: Double, x: Double): Double {
        val a = sin(Math.toRadians(y - lat) / 2).pow(2) + cos(Math.toRadians(lat)) * cos(Math.toRadians(y)) * sin(Math.toRadians(x - lon) / 2).pow(2)
        return 12742 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    // ---- r121: following the rain ----

    /** Two readings this far apart show how the rain moves; closer is noise, further is a new storm. */
    private const val MIN_GAP_S = 8 * 60L
    private const val MAX_GAP_S = 40 * 60L
    /** Only gauges this close matter for rain arriving within the next two hours. */
    private const val WATCH_KM = 80.0
    private const val MATCH_KM = 4.5

    private data class P(val x: Double, val y: Double, val mm: Double)
    private fun project(lat: Double, lon: Double, lat0: Double, lon0: Double) =
        doubleArrayOf((lon - lon0) * 111.32 * cos(Math.toRadians(lat0)), (lat - lat0) * 110.57)

    /** The reading time of a whole file: the newest gauge time in it. */
    fun fieldOf(gauges: List<Gauge>): Field? {
        val at = gauges.maxOfOrNull { it.at } ?: return null
        val fresh = gauges.filter { at.epochSecond - it.at.epochSecond <= 15 * 60 }
        return Field(at, fresh.filter { it.past10MinMm >= TIP_MM }.map { Wet(it.lat, it.lon, it.past10MinMm) })
    }

    /**
     * How the rain moved between [before] and the gauges [now]: the shift, in km/h east and north,
     * that best lays the earlier rain over where it is raining now without laying it over gauges
     * that stayed dry. Null when there is too little rain to tell or it is not really moving.
     */
    fun motion(before: Field, now: List<Gauge>, nowAt: Instant, lat0: Double, lon0: Double): DoubleArray? {
        val gap = nowAt.epochSecond - before.at.epochSecond
        if (gap !in MIN_GAP_S..MAX_GAP_S) return null
        val hours = gap / 3600.0
        fun near(lat: Double, lon: Double) = distanceKm(lat0, lon0, lat, lon) <= WATCH_KM + 60
        val prev = before.wet.filter { near(it.lat, it.lon) }.map { val q = project(it.lat, it.lon, lat0, lon0); P(q[0], q[1], it.mm) }
        val fresh = now.filter { nowAt.epochSecond - it.at.epochSecond <= 15 * 60 && near(it.lat, it.lon) }
        if (prev.size < 3) return null
        val cell = MATCH_KM
        val wetGrid = HashMap<Long, MutableList<P>>(); val dryGrid = HashMap<Long, MutableList<P>>()
        fun key(x: Double, y: Double) = (floor(x / cell).toLong() shl 32) xor (floor(y / cell).toLong() and 0xffffffffL)
        for (g in fresh) {
            val q = project(g.lat, g.lon, lat0, lon0); val p = P(q[0], q[1], g.past10MinMm)
            (if (g.past10MinMm >= TIP_MM) wetGrid else dryGrid).getOrPut(key(p.x, p.y)) { mutableListOf() } += p
        }
        if (wetGrid.values.sumOf { it.size } < 3) return null
        /** Distance to the nearest gauge in [grid] within [r] km, or -1 when there is none. */
        fun nearest(grid: Map<Long, List<P>>, x: Double, y: Double, r: Double): Double {
            val cx = floor(x / cell).toLong(); val cy = floor(y / cell).toLong()
            var d = Double.MAX_VALUE
            for (dx in -1L..1L) for (dy in -1L..1L) {
                val list = grid[((cx + dx) shl 32) xor ((cy + dy) and 0xffffffffL)] ?: continue
                for (it in list) d = minOf(d, hypot(it.x - x, it.y - y))
            }
            return if (d <= r) d else -1.0
        }
        var best: DoubleArray? = null; var bestScore = Int.MIN_VALUE; var bestHits = 0; var bestSpeed = Double.MAX_VALUE
        var bestFit = Double.MAX_VALUE
        var vx = -100.0
        while (vx <= 100.0) {
            var vy = -100.0
            while (vy <= 100.0) {
                val speed = hypot(vx, vy)
                if (speed <= 100.0) {
                    var hit = 0; var miss = 0; var fit = 0.0
                    for (p in prev) {
                        val x = p.x + vx * hours; val y = p.y + vy * hours
                        val d = nearest(wetGrid, x, y, MATCH_KM)
                        if (d >= 0) { hit++; fit += d } else if (nearest(dryGrid, x, y, 3.0) >= 0) miss++
                    }
                    val score = hit * 2 - miss
                    // Equal scores: the shift that lays the rain most exactly where it is now.
                    val tidier = hit > 0 && fit / hit < bestFit - 1e-6 || abs(fit / max(hit, 1) - bestFit) <= 1e-6 && speed < bestSpeed
                    if (score > bestScore || score == bestScore && tidier) {
                        best = doubleArrayOf(vx, vy); bestScore = score; bestHits = hit; bestSpeed = speed; bestFit = fit / max(hit, 1)
                    }
                }
                vy += 5.0
            }
            vx += 5.0
        }
        // Enough of the earlier rain must be found again, and it must really move.
        if (best == null || bestHits < 3 || bestHits < prev.size * .35 || bestSpeed < 8.0) return null
        return best
    }

    /** A dry stretch this long between two lots of rain on the way makes them two bands. */
    private const val WAVE_GAP_MIN = 15

    /**
     * Rain on its way to ([lat], [lon]): the gauges raining now, moved along [velocity] (km/h east,
     * north), that pass over this place, grouped into bands (第一波、第二波…) wherever there is a
     * dry stretch of at least [WAVE_GAP_MIN] minutes between them. A band needs at least two
     * gauges, so one wet gauge is not a band. Soonest first, within two hours.
     */
    fun approach(now: List<Gauge>, nowAt: Instant, velocity: DoubleArray, lat: Double, lon: Double): List<Approach> {
        val speed = hypot(velocity[0], velocity[1]); if (speed < 8.0) return emptyList()
        val ux = velocity[0] / speed; val uy = velocity[1] / speed
        val coming = now.filter { nowAt.epochSecond - it.at.epochSecond <= 15 * 60 && it.past10MinMm >= TIP_MM }.mapNotNull { g ->
            val q = project(g.lat, g.lon, lat, lon)
            if (hypot(q[0], q[1]) > WATCH_KM) return@mapNotNull null
            // From the gauge to here: how far along the rain's path, and how far to the side.
            val dx = -q[0]; val dy = -q[1]
            val along = dx * ux + dy * uy; val side = abs(dx * uy - dy * ux)
            if (along <= 2.0 || side > 5.0 + .08 * along) null else (along / speed * 60).roundToInt() to g.past10MinMm
        }.sortedBy { it.first }.filter { it.first <= 120 }
        if (coming.isEmpty()) return emptyList()
        val groups = mutableListOf(mutableListOf(coming.first()))
        for (c in coming.drop(1)) {
            if (c.first - groups.last().last().first >= WAVE_GAP_MIN) groups += mutableListOf(c) else groups.last() += c
        }
        val from = ((Math.toDegrees(atan2(-ux, -uy)) + 360) % 360).roundToInt()
        return groups.filter { it.size >= 2 }.mapIndexed { i, g ->
            // A gauge's ten minutes of rain pass over in about ten minutes.
            Approach(g.first().first, g.maxOf { it.second } * 6, speed, from, wave = i + 1, untilMinutes = g.last().first + 10)
        }
    }

    private val lock = Mutex()
    private var cached: List<Gauge> = emptyList()
    private var fetchedAt = 0L
    private var attemptedAt = 0L
    private var fields: List<Field> = emptyList()
    /** Where the last few readings are kept between runs (set by the app and the notification worker). */
    @Volatile private var store: java.io.File? = null
    fun attach(context: android.content.Context) { if (store == null) { store = java.io.File(context.applicationContext.filesDir, "rain_gauge_fields.json"); parts = CwaParts(CwaFile(SOURCE_URL, LIMIT), java.io.File(context.applicationContext.cacheDir, "rain_gauge_places.txt")) } }
    @Volatile private var parts: CwaParts? = null

    /**
     * Whether the gauges next door (up to three within [NEAR_KM]) are all dry, read one by one: 7 KB each, where
     * the file of all 1335 is 1.8 MB. Null when that cannot be told.
     */
    suspend fun nextDoorDry(lat: Double, lon: Double, now: Instant = Instant.now()): Boolean? = withContext(Dispatchers.IO) { lock.withLock {
        val all = parts?.takeIf { it.ready(now.toEpochMilli()) } ?: return@withLock null
        val near = all.places.map { it to distanceKm(lat, lon, it.lat, it.lon) }.filter { it.second <= NEAR_KM }.sortedBy { it.second }.take(3); if (near.isEmpty()) return@withLock null
        near.all { (p, _) -> val g = runCatching { all.read(p)?.let { parse(it).firstOrNull() } }.getOrNull()?.takeIf { now.epochSecond - it.at.epochSecond in -120L..FRESH_SECONDS } ?: return@withLock null; g.past10MinMm < TIP_MM && g.pastHourMm < TIP_MM }
    } }

    private fun loadFields(): List<Field> = runCatching {
        val f = store?.takeIf { it.isFile && it.length() < 2_000_000 } ?: return emptyList()
        val a = org.json.JSONArray(f.readText())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i); val w = o.getJSONArray("w")
            Field(Instant.ofEpochSecond(o.getLong("t")), (0 until w.length()).map { j -> val r = w.getJSONArray(j); Wet(r.getDouble(0), r.getDouble(1), r.getDouble(2)) })
        }
    }.getOrDefault(emptyList())
    private fun saveFields(list: List<Field>) = runCatching {
        val f = store ?: return@runCatching
        val a = org.json.JSONArray()
        list.forEach { field ->
            val w = org.json.JSONArray()
            field.wet.forEach { w.put(org.json.JSONArray().put(it.lat).put(it.lon).put(it.mm)) }
            a.put(org.json.JSONObject().put("t", field.at.epochSecond).put("w", w))
        }
        val tmp = java.io.File(f.parentFile, f.name + ".part"); tmp.writeText(a.toString()); tmp.renameTo(f)
    }

    /**
     * Rain was measured within [WATCH_KM] of here in the last hour: worth reading the gauges again
     * even when the forecast is dry (the file is a few megabytes, so dry days skip it).
     */
    suspend fun recentlyWetNear(lat: Double, lon: Double, now: Instant = Instant.now()): Boolean = withContext(Dispatchers.IO) {
        val list = lock.withLock { if (fields.isEmpty()) fields = loadFields(); fields }
        list.any { f -> now.epochSecond - f.at.epochSecond <= 3600 && f.wet.any { distanceKm(lat, lon, it.lat, it.lon) <= WATCH_KM } }
    }

    /** The gauges near here, downloaded at most every five minutes (the data changes every ten). */
    suspend fun near(lat: Double, lon: Double, now: Instant = Instant.now()): Observed? = read(lat, lon, now).observed

    /**
     * Raining here now, and rain on its way. Each new file is remembered as a [Field] (only the
     * gauges that measured rain, for the last 45 minutes), so the next file shows where it moved.
     */
    suspend fun read(lat: Double, lon: Double, now: Instant = Instant.now()): Reading = readAll(lat, lon, now).first
    /** 26.1.006: the same, with every gauge of the reading (for [io.atmos.weather.comfort.rain.RainNowcast]). */
    suspend fun readAll(lat: Double, lon: Double, now: Instant = Instant.now()): Pair<Reading, List<Gauge>> = withContext(Dispatchers.IO) {
        if (!covers(lat, lon)) return@withContext Reading(null, emptyList()) to emptyList()
        // The file is a few megabytes of JSON: read and parse it off the main thread.
        val (all, history) = lock.withLock {
            val t = System.currentTimeMillis()
            if (fields.isEmpty()) fields = loadFields()
            if (t - fetchedAt >= 3 * 60_000L && t - attemptedAt >= 60_000L) {
                attemptedAt = t
                download()?.let { raw -> if (raw == SAME) { fetchedAt = t; null } else raw }?.let { raw -> runCatching { parse(raw) }.getOrNull()?.takeIf { it.isNotEmpty() }?.also { l -> parts?.note(raw.toByteArray(), l.map { CwaParts.Place(it.id, it.lat, it.lon, 0.0, 0) }, t) } }
                    ?.let { list ->
                        cached = list; fetchedAt = t
                        fieldOf(list)?.let { field ->
                            if (fields.none { it.at == field.at }) {
                                fields = (fields + field).filter { field.at.epochSecond - it.at.epochSecond <= 45 * 60 }.sortedBy { it.at }
                                saveFields(fields)
                            }
                        }
                    }
            }
            cached to fields
        }
        val observed = observe(all, lat, lon, now)
        val nowAt = all.maxOfOrNull { it.at }
        val waves = if (nowAt == null || now.epochSecond - nowAt.epochSecond > FRESH_SECONDS) emptyList() else {
            // The earlier reading closest to 15 minutes before this one.
            val before = history.filter { nowAt.epochSecond - it.at.epochSecond in MIN_GAP_S..MAX_GAP_S }
                .minByOrNull { abs(nowAt.epochSecond - it.at.epochSecond - 15 * 60) }
            val late = ((now.epochSecond - nowAt.epochSecond) / 60).toInt()
            before?.let { motion(it, all, nowAt, lat, lon) }?.let { v -> approach(all, nowAt, v, lat, lon) }.orEmpty()
                // Minutes from now, not from the reading; while it rains here, the band overhead is
                // not "coming", so the next ones are numbered from 第一波 again.
                .map { a -> a.copy(minutes = (a.minutes - late).coerceAtLeast(0), untilMinutes = a.untilMinutes?.minus(late)) }
                .filter { observed?.raining != true || it.minutes >= WAVE_GAP_MIN }
                .mapIndexed { i, a -> a.copy(wave = i + 1) }
        }
        Reading(observed, waves) to all
    }

    private const val SAME = "same"
    private var tag: String? = null
    private suspend fun download(): String? = withContext(Dispatchers.IO) {
        try {
            var url = URL(SOURCE_URL)
            repeat(2) {
                val c = url.openConnection() as HttpsURLConnection
                c.connectTimeout = 6000; c.readTimeout = 10000; c.instanceFollowRedirects = false
                c.setRequestProperty("Accept", "application/json")
                if (url.host == MIRROR_HOST && cached.isNotEmpty()) tag?.let { c.setRequestProperty("If-None-Match", it) }
                try {
                    val code = c.responseCode
                    // Nothing new since the last time: 0.3 KB instead of 1.7 MB.
                    if (code == 304) return@withContext SAME
                    if (code in 301..308) {
                        val next = URL(url, c.getHeaderField("Location") ?: return@withContext null)
                        if (next.protocol != "https" || next.host != MIRROR_HOST) return@withContext null
                        url = next; return@repeat
                    }
                    if (code != 200 || c.contentLengthLong > LIMIT) return@withContext null
                    val newTag = c.getHeaderField("ETag")
                    return@withContext c.inputStream.use { input ->
                        val out = ByteArrayOutputStream(); val b = ByteArray(8192)
                        while (true) { val n = input.read(b); if (n < 0) break; if (out.size() + n > LIMIT) return@use null; out.write(b, 0, n) }
                        out.toString("UTF-8").also { tag = newTag }
                    }
                } finally { c.disconnect() }
            }
            null
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
    }
}
