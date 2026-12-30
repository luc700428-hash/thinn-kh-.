package io.atmos.weather.earthquake

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * How hard the ground shakes at a place, from the size, depth and distance of an earthquake.
 *
 * Fitted to the official intensities of 363 earthquakes (1996–2026, M 2.9–7.3) at 166 stations of the Central Weather
 * Administration: 43,336 readings, those of stations that felt nothing included. Every station has its own ground, so a
 * soft plain shakes harder than rock at the same distance. A county counts, as in an official report, by its strongest
 * station. What earlier earthquakes of the same area did at a station counts too: a shallow one off Hualien shakes the basin
 * of Taipei more than its distance tells. Tried on earthquakes it had not seen (six rounds, 4,726 counties): the grade is
 * right for 60 in 100 and within one for 97, and once the nearest stations have told for 98; the old formula, without the
 * ground, for 47 and 96. Where in doubt it leans to the higher grade.
 * It is a calculation and is always called one; official values and what stations measure come first.
 * Rebuild and test: tools/seismic/README.md.
 */
internal object ShakingModel {
    /** What the fitted earthquakes cover; beyond it nothing is calculated. */
    private const val SPREAD = .5
    private const val LEAN = .6
    private class Site(val lat: Double, val lon: Double, val county: String, val soft: Double)
    private val names = listOf("南投縣", "嘉義市", "嘉義縣", "基隆市", "宜蘭縣", "屏東縣", "彰化縣", "新北市", "新竹市", "新竹縣", "桃園市", "澎湖縣", "臺中市", "臺北市", "臺南市", "臺東縣", "花蓮縣", "苗栗縣", "連江縣", "金門縣", "雲林縣", "高雄市")
    private val sites: List<Site> by lazy { SITES.split(';').filter { it.isNotEmpty() }.map { val p = it.split(' '); Site(p[0].toDouble(), p[1].toDouble(), names[p[2].toInt()], p[3].toDouble()) } }
    val counties: Set<String> get() = names.toSet()

    /** What every station felt in earlier earthquakes beyond what size, distance and ground tell, in fortieths of a grade; −128: not known. */
    private class Past(val lat: DoubleArray, val lon: DoubleArray, val depth: DoubleArray, val size: DoubleArray, val over: ByteArray)
    private val past: Past? by lazy { runCatching { ShakingModel::class.java.getResourceAsStream("/seismic/past.bin")!!.use { java.io.DataInputStream(it.buffered()).readBytes() }.let { raw ->
        val b = java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN); val n = b.short.toInt(); val m = b.short.toInt(); check(m == sites.size); val a = Array(4) { DoubleArray(n) }
        for (i in 0 until n) { a[0][i] = b.short / 100.0; a[1][i] = 120 + b.short / 100.0; a[2][i] = b.short / 10.0; a[3][i] = (b.get().toInt() and 255) / 10.0 }
        Past(a[0], a[1], a[2], a[3], ByteArray(n * m).also { b.get(it) }) } }.getOrNull() }
    /** The past is part of the app; the tests make sure that it can be read. */
    val knowsThePast: Boolean get() = past != null

    class Quake private constructor(val magnitude: Double, val depth: Double, val lat: Double, val lon: Double) {
        /** The ground of every station for an earthquake from here: its own softness and what earlier ones from this area did there. */
        internal val ground: DoubleArray by lazy { val n = sites.size; val p = past; if (p == null) DoubleArray(n) { sites[it].soft } else {
            val sum = DoubleArray(n); val all = DoubleArray(n) { 1.0 }
            for (i in p.lat.indices) { val far = hypot((lat - p.lat[i]) * 111, (lon - p.lon[i]) * 101) / 40; val w = exp(-far * far - ((depth - p.depth[i]) / 15).pow(2) - ((magnitude - p.size[i]) / 1.5).pow(2)); if (w < 1e-4) continue
                for (k in 0 until n) { val v = p.over[i * n + k].toInt(); if (v != -128) { sum[k] += w * v / 40.0; all[k] += w } } }
            DoubleArray(n) { sites[it].soft + sum[it] / all[it] } } }
        companion object {
            /** Null when anything that is needed is missing or outside what the model was made from. */
            fun of(magnitude: Double?, depthKm: Double?, latitude: Double?, longitude: Double?): Quake? {
                if (magnitude == null || depthKm == null || latitude == null || longitude == null) return null
                if (!magnitude.isFinite() || !depthKm.isFinite() || !latitude.isFinite() || !longitude.isFinite()) return null
                if (magnitude !in 2.5..9.0 || depthKm !in 0.0..320.0 || latitude !in 19.0..27.0 || longitude !in 117.5..126.0) return null
                return Quake(magnitude.coerceAtMost(8.0), depthKm, latitude, longitude)
            }
        }
    }

    /** On rock-to-average ground [km] from the epicentre, as a number: 3.5 is where grade 4 begins. */
    fun ground(q: Quake, km: Double): Double {
        val m = q.magnitude; val r = sqrt(km * km + q.depth * q.depth + (8 * 10.0.pow(.3 * (m - 6))).pow(2)); val far = log10(r.coerceAtLeast(1.0) / 60)
        return 2.2053 + 1.4814 * (m - 5.5) - 3.2497 * far + 0.5685 * (m - 5.5) * far - 0.3611 * (r - 60) / 100 + 0.2662 * (q.depth.coerceAtMost(120.0) - 20) / 50
    }

    /** How much softer than average the ground is at a place, from the stations around it. */
    fun soft(q: Quake, lat: Double, lon: Double): Double {
        var sum = 0.0; var weight = .35
        for ((k, s) in sites.withIndex()) { val d = SeismicWavePhysics.epicentralKm(lat, lon, s.lat, s.lon); if (d > 45) continue; val w = exp(-(d / 11).pow(2)); sum += w * q.ground[k]; weight += w }
        return sum / weight
    }

    fun at(q: Quake, lat: Double, lon: Double, more: Double = 0.0): Double = ground(q, SeismicWavePhysics.epicentralKm(q.lat, q.lon, lat, lon)) + soft(q, lat, lon) + more

    /** The strongest station of every county. [more]: how much stronger (or weaker) than usual this earthquake has proved to be. */
    fun counties(q: Quake, more: Double = 0.0): Map<String, Double> = sites.indices.groupBy { sites[it].county }.mapValues { (_, all) ->
        val mean = all.map { ground(q, SeismicWavePhysics.epicentralKm(q.lat, q.lon, sites[it].lat, sites[it].lon)) + q.ground[it] + more }
        var low = mean.max() - 1.0; var high = mean.max() + 3.0
        repeat(24) { val mid = (low + high) / 2; if (mean.fold(1.0) { p, m -> p * normal((mid - m) / SPREAD) } < LEAN) low = mid else high = mid }
        (low + high) / 2
    }

    /** The official grade of a number; the steps of the Central Weather Administration. */
    fun grade(value: Double): String = when { value < .5 -> "0"; value < 1.5 -> "1"; value < 2.5 -> "2"; value < 3.5 -> "3"; value < 4.5 -> "4"; value < 5.0 -> "5弱"; value < 5.5 -> "5強"; value < 6.0 -> "6弱"; value < 6.5 -> "6強"; else -> "7" }

    private fun normal(x: Double): Double {
        val t = 1 / (1 + .2316419 * abs(x)); val d = .3989422804 * exp(-x * x / 2)
        val p = d * t * (.319381530 + t * (-.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429)))); return if (x >= 0) 1 - p else p
    }

    /** Latitude, longitude, county and ground of each station. */
    private const val SITES = "21.90 120.86 5 -0.27;21.94 120.81 5 -0.59;21.96 120.75 5 +0.11;22.00 120.75 5 +0.19;22.02 120.84 5 -0.20;22.04 121.56 15 +0.66;22.22 120.80 5 -0.69;22" +
        ".34 120.89 15 -0.78;22.35 120.37 5 -0.57;22.35 120.38 5 -0.70;22.36 120.90 15 -0.67;22.37 120.63 5 -0.66;22.38 120.86 15 -0.49;22.46 120.46 5 -0.12;22" +
        ".48 120.57 5 -0.10;22.59 120.31 21 -0.31;22.59 120.42 21 -0.08;22.60 120.96 15 -0.70;22.62 120.31 21 -0.23;22.64 120.26 21 -0.32;22.67 121.47 15 -0.35" +
        ";22.68 120.50 5 -0.02;22.71 120.64 5 -0.71;22.72 120.50 5 +0.02;22.74 120.64 5 -0.44;22.75 120.34 21 +0.11;22.75 121.16 15 -0.29;22.82 120.43 21 -0.25" +
        ";22.82 121.08 15 -0.68;22.87 120.26 21 -0.10;22.89 120.49 21 +0.04;22.91 121.13 15 -0.23;22.97 121.30 15 +0.43;22.99 120.20 14 +0.10;22.99 120.65 21 -" +
        "0.41;23.02 120.35 14 +0.32;23.04 120.24 14 +0.22;23.08 120.36 14 -0.06;23.08 120.59 21 -0.45;23.10 121.22 15 +0.04;23.10 121.37 15 +0.45;23.14 120.29 " +
        "14 +0.33;23.15 120.09 14 +0.48;23.15 121.21 15 -0.16;23.16 120.77 21 -0.42;23.17 120.20 14 +0.50;23.18 120.53 14 -0.22;23.18 120.78 21 -0.77;23.19 121" +
        ".03 15 -0.25;23.20 121.29 16 +0.14;23.22 120.50 14 -0.72;23.24 120.62 2 -0.31;23.26 119.67 11 -0.58;23.27 120.50 14 -0.15;23.32 121.45 15 +0.17;23.35 " +
        "120.22 2 +0.57;23.35 120.41 14 +0.56;23.35 120.59 2 -0.14;23.35 121.31 16 -0.89;23.35 121.32 16 -0.83;23.36 120.28 2 +0.48;23.44 120.60 2 +0.66;23.46 " +
        "120.29 2 +0.63;23.48 121.51 16 -0.34;23.49 120.96 0 +0.45;23.49 121.35 16 -0.37;23.50 120.43 1 +0.74;23.50 121.33 16 -0.28;23.51 120.81 2 +0.12;23.52 " +
        "120.23 20 +0.66;23.53 120.47 2 +0.58;23.57 119.56 11 +0.20;23.60 120.68 20 +0.43;23.64 120.23 20 +0.74;23.67 121.43 16 +0.03;23.68 120.57 20 +0.45;23." +
        "68 121.48 16 -0.02;23.69 120.39 20 +0.63;23.69 120.54 20 +0.69;23.70 120.85 0 +0.06;23.71 120.54 20 +0.42;23.71 121.55 16 +0.09;23.79 120.49 20 +0.48;" +
        "23.79 121.56 16 -0.23;23.80 120.22 20 +0.62;23.81 121.44 16 -0.20;23.82 120.73 0 +0.01;23.86 120.29 6 +0.74;23.88 120.69 0 +0.27;23.88 120.91 0 +0.31;" +
        "23.90 120.38 6 +0.92;23.90 121.60 16 +0.20;23.91 120.68 0 +0.11;23.91 120.87 0 -0.69;23.95 121.18 0 +0.16;23.96 120.58 6 +0.64;23.97 121.49 16 +0.23;2" +
        "3.98 121.61 16 +0.23;24.01 120.96 0 -0.51;24.04 120.70 12 +0.45;24.06 120.43 6 +0.81;24.06 120.91 0 -0.33;24.08 120.56 6 +0.89;24.08 121.60 16 -0.62;2" +
        "4.14 121.27 0 +0.45;24.15 120.68 12 +0.07;24.16 121.62 16 +0.39;24.21 121.48 16 +0.70;24.25 121.16 12 +0.19;24.25 121.24 12 +0.24;24.26 120.52 12 +0.4" +
        "8;24.28 120.95 12 +0.04;24.31 121.75 16 +0.28;24.33 121.74 4 +0.12;24.35 120.64 12 +0.05;24.35 120.78 17 +0.11;24.41 118.29 19 -0.31;24.41 120.77 17 +" +
        "0.03;24.43 121.75 4 +0.52;24.44 121.38 4 +0.43;24.45 121.78 4 +0.44;24.47 120.94 17 -1.24;24.54 120.79 17 +0.20;24.56 120.83 17 -0.23;24.60 121.51 4 -" +
        "0.15;24.61 121.86 4 -0.17;24.63 121.01 17 -0.06;24.63 121.12 9 -0.20;24.63 121.72 4 +0.23;24.64 121.57 4 +0.35;24.65 120.83 17 +0.40;24.65 121.02 9 -0" +
        ".04;24.67 121.37 10 -0.07;24.68 120.87 17 +0.28;24.72 121.68 4 -0.03;24.74 121.09 9 +0.55;24.76 121.76 4 +0.37;24.78 121.02 8 +0.09;24.78 121.18 9 +0." +
        "53;24.83 121.01 9 +0.21;24.84 121.94 4 -1.11;24.85 121.83 4 +0.15;24.86 121.55 7 -0.42;24.88 121.29 10 +0.03;24.94 121.37 7 -0.08;24.96 121.53 7 +0.27" +
        ";24.97 121.19 10 +0.02;24.97 121.83 7 -0.55;24.98 121.59 13 -0.47;25.00 121.30 10 +0.29;25.01 121.05 10 +0.33;25.01 122.00 7 -0.89;25.02 121.47 7 +0.3" +
        "2;25.04 121.51 13 +0.20;25.04 121.57 13 -0.42;25.07 121.78 7 +0.31;25.08 121.64 7 +0.51;25.10 121.42 7 -0.16;25.15 121.77 3 -0.46;25.16 121.45 7 +0.12" +
        ";25.18 121.53 13 -0.58;25.20 121.66 7 -0.38;25.27 121.61 7 -0.47;25.29 121.59 7 -0.72;25.63 122.08 3 -0.85;26.17 119.92 18 -0.58;"
}

/**
 * What the stations measure while the wave is still on its way. Where it has arrived, the measured grade is shown; and when
 * the first stations shake harder than calculated, every county that is still waiting is raised with them.
 */
internal object ShakingLive {
    data class Found(val incident: String, val more: Double = 0.0, val stations: Int = 0, val measured: Map<String, Double> = emptyMap())
    private val peaks = HashMap<String, Double>(); private var incident: String? = null
    private val state = kotlinx.coroutines.flow.MutableStateFlow<Found?>(null)
    val found: kotlinx.coroutines.flow.StateFlow<Found?> get() = state
    fun of(incident: EewIncident): Found? = state.value?.takeIf { it.incident == key(incident) }
    private fun key(e: EewIncident) = SeismicAlertDelivery.identity(e)

    @Synchronized fun clear() { peaks.clear(); incident = null; state.value = null }

    /** [stations] of one moment, [county] of a station by its number. Only fresh readings of stations with a known place may be passed. */
    @Synchronized fun observe(e: EewIncident, stations: List<SeismicStation>, now: Long, county: (SeismicStation) -> String?) {
        if (e.cancelled || e.test) return clear()
        val q = ShakingModel.Quake.of(e.magnitude, e.depthKm, e.latitude, e.longitude) ?: return; val origin = e.originAtMs ?: return
        if (now - origin !in 0L..180_000L) return
        if (incident != key(e)) { peaks.clear(); incident = key(e) }
        class Read(val far: Double, val over: Double)
        val reads = ArrayList<Read>(); val by = HashMap<String, ArrayList<Double>>()
        for (s in stations) {
            val lat = s.latitude ?: continue; val lon = s.longitude ?: continue; val i = s.intensity ?: continue; if (s.availability == StationAvailability.OFFLINE || s.availability == StationAvailability.MAINTENANCE) continue
            val km = SeismicWavePhysics.epicentralKm(q.lat, q.lon, lat, lon); val seconds = (now - origin) / 1000.0
            // Before the P wave can be there it shakes for another reason.
            if (seconds < (TaiwanWaves.p(q.depth, km) ?: continue) - 2) continue
            val peak = maxOf(peaks[s.id] ?: -1.0, i); peaks[s.id] = peak; county(s)?.let { by.getOrPut(it) { ArrayList() } += peak }
            // The strongest shaking comes a few seconds after the S wave does.
            if (seconds < (TaiwanWaves.s(q.depth, km) ?: continue) + 4) continue
            val told = ShakingModel.at(q, lat, lon); reads += Read(hypot(km, q.depth), if (peak < .5) minOf(.2 - told, 0.0) else (peak - told).coerceIn(-2.0, 2.0))
        }
        val near = reads.sortedBy { it.far }.take(15)
        // A few stations say little: the correction grows with their number, and it raises more readily than it lowers.
        val more = if (near.size < 4) 0.0 else (near.sumOf { it.over } / (near.size + 3.3)).coerceIn(-.3, 1.5)
        // One station alone may be a door that was slammed: the second highest of a county counts.
        val measured = by.mapNotNull { (c, v) -> if (v.size < 2) null else v.sortedDescending()[1].takeIf { it >= .5 }?.let { c to it } }.toMap()
        state.value = Found(key(e), more, near.size, measured)
    }
}
