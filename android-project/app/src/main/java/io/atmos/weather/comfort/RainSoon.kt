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
    }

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
            val at = runCatching { LocalDateTime.parse(times.getString(i)).atZone(ZoneId.of("GMT")).toInstant() }.getOrNull() ?: return@mapNotNull null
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
    /** The home card, 今日概況 and 即時通知 ask at once: one download serves them for five minutes. */
    suspend fun fetch(lat: Double, lon: Double): List<Slot>? {
        val key = "%.2f,%.2f".format(java.util.Locale.US, lat, lon)
        cached?.let { (k, at, slots) -> if (k == key && System.currentTimeMillis() - at < 5 * 60_000L) return slots }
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
    data class Outlook(val slots: List<Slot>, val rainingNow: Boolean, val startsInMin: Int?, val stopsInMin: Int?, val peakMmPerHour: Double) {
        val dry get() = !rainingNow && startsInMin == null
        fun sentence(): String {
            fun strength(mmh: Double) = when { mmh >= 15 -> "大雨"; mmh >= 4 -> "明顯的雨"; mmh >= 1 -> "小雨"; else -> "零星小雨" }
            val horizon = slots.lastOrNull()?.let { java.time.Duration.between(slots.first().at, it.at).toMinutes() } ?: 0
            return when {
                dry -> "接下來兩小時不會下雨"
                rainingNow && stopsInMin != null -> "正在下${strength(peakMmPerHour)}，約 ${roundTo5(stopsInMin)} 分鐘後停"
                rainingNow -> "正在下${strength(peakMmPerHour)}，接下來兩小時都會持續"
                stopsInMin != null -> "約 ${roundTo5(startsInMin!!)} 分鐘後開始下${strength(peakMmPerHour)}，持續約 ${roundTo5(stopsInMin - startsInMin)} 分鐘"
                else -> "約 ${roundTo5(startsInMin!!)} 分鐘後開始下${strength(peakMmPerHour)}" + (if (horizon > 0) "，之後持續一陣子" else "")
            }
        }
        private fun roundTo5(m: Int) = ((m + 2) / 5 * 5).coerceAtLeast(5)
    }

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
