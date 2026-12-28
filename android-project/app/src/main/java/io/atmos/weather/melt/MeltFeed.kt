package io.atmos.weather.melt

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.atmos.weather.comfort.RainNow
import io.atmos.weather.comfort.RainSoon
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.data.DataPace
import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.domain.model.WeatherSnapshot
import io.atmos.weather.earthquake.CwaEarthquakeRepository
import io.atmos.weather.earthquake.CwaOfficialGateway
import io.atmos.weather.earthquake.EarthquakeReport
import io.atmos.weather.earthquake.ExpTechPublicEarthquakeReports
import io.atmos.weather.isle.IsleData
import io.atmos.weather.isle.Measured
import io.atmos.weather.ocean.MarineRepository
import io.atmos.weather.ocean.MarineSnapshot
import io.atmos.weather.transit.Freeways
import io.atmos.weather.typhoon.OfficialStormTimeline
import io.atmos.weather.typhoon.StormTimeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant

/** Everything the five pages show, for one place. Each kind keeps its own pace and is asked for only while a page that shows it is looked at. */
@Stable internal class MeltFeed(val place: WeatherCity) {
    /** The place in as few words as it is known by. */ val name = io.atmos.weather.location.LocationLabels.microcity(place.name); /** Its last part alone, for a word on the picture. */ val spot = name.substringAfterLast("· ").trim()
    val lat get() = place.coordinate.latitude; val lon get() = place.coordinate.longitude; /** Taiwan's own radar, island and warnings hold here. */ val here = io.atmos.weather.location.Region.of(lat, lon) == io.atmos.weather.location.Region.Area.TAIWAN
    var points by mutableStateOf<MeltPoints?>(null); var film by mutableStateOf<RadarFilm?>(null); var filmLost by mutableStateOf(false); var field by mutableStateOf<IsleField?>(null); var measured by mutableStateOf<Measured?>(null); var fieldLost by mutableStateOf(false)
    var light by mutableStateOf<DayLight?>(null); var world by mutableStateOf<WorldRain?>(null); var worldLost by mutableStateOf(false); var rain by mutableStateOf<RainSoon.Outlook?>(null); var rainKnown by mutableStateOf(false)
    var storms by mutableStateOf<List<StormTimeline>>(emptyList()); var stormsKnown by mutableStateOf(false); var quakes by mutableStateOf<List<EarthquakeReport>>(emptyList()); var quakesKnown by mutableStateOf(false); var sea by mutableStateOf<MarineSnapshot?>(null); var seaLost by mutableStateOf(false)
    var stars by mutableStateOf<Dots?>(null); var near by mutableStateOf<Pair<Dots, Dots>?>(null); var minute by mutableLongStateOf(System.currentTimeMillis() / 1000)
    val now get() = minute.toDouble()
}

internal suspend fun <T> calmly(f: suspend () -> T): T? = try { f() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

/** [on]: the strip is looked at. [subject] decides what is asked for first. */
@Composable internal fun FeedLoops(feed: MeltFeed, weather: WeatherSnapshot?, on: Boolean, subject: Subject, globe: Boolean) { val c = LocalContext.current; val owner = LocalLifecycleOwner.current; val city = feed.place
    LaunchedEffect(feed, on) { if (on) feed.apply { val p = points ?: withContext(Dispatchers.Default) { Towns.load(c); MeltStore.points(c) }.also { points = it }; if (near == null) near = withContext(Dispatchers.Default) { p.near(lat, lon) to p.roads(MeltRoads.lines(c), lat, lon) }; if (stars == null) stars = withContext(Dispatchers.Default) { MeltStars.of(c, Instant.now()) } } }
    @Composable fun every(key: Any?, minutes: () -> Int, run: Boolean = true, f: suspend CoroutineScope.() -> Unit) = LaunchedEffect(feed, key, run) { if (run) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { f(); val m = minutes(); delay(if (m % 10 == 0) DataPace.pause(System.currentTimeMillis(), System.currentTimeMillis(), System.currentTimeMillis(), m).coerceAtLeast(20_000L) else m * DataPace.MINUTE) } } }
    LaunchedEffect(feed, on) { if (on) while (true) { feed.minute = System.currentTimeMillis() / 1000; if (feed.light.let { it == null || feed.minute - it.from > 5 * 3600 }) feed.light = withContext(Dispatchers.Default) { runCatching { DayLight.of(city, feed.minute) }.getOrNull() }; delay(20_000) } }
    val radar = feed.here && RainNowcast.covers(feed.lat, feed.lon); val rainPage = on && !globe
    every("film", { if (RainNow.about(feed.rain)) DataPace.OFFICIAL else DataPace.WEATHER }, rainPage && radar && subject.ordinal <= 2) { RainRadar.attach(c); val done = calmly { RainRadar.film { f -> val film = withContext(Dispatchers.Default) { RadarFilm.of(f) }; if (film != null) feed.film = film } }; feed.filmLost = done.isNullOrEmpty() && feed.film == null }
    every("rain", { if (RainNow.about(feed.rain)) DataPace.RAIN else DataPace.OFFICIAL }, on) { calmly { RainNow.outlook(feed.lat, feed.lon) }?.let { feed.rain = it }; feed.rainKnown = true }
    every("field", { DataPace.WEATHER }, on && (feed.here || subject == Subject.ISLE)) { loadField(c, feed, withContext(Dispatchers.Default) { MeltStore.points(c) }) }
    every("world", { DataPace.WEATHER }, on && globe) { val w = calmly { MeltStore.world(c) { feed.world = it } }; feed.worldLost = w == null && feed.world == null }
    every("storm", { DataPace.WEATHER }, on) { calmly { OfficialStormTimeline.parse(CwaOfficialGateway.read(c, "W-C0034-005")) }?.let { feed.storms = it }; feed.stormsKnown = true }
    every("quake", { DataPace.OFFICIAL }, on && feed.here) { (calmly { CwaEarthquakeRepository.latest(c) }?.takeIf { it.isNotEmpty() } ?: calmly { ExpTechPublicEarthquakeReports.latest() })?.let { q -> feed.quakes = q.sortedByDescending { it.origin } }; feed.quakesKnown = true }
    every("sea", { 30 }, on && subject.ordinal >= 3) { val s = calmly { MarineRepository.read(MarineRepository.nearest(city)) }; if (s != null) feed.sea = s; feed.seaLost = feed.sea == null } }

/** The freeways as plain lines of latitude and longitude. */
internal object MeltRoads { @Volatile private var kept: List<FloatArray>? = null
    fun lines(c: Context): List<FloatArray> = kept ?: (Freeways.load(c)?.chains.orEmpty().map { q -> FloatArray(q.lat.size * 2) { if (it % 2 == 0) q.lat[it / 2].toFloat() else q.lon[it / 2].toFloat() } }).also { kept = it } }
/** The stations' own numbers now and the forecast for the hours after, as one field over the island. */
internal suspend fun loadField(c: Context, feed: MeltFeed, p: MeltPoints) { val net = calmly { MeltStore.net(c) }; val m = calmly { IsleData.measured(c) } ?: feed.measured; feed.measured = m; val f = withContext(Dispatchers.Default) { runCatching { if (net != null) IsleField.of(p.land, net, m) else m?.let { IsleField.of(p.land, it) } }.getOrNull() }; if (f != null) feed.field = f; feed.fieldLost = feed.field == null }
