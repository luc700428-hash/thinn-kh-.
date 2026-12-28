package io.atmos.weather.comfort

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 雨來了提醒: the next two hours in 15-minute steps (Open-Meteo forecast, not radar), so the
 * notification can say "in about 20 minutes" instead of "this hour". Pure parsing and decision
 * logic live here so they can be tested without a network.
 */
object RainSoon {
    data class Slot(val at: Instant, val mm: Double, val chance: Int?)
    data class Alert(val minutes: Int, val mmPerHour: Double, val chance: Int?) {
        val strength: String get() = when {
            mmPerHour >= 15 -> "大雨"
            mmPerHour >= 4 -> "明顯的雨"
            mmPerHour >= 1 -> "小雨"
            else -> "零星小雨"
        }
        fun text(): ComfortText {
            val whenText = if (minutes <= 5) "幾分鐘內" else "大約 $minutes 分鐘後"
            val chanceText = chance?.let { "，降雨機率 $it%" } ?: ""
            return ComfortText("雨來了", "$whenText 開始下$strength$chanceText",
                "$whenText 你所在的地方可能開始下$strength$chanceText。要出門記得帶傘，晾在外面的衣服可以先收。")
        }
        /** r121: for a band of rain the gauges watched move this way; [wave] is 第一波、第二波… when there are several. */
        fun bandText(wave: String?): ComfortText {
            val whenText = if (minutes <= 5) "幾分鐘內" else "大約 $minutes 分鐘後"
            return ComfortText(if (wave != null) "雨來了 · $wave" else "雨來了", "$whenText 雨帶會移到你這裡，可能開始下$strength",
                "附近雨量站測到雨帶正朝你這裡移動，$whenText 你所在的地方可能開始下$strength。要出門記得帶傘，晾在外面的衣服可以先收。")
        }
    }

    /** It rains here already; [stopsInMin]: until when, where that can be seen. */
    fun nowText(stopsInMin: Int?): ComfortText = ComfortText("正在下雨", if (stopsInMin == null) "還看不出什麼時候停" else "大約 ${stopsInMin.coerceAtLeast(5)} 分鐘後停",
        if (stopsInMin == null) "你所在的地方正在下雨，還看不出什麼時候停。出門記得帶傘。" else "你所在的地方正在下雨，大約 ${stopsInMin.coerceAtLeast(5)} 分鐘後停。出門記得帶傘。")

    /** Nobody measures the rain here; the forecast is sure of it. */
    fun likelyText(): ComfortText = ComfortText("可能正在下雨", "預報顯示這一帶正在下雨", "這裡沒有雷達或雨量站可以確認，預報顯示你所在的地方正在下雨。出門記得帶傘。")

    /** Wet enough to notice: 0.2 mm in 15 minutes is about a light shower. */
    private const val WET_MM = 0.2

    fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.3f".format(java.util.Locale.US, lat)}" +
            "&longitude=${"%.3f".format(java.util.Locale.US, lon)}" +
            "&minutely_15=precipitation,precipitation_probability&forecast_minutely_15=9&timezone=GMT"

    fun parse(raw: String): List<Slot> {
        val m = JSONObject(raw).optJSONObject("minutely_15") ?: return emptyList()
        val times = m.optJSONArray("time") ?: return emptyList()
        val mm = m.optJSONArray("precipitation") ?: return emptyList()
        val chance = m.optJSONArray("precipitation_probability")
        return (0 until minOf(times.length(), mm.length())).mapNotNull { i ->
            // r120: Open-Meteo stamps each 15-minute amount with the END of its quarter hour
            // ("sum of the preceding 15 minutes"). A slot here starts at its quarter hour, so rain
            // stamped 11:15 fell from 11:00; read as starting at 11:15 it made the app count down
            // 「1 分鐘後開始下雨」 at 11:14 while it was already raining.
            val end = runCatching { LocalDateTime.parse(times.getString(i)).atZone(ZoneId.of("GMT")).toInstant() }.getOrNull() ?: return@mapNotNull null
            val at = end.minusSeconds(15 * 60)
            val v = mm.optDouble(i, Double.NaN).takeIf { it.isFinite() && it >= 0 } ?: return@mapNotNull null
            Slot(at, v, chance?.optInt(i, -1)?.takeIf { it in 0..100 })
        }
    }

    /**
     * Dry now and wet within the hour → when it starts. Nothing if it is already raining, if the
     * rain is more than an hour away, or if the forecast is too old to trust.
     */
    /**
     * [leadMinutes]: how far ahead you want to hear about it (即時通知 › 通知設定).
     * [minMmPerHour]: the lightest rain worth a notification (0.8 = any rain, 4 = 明顯的雨, 15 = 大雨).
     */
    fun decide(slots: List<Slot>, now: Instant, leadMinutes: Int = 60, minMmPerHour: Double = WET_MM * 4): Alert? {
        val ahead = slots.filter { !it.at.isBefore(now.minusSeconds(15 * 60)) }.sortedBy { it.at }
        val current = ahead.firstOrNull() ?: return null
        if (current.at.isAfter(now.plusSeconds(15 * 60))) return null
        if (current.mm >= WET_MM) return null
        val first = ahead.drop(1).firstOrNull { it.mm >= WET_MM } ?: return null
        val minutes = ((first.at.epochSecond - now.epochSecond) / 60).toInt()
        if (minutes > leadMinutes) return null
        // Heavy enough at its worst in the first hour of it?
        val worst = ahead.dropWhile { it !== first }.take(4).maxOf { it.mm } * 4
        if (worst < minMmPerHour) return null
        return Alert(minutes.coerceAtLeast(0), first.mm * 4, first.chance)
    }

    private var cached: Triple<String, Long, List<Slot>>? = null
    /** The home card, 今日概況 and 即時通知 ask at once: one download serves them until the next look, ten minutes later. */
    suspend fun fetch(lat: Double, lon: Double): List<Slot>? {
        val key = "%.2f,%.2f".format(java.util.Locale.US, lat, lon)
        cached?.let { (k, at, slots) -> if (k == key && System.currentTimeMillis() - at in 0 until 590_000L) return slots }
        return download(lat, lon)?.also { cached = Triple(key, System.currentTimeMillis(), it) }
    }

    private suspend fun download(lat: Double, lon: Double): List<Slot>? = withContext(Dispatchers.IO) {
        try {
            val c = URL(url(lat, lon)).openConnection() as HttpURLConnection
            c.connectTimeout = 8000; c.readTimeout = 10000
            c.setRequestProperty("Accept", "application/json")
            try {
                if (c.responseCode !in 200..299) null else parse(c.inputStream.bufferedReader().use { it.readText() })
            } finally { c.disconnect() }
        } catch (cancel: CancellationException) { throw cancel } catch (_: Exception) { null }
    }

    /** What the next two hours hold, in one sentence and numbers the card can draw. */
    data class Outlook(val slots: List<Slot>, val rainingNow: Boolean, val startsInMin: Int?, val stopsInMin: Int?, val peakMmPerHour: Double,
                       /** r120: what the nearest rain gauges measured in the last ten minutes. */
                       val observed: RainGauges.Observed? = null,
                       /** r120: raining by the gauges while the forecast expected no rain: when it stops is unknown. */
                       val stopUnknown: Boolean = false,
                       /** r121: bands of rain the gauges watched move this way, soonest first. */
                       val waves: List<RainGauges.Approach> = emptyList(),
                       /** 26.1.006: the chance (%) of what is said here, where radar and gauges were asked. */
                       val chance: Int? = null,
                       /** Rain close by that may or may not reach this very spot. */
                       val maybe: Boolean = false,
                       /** Only a forecast says it rains now; nobody measured it. */
                       val guess: Boolean = false,
                       /** When the radar picture was taken that this rests on. */
                       val radarAt: Instant? = null,
                       /** When the two-minute rain radar last looked, where the minutes come from it. */
                       val fastAt: Instant? = null,
                       /** The person said what it is like where they are. */
                       val told: Boolean = false) {
        val dry get() = !rainingNow && startsInMin == null && !maybe
        /** The rain that starts first is the first band the gauges saw coming (not the forecast). */
        val waveLed get() = !rainingNow && waves.isNotEmpty() && startsInMin == waves.first().minutes
        /**
         * The bands shown after the first rain, with the number each one is called by: while it
         * rains, that rain is 第一波 and the next band 第二波; when a band leads, it is 第一波.
         */
        val laterWaves: List<Pair<Int, RainGauges.Approach>> get() = when {
            waveLed -> waves.drop(1).mapIndexed { i, a -> i + 2 to a }
            rainingNow -> waves.mapIndexed { i, a -> i + 2 to a }
            else -> waves.mapIndexed { i, a -> i + 1 to a }
        }
        /** Whether the bands are numbered at all (only when there is more than one lot of rain). */
        val numbered get() = waves.size >= 2 || waves.isNotEmpty() && (rainingNow || !waveLed)
        fun sentence(): String {
            fun strength(mmh: Double) = when { mmh >= 15 -> "大雨"; mmh >= 4 -> "明顯的雨"; mmh >= 1 -> "小雨"; else -> "零星小雨" }
            val horizon = slots.lastOrNull()?.let { java.time.Duration.between(slots.first().at, it.at).toMinutes() } ?: 0
            val later = laterWaves.take(4).joinToString("") { (n, a) -> "；${RainSoon.waveName(n)}雨帶約 ${roundTo5(a.minutes)} 分鐘後到" }
            if (waveLed) {
                val first = waves.first()
                return if (later.isEmpty()) "雨帶正朝你這裡移動，約 ${roundTo5(first.minutes)} 分鐘後開始下${strength(first.mmPerHour)}"
                    else "第一波雨帶約 ${roundTo5(first.minutes)} 分鐘後到，下${strength(first.mmPerHour)}$later"
            }
            // Minutes from the two-minute radar are said as they are, the others by fives.
            fun minutes(m: Int) = if (fastAt != null) m.coerceAtLeast(1) else roundTo5(m)
            return when {
                guess -> "預報說這一帶可能有雨，還沒有量到"
                maybe -> "附近有雨，這裡可能飄幾滴，機率 ${chance ?: 40}%"
                dry -> if ((chance ?: 0) >= 25) "接下來兩小時降雨機率 $chance%" else "接下來兩小時不會下雨"
                radarAt != null && stopUnknown -> "正在下${strength(peakMmPerHour)}，還看不出什麼時候停"
                radarAt != null && !rainingNow -> "約 ${minutes(startsInMin!!)} 分鐘後可能開始下${strength(peakMmPerHour)}，機率 ${chance ?: 50}%"
                stopUnknown -> "正在下${strength(peakMmPerHour)}，預報還看不出什麼時候停"
                rainingNow && stopsInMin != null -> "正在下${strength(peakMmPerHour)}，約 ${minutes(stopsInMin)} 分鐘後停"
                rainingNow -> "正在下${strength(peakMmPerHour)}，接下來兩小時都會持續"
                stopsInMin != null -> "約 ${roundTo5(startsInMin!!)} 分鐘後開始下${strength(peakMmPerHour)}，持續約 ${roundTo5(stopsInMin - startsInMin)} 分鐘"
                else -> "約 ${roundTo5(startsInMin!!)} 分鐘後開始下${strength(peakMmPerHour)}" + (if (horizon > 0) "，之後持續一陣子" else "")
            } + later
        }
        private fun roundTo5(m: Int) = ((m + 2) / 5 * 5).coerceAtLeast(5)
    }

    /** 第一波, 第二波 … 第十波. */
    fun waveName(n: Int): String = "第${"一二三四五六七八九十".getOrElse(n - 1) { '十' }}波"

    /** Raining now and dry again within [withinMinutes]: minutes until it stops, for 「雨快停了」. */
    fun stopping(slots: List<Slot>, now: Instant, withinMinutes: Int = 20): Int? {
        val o = outlook(slots, now) ?: return null
        if (!o.rainingNow) return null
        val stop = o.stopsInMin ?: return null
        if (stop > withinMinutes) return null
        // Stays dry for at least half an hour afterwards, or it is only a pause.
        val after = o.slots.filter { !it.at.isBefore(now.plusSeconds(stop * 60L)) }.take(2)
        return stop.takeIf { after.size == 2 && after.all { it.mm < WET_MM } }
    }

    /**
     * r120: the forecast corrected by what the rain gauges measured. Rain measured nearby means
     * it is raining now, whatever the forecast's countdown said; the forecast still says when it
     * stops (the end of its next rainy stretch). The quarter hour that holds now shows at least
     * what was measured, so the chart agrees with the words. A dry gauge changes nothing: it
     * cannot see drizzle.
     */
    fun blend(forecast: Outlook?, observed: RainGauges.Observed?, now: Instant, waves: List<RainGauges.Approach> = emptyList()): Outlook? {
        val base = blendNow(forecast, observed, now)
        if (waves.isEmpty()) return base
        val o = base?.copy(waves = waves) ?: Outlook(listOf(Slot(now, 0.0, null)), false, null, null, 0.0, observed, waves = waves)
        if (o.rainingNow) return o
        // r121: a band the gauges watched coming arrives before the forecast's rain (or the
        // forecast has none): it is what starts first, and it passes when its back edge does.
        val first = waves.first()
        return if (o.startsInMin == null || first.minutes < o.startsInMin)
            o.copy(startsInMin = first.minutes, stopsInMin = first.untilMinutes, peakMmPerHour = maxOf(first.mmPerHour, o.peakMmPerHour))
        else o
    }

    private fun blendNow(forecast: Outlook?, observed: RainGauges.Observed?, now: Instant): Outlook? {
        if (observed == null) return forecast
        if (!observed.raining || forecast?.rainingNow == true) return forecast?.copy(observed = observed)
        val measured = observed.mmPerHour / 4
        val slots = forecast?.slots?.takeIf { it.isNotEmpty() }
            ?.mapIndexed { i, s -> if (i == 0) s.copy(mm = maxOf(s.mm, measured)) else s }
            ?: listOf(Slot(now, measured, null))
        // Rain the forecast had "about to start" is this rain: it stops where that stretch ends.
        val f = forecast
        val soon = f?.startsInMin?.takeIf { it <= 45 }
        return if (f != null && soon != null)
            Outlook(slots, true, null, f.stopsInMin, maxOf(observed.mmPerHour, f.peakMmPerHour), observed)
        else
            Outlook(slots, true, null, null, observed.mmPerHour, observed, stopUnknown = true)
    }

    fun outlook(slots: List<Slot>, now: Instant): Outlook? {
        val ahead = slots.filter { !it.at.isBefore(now.minusSeconds(15 * 60)) }.sortedBy { it.at }
        if (ahead.size < 3) return null
        if (ahead.first().at.isAfter(now.plusSeconds(15 * 60))) return null
        fun wet(s: Slot) = s.mm >= WET_MM
        fun minutes(s: Slot) = ((s.at.epochSecond - now.epochSecond) / 60).toInt().coerceAtLeast(0)
        val raining = wet(ahead.first())
        val peak = ahead.maxOf { it.mm } * 4
        return if (raining) {
            val dryAgain = ahead.drop(1).firstOrNull { !wet(it) }
            Outlook(ahead, true, null, dryAgain?.let(::minutes), peak)
        } else {
            val first = ahead.firstOrNull(::wet) ?: return Outlook(ahead, false, null, null, 0.0)
            val after = ahead.dropWhile { it !== first }.drop(1).firstOrNull { !wet(it) }
            Outlook(ahead, false, minutes(first), after?.let(::minutes), ahead.filter(::wet).maxOf { it.mm } * 4)
        }
    }
}
