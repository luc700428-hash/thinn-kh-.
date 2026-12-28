package io.atmos.weather.comfort

import io.atmos.weather.comfort.rain.FastRadar
import io.atmos.weather.comfort.rain.RainNowcast
import io.atmos.weather.comfort.rain.RainRadar
import io.atmos.weather.domain.model.WeatherCondition
import io.atmos.weather.domain.model.WeatherSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * r120: one answer to 「現在有沒有下雨」 for every part of the app. The 即時降雨 card, the home
 * page's rain line, the 「雨來了」 notification, the sky and its animation, and the widgets all
 * read the same blend of the 15-minute forecast and the nearest rain gauges, so one cannot say
 * 「1 分鐘後開始下雨」 while another says 陰 and a third already shows rain.
 */
object RainNow {
    /**
     * Rain gauges are read only by the real app (set by the weather page and the notification
     * worker), so tests never depend on whether it happens to be raining in Taiwan.
     */
    @Volatile var useGauges = false

    /**
     * 26.1.006: in Taiwan the answer comes from what is measured: CWA's radar and all rain gauges
     * (see [RainNowcast]), and from the person who reported the weather here. The 15-minute forecast
     * of a worldwide model only helps further ahead, and stands in where there is no radar; what it
     * alone claims about now is said as a guess and never turns the sky to rain.
     */
    /** [thrifty]: on a paid connection with the app closed, the file of all gauges is left alone while the radar sees nothing near and the gauges next door are dry. */
    suspend fun outlook(lat: Double, lon: Double, now: Instant = Instant.now(), gauges: Boolean = useGauges, thrifty: Boolean = false): RainSoon.Outlook? {
        val slots = RainSoon.fetch(lat, lon)
        if (gauges) {
            val measured = try { withTimeoutOrNull(14_000L) { measured(lat, lon, now, slots, thrifty) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (measured != null) return correct(measured, told(lat, lon, now), now)
        }
        val forecast = slots?.let { RainSoon.outlook(it, now) }
        val reading = if (gauges) RainGauges.read(lat, lon, now) else null
        val blended = RainSoon.blend(forecast, reading?.observed, now, reading?.waves.orEmpty())
        // Nobody measured it: the model alone does not make it rain now.
        val unsure = gauges && blended != null && blended.rainingNow && reading?.observed?.raining != true
        return correct(if (unsure) blended!!.copy(rainingNow = false, guess = true, maybe = true, startsInMin = null, stopsInMin = null) else blended, if (gauges) told(lat, lon, now) else null, now)
    }

    private var context: android.content.Context? = null
    fun attach(c: android.content.Context) { context = c.applicationContext; RainGauges.attach(c); RainRadar.attach(c) }
    private fun told(lat: Double, lon: Double, now: Instant): Boolean? = context?.let { c -> runCatching { io.atmos.weather.report.WeatherReports.applicable(io.atmos.weather.report.WeatherReports.load(c), lat, lon, now.toEpochMilli()) }.getOrNull()?.takeIf { now.toEpochMilli() - it.at < 40 * 60_000L && io.atmos.weather.report.WeatherReports.distanceKm(lat, lon, it.lat, it.lon) < 2.5 }?.kind?.wet }

    private var last: Pair<String, RainSoon.Outlook>? = null; private var lastAt = 0L
    /** The last answer for this place, if it was given in the last ten minutes: for the widgets, which are drawn with the same look. */
    fun seen(lat: Double, lon: Double, now: Instant): RainSoon.Outlook? = last?.takeIf { it.first == key(lat, lon) && now.toEpochMilli() - lastAt in 0..600_000L }?.second
    private fun key(lat: Double, lon: Double) = "%.3f,%.3f".format(java.util.Locale.US, lat, lon)
    private suspend fun measured(lat: Double, lon: Double, now: Instant, forecast: List<RainSoon.Slot>?, thrifty: Boolean): RainSoon.Outlook? {
        if (!RainNowcast.covers(lat, lon)) return null
        // The card, the home page and the sky ask at the same moment: one answer for a minute.
        val key = key(lat, lon); last?.let { (k, o) -> if (k == key && now.toEpochMilli() - lastAt in 0..60_000L) return o }
        val frames = RainRadar.recent(now); if (frames.size < 2 || now.epochSecond - frames[0].at.epochSecond > RainRadar.OLD) return null
        val all = if (thrifty && !RainWatch.echo(frames[0].dbz, lat, lon, within = CLOSE_KM) && RainGauges.nextDoorDry(lat, lon, now) == true) emptyList() else RainGauges.readAll(lat, lon, now).second
        val answer = withContext(Dispatchers.Default) { val job = currentCoroutineContext()[Job]; answer(frames.map { it.dbz }, frames[0].at, all, lat, lon, now, forecast) { job?.ensureActive() } }
        // When it begins or ends the rain radars know best: a picture every two minutes.
        val near = answer.rainingNow || answer.maybe || (answer.startsInMin ?: 999) <= 60
        val shot = if (near) try { FastRadar.look(lat, lon, now) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } else null
        return (if (shot == null) answer else withContext(Dispatchers.Default) { FastRadar.passing(shot, lastMotion ?: return@withContext null, RainNowcast.cellX(lon), RainNowcast.cellY(lat), now)?.let { timed(answer, it, shot.at) } } ?: answer)
            .also { last = key to it; lastAt = now.toEpochMilli() }
    }

    /** Rain here, on its way, or close by: worth another look in three minutes rather than ten. */
    fun about(o: RainSoon.Outlook?): Boolean = o != null && (!o.dry || o.guess || o.waves.isNotEmpty() || o.radarAt != null && (o.chance ?: 0) >= 10)

    @Volatile private var lastMotion: RainNowcast.Motion? = null

    /**
     * The same answer with the minutes of the rain radars: [over] says for each of the next sixty
     * minutes whether they have an echo over this place. They move a beginning or an end that was
     * expected anyway; they never make rain out of nothing, nor take it away.
     */
    internal fun timed(o: RainSoon.Outlook, over: BooleanArray, at: Instant): RainSoon.Outlook {
        if (o.rainingNow) { if (over.take(4).none { it }) return o; val gap = 8; val end = (3 until over.size - gap).firstOrNull { t -> (t until t + gap).none { over[it] } } ?: return if (o.stopsInMin != null && o.stopsInMin < 45) o.copy(stopsInMin = null, stopUnknown = true, fastAt = at) else o.copy(fastAt = at)
            return if (o.stopsInMin == null || kotlin.math.abs(o.stopsInMin - end) <= 30) o.copy(stopsInMin = end, stopUnknown = false, fastAt = at) else o.copy(fastAt = at) }
        val start = o.startsInMin ?: return o; val t = (0 until over.size - 2).filter { over[it] && over[it + 1] && over[it + 2] }.minByOrNull { kotlin.math.abs(it - start) } ?: return o
        // The first minute of that echo, not the nearest one.
        var first = t; while (first > 0 && over[first - 1]) first--; if (kotlin.math.abs(first - start) > 25) return o
        return o.copy(startsInMin = first.coerceAtLeast(1), stopsInMin = o.stopsInMin?.let { maxOf(first + 5, it + (first - start) / 2) }, fastAt = at)
    }

    /** An echo within this many kilometres: only all gauges together can tell what comes of it. */
    private const val CLOSE_KM = 30.0
    /** Raining now from this chance on: right in about 77 % of the cases, where the old answer was in 51 %. */
    const val SURE = .50
    /**
     * 26.1.015: from this chance on where the two gauges next door agree ([RainGauges.agree]). On 2026-12-27 it
     * poured on a village whose two gauges had both tipped, and the chance said 45 %: the app wrote 陰.
     */
    const val SURE_MEASURED = .35
    /** Rain that is on its way is mentioned from here, always with its chance. */
    const val LIKELY = .45
    private const val PERHAPS = .28

    /** Pure: the outlook at one place from [frames] (newest first, ten minutes apart, the newest taken [at]) and the gauges. */
    internal fun answer(frames: List<ByteArray>, at: Instant, gauges: List<RainGauges.Gauge>, lat: Double, lon: Double, now: Instant, forecast: List<RainSoon.Slot>?, check: () -> Unit = {}): RainSoon.Outlook {
        val fresh = gauges.filter { now.epochSecond - it.at.epochSecond in -120..RainGauges.FRESH_SECONDS + 600 }.map { RainNowcast.Gauge(RainNowcast.cellX(it.lon), RainNowcast.cellY(it.lat), it.past10MinMm.toFloat(), it.pastHourMm.toFloat()) }
        val motion = RainNowcast.motion(frames, check).also { lastMotion = it }; val x = RainNowcast.cellX(lon); val y = RainNowcast.cellY(lat); val late = (now.epochSecond - at.epochSecond) / 60f
        // Every five minutes for two hours, and what stands in the chart every fifteen.
        val steps = FloatArray(25) { (late + it * 5f).coerceAtLeast(10f) }; val seen = if (fresh.size >= 40) RainNowcast.features(frames, motion, fresh, RainNowcast.underEcho(frames[0], fresh), x, y, steps) else RainNowcast.features(frames, motion, emptyList(), BooleanArray(0), x, y, steps)
        val raw = RainNowcast.chances(frames, motion, fresh, x, y, steps, seen)
        val p = DoubleArray(25) { k -> val t = now.plusSeconds(k * 300L); RainNowcast.withForecast(raw[k], k * 5.0 + 10, forecast?.lastOrNull { !it.at.isAfter(t) }?.takeIf { t.epochSecond - it.at.epochSecond < 900 }?.mm) }
        val hard = DoubleArray(25) { RainNowcast.intensity(seen[it]) }
        fun pct(v: Double) = (v * 20).let { Math.round(it).toInt() * 5 }.coerceIn(0, 95)
        val slots = List(9) { i -> val k = minOf(24, i * 3); val c = p[k]; RainSoon.Slot(now.plusSeconds(i * 900L), if (c >= LIKELY - .05) maxOf(.2, hard[k] / 4) else if (c >= PERHAPS) .1 else 0.0, pct(c)) }
        val near = RainGauges.observe(gauges, lat, lon, now)
        val measured = p[0] < SURE && p[0] >= SURE_MEASURED && near?.raining == true && RainGauges.agree(gauges, lat, lon, now)
        if (p[0] >= SURE || measured) {
            val stop = (1..23).firstOrNull { p[it] < .30 && p[it + 1] < .30 }; val until = stop ?: 24; val peak = (0 until until.coerceAtLeast(1)).filter { p[it] >= PERHAPS }.maxOfOrNull { hard[it] } ?: hard[0]
            val most = minOf(peak, maxOf(hard[0] * 2.5, 2.0))
            // What the gauges next door measured is what falls here; when it stops the radar cannot tell from so little.
            if (measured) return RainSoon.Outlook(slots.mapIndexed { i, s -> if (i == 0) s.copy(mm = maxOf(s.mm, .2)) else s }, true, null, null, maxOf(most, near!!.mmPerHour), near, stopUnknown = true, chance = pct(p[0]), radarAt = at)
            return RainSoon.Outlook(slots, true, null, stop?.times(5), most, near, stopUnknown = stop == null && p[24] < SURE, chance = pct(p[0]), radarAt = at)
        }
        val start = (1..24).firstOrNull { p[it] >= LIKELY }
        if (start != null) {
            val after = (start + 1..23).firstOrNull { p[it] < .30 && p[it + 1] < .30 }; val to = after ?: minOf(24, start + 6)
            return RainSoon.Outlook(slots, false, start * 5, after?.times(5), (start..to).maxOf { hard[it] }, near, chance = pct((start..minOf(24, start + 4)).maxOf { p[it] }), radarAt = at)
        }
        val most = p.max(); return RainSoon.Outlook(slots, false, null, null, 0.0, near, chance = pct(most), maybe = p[0] >= PERHAPS || p[1] >= PERHAPS + .04, radarAt = at)
    }

    /** What somebody standing there says beats every instrument, for a while. */
    internal fun correct(o: RainSoon.Outlook?, wet: Boolean?, now: Instant): RainSoon.Outlook? {
        if (wet == null || o == null) return o
        if (wet) return if (o.rainingNow) o.copy(told = true) else { val mm = (o.slots.firstOrNull()?.mm ?: 0.0).coerceAtLeast(.3); val slots = o.slots.mapIndexed { i, s -> if (i == 0) s.copy(mm = maxOf(s.mm, mm)) else s }.ifEmpty { listOf(RainSoon.Slot(now, mm, null)) }; o.copy(slots = slots, rainingNow = true, startsInMin = null, stopsInMin = null, peakMmPerHour = maxOf(o.peakMmPerHour, mm * 4), stopUnknown = true, maybe = false, guess = false, chance = null, told = true) }
        if (!o.rainingNow && !o.maybe) return o.copy(told = true)
        val slots = o.slots.mapIndexed { i, s -> if (i < 2) s.copy(mm = 0.0) else s }; val next = slots.withIndex().firstOrNull { it.index >= 2 && it.value.mm >= .2 }
        return o.copy(slots = slots, rainingNow = false, maybe = false, guess = false, stopUnknown = false, startsInMin = next?.let { it.index * 15 }, stopsInMin = null, chance = next?.value?.chance ?: 0, told = true)
    }

    private val wet = setOf(WeatherCondition.RAIN, WeatherCondition.THUNDERSTORM, WeatherCondition.HAIL,
        WeatherCondition.SLEET, WeatherCondition.FREEZING_RAIN, WeatherCondition.SNOW)

    /**
     * The sky shown on the home page and widgets when it is raining now but the forecast or the
     * station's last hourly report still says 陰 or 多雲. Temperatures and the rest stay as measured;
     * a sky already showing rain, snow or a storm is left alone, and so is near-freezing air
     * (it might be snow or sleet, which the gauges cannot tell apart).
     */
    fun applyTo(w: WeatherSnapshot, o: RainSoon.Outlook?): WeatherSnapshot {
        // 26.1.006: and the other way round: radar and gauges see no rain here at all, so the sky does not rain.
        if (o?.radarAt != null && !o.told && o.dry && (o.slots.firstOrNull()?.chance ?: 100) <= 10 && o.observed?.raining != true && w.condition == WeatherCondition.RAIN)
            return w.copy(condition = WeatherCondition.CLOUDY, weatherCode = 3, observationDescription = "陰")
        if (o == null || !o.rainingNow || o.guess || w.condition in wet || w.temperatureC <= 2.0) return w
        val mmPerHour = maxOf(o.observed?.takeIf { it.raining }?.mmPerHour ?: 0.0, (o.slots.firstOrNull()?.mm ?: 0.0) * 4)
        val (code, label) = when {
            mmPerHour >= 15 -> 65 to "大雨"
            mmPerHour >= 4 -> 63 to "中雨"
            mmPerHour >= 1 -> 61 to "小雨"
            else -> 51 to "毛毛雨"
        }
        return w.copy(condition = WeatherCondition.RAIN, weatherCode = code, observationDescription = label)
    }
}
