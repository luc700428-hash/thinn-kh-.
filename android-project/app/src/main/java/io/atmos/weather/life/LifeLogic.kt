package io.atmos.weather.life

import io.atmos.weather.domain.model.HourlyWeather
import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 氣壓變化與身體不適. Weather-sensitive headaches, joint pain and asthma follow how fast the air
 * pressure falls rather than how low it is. From an hourly pressure series (past day and the next
 * two) this finds the steepest fall in any 3-hour and any 24-hour window ahead and grades it.
 * The grades follow the thresholds commonly used by weather-pain apps: a fall of about 1 hPa an
 * hour, or 6 hPa in a day, is felt by many sensitive people.
 */
object PressurePain {
    data class Point(val at: Instant, val hpa: Double)
    enum class Level(val label: String, val advice: String) {
        CALM("氣壓平穩", "氣壓變化小，頭痛、關節不適的機率低。"),
        WATCH("稍有變化", "氣壓開始下降，容易頭痛的人可以先多休息、補充水分。"),
        ALERT("注意", "氣壓明顯下降，偏頭痛、關節或舊傷可能不舒服，常用的藥物可以先準備好。"),
        WARNING("警戒", "氣壓急降，頭痛、關節痛的風險高；氣喘或舊傷容易發作的人請預先準備，避免勞累。")
    }
    data class Outlook(
        val level: Level,
        /** Steepest 3-hour fall ahead, hPa (positive = falling). */
        val drop3h: Double,
        /** Largest fall within 24 hours ahead, hPa. */
        val drop24h: Double,
        /** When the steepest fall happens (its end). */
        val worstAt: Instant?,
        /** When the pressure stops falling (the trough), if within the series. */
        val bottomAt: Instant?,
        val now: Double?,
        /** The hourly series from 12 hours ago to 36 hours ahead, for the chart. */
        val series: List<Point>,
    )

    fun grade(drop3h: Double, drop24h: Double): Level = when {
        drop3h >= 3.0 || drop24h >= 10.0 -> Level.WARNING
        drop3h >= 2.0 || drop24h >= 6.0 -> Level.ALERT
        drop3h >= 1.0 || drop24h >= 3.5 -> Level.WATCH
        else -> Level.CALM
    }

    fun assess(points: List<Point>, now: Instant = Instant.now()): Outlook? {
        val series = points.filter { it.hpa.isFinite() && it.hpa in 850.0..1090.0 }.sortedBy { it.at }.distinctBy { it.at }
        if (series.size < 6) return null
        val ahead = series.filter { !it.at.isBefore(now.minusSeconds(3600)) && !it.at.isAfter(now.plus(Duration.ofHours(24))) }
        if (ahead.size < 4) return null
        var worst3 = 0.0; var worstAt: Instant? = null
        for (i in ahead.indices) for (j in i + 1 until ahead.size) {
            val hours = Duration.between(ahead[i].at, ahead[j].at).toMinutes() / 60.0
            if (hours > 3.01) break
            val fall = ahead[i].hpa - ahead[j].hpa
            if (fall > worst3) { worst3 = fall; worstAt = ahead[j].at }
        }
        // Largest fall from any point to any later point within the next 24 hours.
        var peak = ahead.first().hpa; var worst24 = 0.0
        for (p in ahead) { peak = maxOf(peak, p.hpa); worst24 = maxOf(worst24, peak - p.hpa) }
        val nowHpa = series.minByOrNull { abs(Duration.between(it.at, now).seconds) }?.hpa
        // The trough after the steepest fall: where the pressure turns back up.
        val bottomAt = worstAt?.let { w ->
            val after = series.filter { !it.at.isBefore(w) }
            after.zipWithNext().firstOrNull { (a, b) -> b.hpa > a.hpa + .05 }?.first?.at
        }
        val chart = series.filter { !it.at.isBefore(now.minus(Duration.ofHours(12))) && !it.at.isAfter(now.plus(Duration.ofHours(36))) }
        return Outlook(grade(worst3, worst24), worst3, worst24, worstAt, bottomAt, nowHpa, chart)
    }
}

/**
 * The one-glance briefing on top of the weather page: two plain sentences that combine rain,
 * temperature swing, air, warnings and pressure, so the whole day is decided in three seconds.
 */
object DailyDigest {
    data class Inputs(
        val weather: WeatherSnapshot,
        val warnings: List<String> = emptyList(),
        val pressure: PressurePain.Level? = null,
        val closures: List<String> = emptyList(),
        val comfortBiasC: Double = 0.0,
        /** Rain due within two hours, real heat, a big change from yesterday: said first. */
        val notes: List<String> = emptyList(),
    )

    fun build(input: Inputs, now: Instant = Instant.now(), zone: ZoneId = ZoneId.of("Asia/Taipei")): String {
        val w = input.weather
        val local = now.atZone(zone)
        val evening = local.hour >= 18
        val day = if (evening) local.toLocalDate().plusDays(1) else local.toLocalDate()
        val from = if (evening) day.atTime(6, 0).atZone(zone).toInstant() else now
        val to = day.atTime(22, 0).atZone(zone).toInstant()
        val hours = w.hourly.filter { !it.at.isBefore(from) && it.at.isBefore(to) }.sortedBy { it.at }
        val temps = hours.mapNotNull { it.temperatureC } + if (evening) emptyList() else listOf(w.temperatureC)
        val low = temps.minOrNull(); val high = temps.maxOrNull()
        val wet = hours.firstOrNull { (it.precipitationProbabilityPct ?: 0) >= 50 }
        val maxPop = hours.mapNotNull { it.precipitationProbabilityPct }.maxOrNull()
        val whenWord = if (evening) "明天" else "今天"
        // One thought per line (今日重點 shows them as separate lines): range and feel, rain,
        // what to wear, wind, then warnings, air, sun and pressure.
        val lines = mutableListOf<String>()
        lines += buildString {
            append(whenWord)
            if (low != null && high != null) append(" ${io.atmos.weather.ui.Temp.span(low, high)}°")
            if (!evening) {
                append("，現在 ${io.atmos.weather.ui.Temp.of(w.temperatureC)}°")
                w.feelsLikeC?.takeIf { kotlin.math.abs(it - w.temperatureC) >= 2 }?.let { append("，體感 ${io.atmos.weather.ui.Temp.of(it)}°") }
            }
            append("。")
        }
        // 今日重點 says how to get ready; the exact times live in 接下來 (rain by the hour, sunrise,
        // sunset), so the two cards never repeat each other.
        lines += when {
            wet != null -> "${partOfDay(wet.at, zone, evening)}可能下雨，出門帶傘。"
            maxPop != null && maxPop >= 30 -> "降雨機率最高 $maxPop%，備把折傘。"
            else -> "大致不會下雨。"
        }
        if (low != null && high != null && high - low >= 8) lines += "早晚溫差 ${io.atmos.weather.ui.Temp.gap((high - low))}°，多帶件外套。"
        else if (low != null) {
            val felt = low + input.comfortBiasC
            if (felt < 16) lines += "偏涼，記得保暖。" else if ((high ?: low) + input.comfortBiasC >= 32) lines += "炎熱，注意補水。"
        }
        val gust = (listOfNotNull(w.windGustKmh) + hours.mapNotNull { it.windKmh?.times(1.5) }).maxOrNull()  // gusts run about 1.5× the mean wind
        gust?.takeIf { it >= 40 }?.let { lines += "陣風最強約 ${it.roundToInt()} km/h，騎車與高處留意。" }
        val extras = mutableListOf<String>()
        extras += input.notes
        input.closures.firstOrNull()?.let { extras += it }
        input.warnings.take(2).forEach { extras += it }
        input.pressure?.takeIf { it >= PressurePain.Level.ALERT }?.let { extras += "氣壓明顯下降，容易頭痛的人留意" }
        extras.take(4).forEach { lines += it.trimEnd('。') + "。" }
        // The day at a glance, always: air, sun and UV, and how damp it feels.
        w.usAqi?.let { a ->
            lines += when {
                a > 100 -> "空氣品質不佳（AQI $a），敏感族群戴口罩。"
                a > 50 -> "空氣普通（AQI $a）。"
                else -> "空氣良好（AQI $a）。"
            }
        }
        if (!evening) (hours.mapNotNull { it.uvIndex } + listOfNotNull(w.currentUv)).maxOrNull()?.let { uv ->
            val u = uv.roundToInt()
            lines += when { u >= 8 -> "紫外線最高 $u，中午避免曝曬。"; u >= 6 -> "紫外線最高 $u，外出擦防曬。"; u >= 3 -> "紫外線最高 $u。"; else -> null } ?: return@let
        }
        w.humidityPct?.let { h -> if (h >= 85) lines += "濕度 $h%，體感悶濕。" else if (h <= 40) lines += "濕度 $h%，空氣乾燥，記得補水。" }
        if (extras.isEmpty() && input.pressure != null && input.pressure < PressurePain.Level.ALERT) lines += "沒有警特報，氣壓也平穩。"
        return lines.joinToString("\n")
    }

    /** "今天下午" / "明天早上": the part of the day, without the clock time. */
    private fun partOfDay(at: Instant, zone: ZoneId, evening: Boolean): String {
        val h = at.atZone(zone).hour
        return (if (evening) "明天" else "") + when (h) { in 0..5 -> "凌晨"; in 6..10 -> "早上"; 11, 12 -> "中午"; in 13..17 -> "午後"; else -> "晚上" }
    }

    private fun clock(at: Instant, zone: ZoneId): String {
        val t = at.atZone(zone)
        val part = when (t.hour) { in 0..5 -> "凌晨"; in 6..10 -> "早上"; 11, 12 -> "中午"; in 13..17 -> "下午"; else -> "晚上" }
        val h = if (t.hour > 12) t.hour - 12 else t.hour
        return "$part $h 點"
    }
}

/**
 * 個人化體感校準. Each 偏冷 / 偏熱 tap moves the person's bias half a degree (at most ±2 °C); a
 * 剛好 tap pulls it a quarter back toward zero. The bias shifts clothing and comfort advice only;
 * it never changes a measured or forecast value.
 */
object ComfortCalibration {
    enum class Feeling(val label: String) { COLD("偏冷"), JUST_RIGHT("剛好"), HOT("偏熱") }
    const val LIMIT = 2.0
    fun next(bias: Double, feeling: Feeling): Double = when (feeling) {
        // Feeling cold means the day feels colder to them than the number says.
        Feeling.COLD -> bias - .5
        Feeling.HOT -> bias + .5
        Feeling.JUST_RIGHT -> bias * .75
    }.coerceIn(-LIMIT, LIMIT).let { (it * 4).roundToInt() / 4.0 }

    fun describe(bias: Double): String = when {
        bias <= -.25 -> "你比一般人怕冷約 ${"%.1f".format(java.util.Locale.US, if (io.atmos.weather.ui.Temp.fahrenheit) -bias * 1.8 else -bias)}°，建議已自動多加一層"
        bias >= .25 -> "你比一般人怕熱約 ${"%.1f".format(java.util.Locale.US, if (io.atmos.weather.ui.Temp.fahrenheit) bias * 1.8 else bias)}°，建議已自動穿少一點"
        else -> "你的體感接近一般人，建議照標準給"
    }
}


/**
 * 家人天氣關懷: people whose weather the user looks after, with a relation label. The worker
 * tells the user when their place faces heavy rain, a warning, a sharp cold drop or great heat.
 */
object FamilyCare {
    val relations = listOf("爸媽", "伴侶", "孩子", "家人", "朋友")
    data class Person(val id: String, val relation: String, val nickname: String, val place: String, val lat: Double, val lon: Double)
    data class Concern(val key: String, val title: String, val detail: String)

    fun concerns(p: Person, w: WeatherSnapshot, warnings: List<String>, now: Instant = Instant.now(), zone: ZoneId = ZoneId.of("Asia/Taipei")): List<Concern> {
        val out = mutableListOf<Concern>()
        val who = p.nickname.ifBlank { p.relation }
        val today = now.atZone(zone).toLocalDate()
        fun dayTemps(d: LocalDate) = w.hourly.filter { it.at.atZone(zone).toLocalDate() == d }.mapNotNull { it.temperatureC }
        val todayLow = (dayTemps(today) + listOfNotNull(w.minTempC)).minOrNull()
        val tomorrow = dayTemps(today.plusDays(1))
        val tomorrowLow = (tomorrow + w.daily.filter { it.date == today.plusDays(1) }.mapNotNull { it.lowC }).minOrNull()
        val tomorrowHigh = (tomorrow + w.daily.filter { it.date == today.plusDays(1) }.mapNotNull { it.highC }).maxOrNull()
        warnings.firstOrNull { it.contains("豪雨") || it.contains("大雨") || it.contains("颱風") || it.contains("強風") || it.contains("低溫") }?.let {
            out += Concern("warn:$it", "${who}那裡有$it", "${p.place}目前有$it，傳個訊息關心一下吧。")
        }
        if (todayLow != null && tomorrowLow != null && todayLow - tomorrowLow >= 8)
            out += Concern("cold:${today.plusDays(1)}", "${who}那裡明天驟降 ${io.atmos.weather.ui.Temp.gap((todayLow - tomorrowLow))}°",
                "${p.place}明天最低約 ${io.atmos.weather.ui.Temp.of(tomorrowLow)}°，比今天低 ${io.atmos.weather.ui.Temp.gap((todayLow - tomorrowLow))}°，提醒多穿一點。")
        else if (tomorrowLow != null && tomorrowLow <= 10)
            out += Concern("chill:${today.plusDays(1)}", "${who}那裡明天很冷", "${p.place}明天最低約 ${io.atmos.weather.ui.Temp.of(tomorrowLow)}°，記得保暖。")
        if (tomorrowHigh != null && tomorrowHigh >= 35)
            out += Concern("heat:${today.plusDays(1)}", "${who}那裡明天高溫 ${io.atmos.weather.ui.Temp.of(tomorrowHigh)}°", "${p.place}明天很熱，提醒多喝水、避開中午外出。")
        val heavy = w.hourly.filter { it.at.isAfter(now) && it.at.isBefore(now.plus(Duration.ofHours(24))) }
            .firstOrNull { (it.precipitationProbabilityPct ?: 0) >= 80 }
        if (heavy != null && out.none { it.key.startsWith("warn") })
            out += Concern("rain:${heavy.at.atZone(zone).toLocalDate()}", "${who}那裡可能下大雨",
                "${p.place}${heavy.at.atZone(zone).hour} 點前後降雨機率 ${heavy.precipitationProbabilityPct}%，提醒帶傘。")
        return out
    }

    /** The words on the care card sent to them. */
    fun careMessage(p: Person, w: WeatherSnapshot, concern: Concern?): String {
        val who = p.nickname.ifBlank { p.relation }
        val body = concern?.detail ?: "${p.place}現在 ${io.atmos.weather.ui.Temp.of(w.temperatureC)}°" +
            (w.nextHourRainProbabilityPct?.let { "，降雨機率 $it%" } ?: "") + "。"
        return "$who，$body 照顧好自己 ❤"
    }
}

/** Hourly helpers shared by the features. */
internal fun List<HourlyWeather>.nearest(at: Instant): HourlyWeather? =
    minByOrNull { abs(Duration.between(it.at, at).seconds) }?.takeIf { abs(Duration.between(it.at, at).toHours()) <= 2 }
