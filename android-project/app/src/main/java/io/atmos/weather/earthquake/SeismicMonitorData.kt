package io.atmos.weather.earthquake

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow

/** Station colours on the monitor: quiet ground in cool greys, shaking in the intensity scale. */
internal object SeismicMonitorColors {
    fun station(i: Double?): Color = when {
        i == null -> Color(0xFF56626B)
        i < .5 -> lerp(Color(0xFF34505E), Color(0xFF8FB4C2), ((i + 1.5) / 2.0).coerceIn(0.0, 1.0).toFloat())
        else -> SeismicIntensityColors.color(SeismicLiveIntensity.grade(i))
    }
}

/** Where every TREM station is: fetched once, shared by replays and drills. */
internal object SeismicStationIndex {
    @Volatile private var cache: Map<String, SeismicStation> = emptyMap()
    private val lock = Mutex()
    suspend fun get(): Map<String, SeismicStation> {
        if (cache.isNotEmpty()) return cache
        return lock.withLock {
            if (cache.isEmpty()) cache = withContext(Dispatchers.IO) { runCatching { SeismicStationData.fetchMetadata() }.getOrDefault(emptyMap()) }
            cache
        }
    }
    internal fun seed(stations: Map<String, SeismicStation>) { cache = stations }
}

/**
 * The network as it really shook, second by second: TREM keeps every second of every station
 * (`/api/v3/trem/rts/{unix seconds}`), so a replay shows the actual shaking spreading across
 * Taiwan, not a model. Seconds are fetched a few at a time, ahead of the playhead.
 */
internal class RtsReplayFeed(private val stations: Map<String, SeismicStation>) {
    private val frames = ConcurrentHashMap<Long, List<SeismicStation>>()
    private val missing = ConcurrentHashMap.newKeySet<Long>()
    private val gate = Semaphore(6)
    private val hosts = listOf("api.core-tnn1.exptech.dev", "api.core-tyo1.exptech.dev")

    fun loaded(sec: Long) = frames.containsKey(sec)
    fun loadedCount() = frames.size

    /** The frame at [sec], or the closest earlier one already here (the network updates every second). */
    fun at(sec: Long): List<SeismicStation>? = (sec downTo sec - 4).firstNotNullOfOrNull { frames[it] }

    suspend fun fetch(sec: Long) {
        if (frames.containsKey(sec) || sec in missing) return
        gate.withPermit {
            if (frames.containsKey(sec)) return
            val raw = withContext(Dispatchers.IO) {
                hosts.firstNotNullOfOrNull { host ->
                    try {
                        val c = URL("https://$host/api/v3/trem/rts/$sec").openConnection() as HttpURLConnection
                        c.connectTimeout = 4000; c.readTimeout = 6000
                        c.setRequestProperty("Accept", "application/json")
                        try { if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText().take(2_000_000) } else null }
                        finally { c.disconnect() }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                }
            }
            if (raw == null) { missing += sec; return }
            frames[sec] = SeismicStationData.parse(raw, stations, sec * 1000L)
        }
    }

    /** Fetches [from]..[to] with a few requests in flight. */
    suspend fun fetchRange(from: Long, to: Long) = coroutineScope {
        (from..to).filter { !frames.containsKey(it) && it !in missing }.map { s -> async { fetch(s) } }.awaitAll()
    }
}

/**
 * A drill on the real network: every station shakes as a quake of the drill's size would shake it.
 * Peak acceleration falls with distance (the same law the custom drill's counties use); the
 * P wave brings a light tremor, the S wave the strong shaking, which then dies down.
 */
internal object SeismicDrillField {
    private fun jitter(id: String, salt: Int = 0): Double = (((id.hashCode() * 31 + salt) and 0xffff) / 65535.0)

    fun peakIntensity(magnitude: Double, depthKm: Double, distanceKm: Double): Double {
        val r = hypot(distanceKm, depthKm).coerceAtLeast(10.0)
        val pga = 1.657 * exp(1.533 * magnitude) * r.pow(-1.607)
        return 2.0 * log10(pga.coerceAtLeast(.01)) + .7
    }

    fun stations(incident: EewIncident, network: Collection<SeismicStation>, nowMs: Long): List<SeismicStation> {
        val origin = incident.originAtMs ?: incident.issuedAtMs
        val lat = incident.latitude ?: return emptyList(); val lon = incident.longitude ?: return emptyList()
        val m = (incident.magnitude ?: 6.0).coerceIn(3.0, 8.5); val depth = (incident.depthKm ?: 10.0).coerceIn(0.0, 300.0)
        val t = (nowMs - origin) / 1000.0
        val hold = 4.0 + (m - 4.0).coerceAtLeast(0.0) * 3.0
        return network.mapNotNull { s ->
            val sLat = s.latitude ?: return@mapNotNull null; val sLon = s.longitude ?: return@mapNotNull null
            val km = SeismicWavePhysics.epicentralKm(lat, lon, sLat, sLon)
            val r = hypot(km, depth)
            val tp = r / 6.0; val ts = r / 3.5
            val quiet = -1.2 + jitter(s.id) * .9 + .15 * kotlin.math.sin(t * 1.7 + jitter(s.id, 7) * 6)
            val peak = peakIntensity(m, depth, km) + (jitter(s.id, 3) - .5) * .7
            val i = when {
                t < tp -> quiet
                t < ts -> quiet + ((peak - 2.0) - quiet).coerceAtLeast(0.0) * ((t - tp) / (ts - tp + .01)).coerceIn(0.0, 1.0)
                t < ts + 1.5 -> peak - 1.2 * (1 - (t - ts) / 1.5)
                t < ts + hold -> peak - .15 * kotlin.math.sin((t - ts) * 2.3 + jitter(s.id, 5) * 6)
                else -> maxOf(quiet, peak - (t - ts - hold) * .18)
            }.coerceIn(-3.0, 7.5)
            val pga = 10.0.pow((i - .7) / 2.0)
            s.copy(intensity = i, accelerationGal = pga, availability = StationAvailability.ONLINE, observedAtMs = nowMs)
        }
    }
}
