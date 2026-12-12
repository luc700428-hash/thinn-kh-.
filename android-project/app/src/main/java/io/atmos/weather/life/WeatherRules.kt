package io.atmos.weather.life

import io.atmos.weather.domain.model.WeatherSnapshot
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 自訂天氣規則 — a weather "Shortcuts": WHEN (a time on chosen weekdays, or watching around the
 * clock) · IF (any number of conditions over a chosen stretch of time, all or any of them) ·
 * THEN (one or more actions). Everything is optional beyond one condition, and every rule saved
 * by earlier versions reads back unchanged (the new fields all have defaults).
 */
object WeatherRules {
    /** Which stretch of the forecast a condition looks at. */
    enum class Period(val label: String) {
        TODAY("今天"), TOMORROW("明天"), WEEKEND("這個週末"),
        NOW("現在"), NEXT_3H("未來 3 小時"), NEXT_6H("未來 6 小時"), NEXT_12H("未來 12 小時"), NEXT_24H("未來 24 小時"),
        TONIGHT("今晚"), TOMORROW_MORNING("明天早上"), NEXT_7_DAYS("未來 7 天")
    }

    /** What is measured; [min]..[max] with [steps] stops for the editor's slider, [start] for a new condition. */
    enum class Metric(val label: String, val unit: String, val min: Float, val max: Float, val steps: Int, val start: Double, val group: String) {
        RAIN("降雨機率", "%", 0f, 100f, 19, 30.0, "雨"),
        HIGH("最高溫", "°", -5f, 42f, 46, 30.0, "溫度"),
        LOW("最低溫", "°", -5f, 35f, 39, 15.0, "溫度"),
        WIND("風力", "級", 0f, 12f, 11, 4.0, "風"),
        UV("紫外線", "", 0f, 12f, 11, 6.0, "陽光"),
        AQI("空氣品質 AQI", "", 0f, 300f, 29, 100.0, "空氣"),
        TEMP("氣溫", "°", -5f, 42f, 46, 25.0, "溫度"),
        FEELS_HIGH("最高體感", "°", -5f, 48f, 52, 34.0, "溫度"),
        FEELS_LOW("最低體感", "°", -10f, 35f, 44, 12.0, "溫度"),
        SWING("溫差", "°", 0f, 20f, 19, 8.0, "溫度"),
        COOLING("比今天降溫", "°", 0f, 15f, 14, 5.0, "溫度"),
        WARMING("比今天升溫", "°", 0f, 15f, 14, 5.0, "溫度"),
        HUMIDITY("濕度", "%", 0f, 100f, 19, 85.0, "空氣"),
        RAIN_HOURS("可能下雨時數", "小時", 0f, 24f, 23, 3.0, "雨"),
        SNOW("降雪機率", "%", 0f, 100f, 19, 30.0, "雨"),
        THUNDER("雷雨時數", "小時", 0f, 12f, 11, 1.0, "雨"),
        WIND_KMH("風速", "km/h", 0f, 100f, 19, 30.0, "風")
    }

    enum class Op(val label: String) { BELOW("低於"), ABOVE("高於"), AT_MOST("不超過"), AT_LEAST("至少"), BETWEEN("介於"), OUTSIDE("不在") }

    /** [value2] is the upper end for 介於／不在. */
    data class Condition(val metric: Metric, val op: Op, val value: Double, val value2: Double = value + 10.0)

    enum class Match(val label: String) { ALL("全部成立"), ANY("任一成立") }

    /** 定時: check at [Rule.hour]:[Rule.minute]. 隨時留意: check every hour and say it the moment it becomes true. */
    enum class Trigger(val label: String) { SCHEDULE("定時檢查"), WATCH("隨時留意") }

    /** What happens when the rule fires; more than one may be chosen. */
    enum class Action(val label: String) {
        NOTIFY("通知"), SPEAK("語音朗讀"), ALARM("響鈴"), VIBRATE("強烈震動"), WIDGET("小工具顯示"), LIVE("狀態通知")
    }

    /** What a tap on the rule's notification opens. */
    enum class Open(val label: String) { APP("天氣首頁"), RADAR("雷達回波"), ALERTS("警特報"), HOURLY("逐時預報") }

    data class Rule(
        val id: String,
        val name: String,
        val weekdays: Int,
        val hour: Int,
        val minute: Int,
        val period: Period,
        val conditions: List<Condition>,
        val message: String,
        val enabled: Boolean = true,
        val match: Match = Match.ALL,
        val trigger: Trigger = Trigger.SCHEDULE,
        val actions: Set<Action> = setOf(Action.NOTIFY),
        val open: Open = Open.APP,
        /** Hours of the day the hourly data is read in (default daytime 6–21). */
        val fromHour: Int = 6,
        val toHour: Int = 21,
        /** 隨時留意: at most once every this many hours. */
        val cooldownHours: Int = 6,
        /** 隨時留意: stay quiet between these hours (both -1: never quiet). */
        val quietFrom: Int = 23,
        val quietTo: Int = 7,
        /** An emoji shown on the rule and in the notification title. */
        val icon: String = "",
    )

    /** Beaufort force from km/h (the CWA uses Beaufort for wind). */
    fun beaufort(kmh: Double): Int {
        val ms = kmh / 3.6
        val limits = doubleArrayOf(.3, 1.6, 3.4, 5.5, 8.0, 10.8, 13.9, 17.2, 20.8, 24.5, 28.5, 32.7)
        return limits.indexOfFirst { ms < it }.let { if (it < 0) 12 else it }
    }

    fun days(period: Period, today: LocalDate): List<LocalDate> = when (period) {
        Period.TODAY, Period.NOW, Period.NEXT_3H, Period.NEXT_6H, Period.TONIGHT -> listOf(today)
        Period.TOMORROW, Period.TOMORROW_MORNING -> listOf(today.plusDays(1))
        Period.NEXT_12H, Period.NEXT_24H -> listOf(today, today.plusDays(1))
        Period.NEXT_7_DAYS -> (0L..6L).map { today.plusDays(it) }
        Period.WEEKEND -> {
            val sat = generateSequence(today) { it.plusDays(1) }.first { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
            if (sat.dayOfWeek == DayOfWeek.SUNDAY) listOf(sat) else listOf(sat, sat.plusDays(1))
        }
    }

    /** The hourly entries a [period] covers at [now]. */
    private fun hours(w: WeatherSnapshot, period: Period, today: LocalDate, zone: ZoneId, now: Instant, from: Int, to: Int) = w.hourly.filter { h ->
        val t = h.at.atZone(zone); val hr = t.hour
        fun inside(fromH: Int, toH: Int) = if (fromH <= toH) hr in fromH..toH else hr >= fromH || hr <= toH
        when (period) {
            Period.NOW -> !h.at.isBefore(now.minusSeconds(1800)) && h.at.isBefore(now.plusSeconds(3600))
            Period.NEXT_3H -> !h.at.isBefore(now.minusSeconds(1800)) && h.at.isBefore(now.plusSeconds(3 * 3600))
            Period.NEXT_6H -> !h.at.isBefore(now.minusSeconds(1800)) && h.at.isBefore(now.plusSeconds(6 * 3600))
            Period.NEXT_12H -> !h.at.isBefore(now.minusSeconds(1800)) && h.at.isBefore(now.plusSeconds(12 * 3600))
            Period.NEXT_24H -> !h.at.isBefore(now.minusSeconds(1800)) && h.at.isBefore(now.plusSeconds(24 * 3600))
            Period.TONIGHT -> t.toLocalDate() == today && hr >= 18 || t.toLocalDate() == today.plusDays(1) && hr < 6
            Period.TOMORROW_MORNING -> t.toLocalDate() == today.plusDays(1) && hr in 5..11
            else -> t.toLocalDate() in days(period, today) && inside(from, to)
        }
    }

    private fun hourly(period: Period) = period in setOf(Period.NOW, Period.NEXT_3H, Period.NEXT_6H, Period.NEXT_12H, Period.NEXT_24H, Period.TONIGHT, Period.TOMORROW_MORNING)

    /** The value of [metric] over the [period] (the worst case), or null when the forecast does not cover it. */
    fun value(w: WeatherSnapshot, metric: Metric, period: Period, today: LocalDate, zone: ZoneId, now: Instant = Instant.now(), from: Int = 6, to: Int = 21): Double? {
        val hours = hours(w, period, today, zone, now, from, to)
        val dates = days(period, today)
        val daily = if (hourly(period)) emptyList() else w.daily.filter { it.date in dates }
        fun todayLowHigh(): Pair<Double?, Double?> {
            val th = w.hourly.filter { it.at.atZone(zone).toLocalDate() == today }.mapNotNull { it.temperatureC }
            val d = w.daily.firstOrNull { it.date == today }
            return (d?.lowC ?: th.minOrNull()) to (d?.highC ?: th.maxOrNull())
        }
        return when (metric) {
            Metric.RAIN -> (hours.mapNotNull { it.precipitationProbabilityPct } + daily.mapNotNull { it.precipitationProbabilityPct }).maxOrNull()?.toDouble()
            Metric.HIGH -> (hours.mapNotNull { it.temperatureC } + daily.mapNotNull { it.highC }).maxOrNull()
            Metric.LOW -> (hours.mapNotNull { it.temperatureC } + daily.mapNotNull { it.lowC }).minOrNull()
            Metric.TEMP -> if (period == Period.NOW) w.temperatureC else hours.mapNotNull { it.temperatureC }.takeIf { it.isNotEmpty() }?.average()
            Metric.FEELS_HIGH -> (hours.mapNotNull { it.feelsLikeC } + listOfNotNull(if (period == Period.NOW) w.feelsLikeC else null)).maxOrNull()
            Metric.FEELS_LOW -> (hours.mapNotNull { it.feelsLikeC } + listOfNotNull(if (period == Period.NOW) w.feelsLikeC else null)).minOrNull()
            Metric.SWING -> { val t = hours.mapNotNull { it.temperatureC } + daily.flatMap { listOfNotNull(it.highC, it.lowC) }; if (t.size < 2) null else t.max() - t.min() }
            Metric.COOLING -> { val (_, hi) = todayLowHigh(); val t = (hours.mapNotNull { it.temperatureC } + daily.mapNotNull { it.highC }).maxOrNull()
                if (hi == null || t == null || dates == listOf(today)) null else (hi - t).coerceAtLeast(0.0) }
            Metric.WARMING -> { val (_, hi) = todayLowHigh(); val t = (hours.mapNotNull { it.temperatureC } + daily.mapNotNull { it.highC }).maxOrNull()
                if (hi == null || t == null || dates == listOf(today)) null else (t - hi).coerceAtLeast(0.0) }
            Metric.HUMIDITY -> (hours.mapNotNull { it.humidityPct } + listOfNotNull(if (period == Period.NOW) w.humidityPct else null)).maxOrNull()?.toDouble()
            Metric.RAIN_HOURS -> hours.takeIf { it.isNotEmpty() }?.count { (it.precipitationProbabilityPct ?: 0) >= 50 }?.toDouble()
            Metric.SNOW -> hours.mapNotNull { it.snowfallProbabilityPct }.maxOrNull()?.toDouble()
            Metric.THUNDER -> hours.takeIf { it.isNotEmpty() }?.count { (it.weatherCode ?: 0) in 95..99 }?.toDouble()
            Metric.WIND -> hours.mapNotNull { it.windKmh }.maxOrNull()?.let { beaufort(it).toDouble() }
            Metric.WIND_KMH -> (hours.mapNotNull { it.windKmh } + listOfNotNull(if (period == Period.NOW) w.windKmh else null)).maxOrNull()
            Metric.UV -> hours.mapNotNull { it.uvIndex }.maxOrNull()
            Metric.AQI -> if (dates.contains(today)) w.usAqi?.toDouble() else null
        }
    }

    /** Kept for earlier callers: the value over whole [days]. */
    fun value(w: WeatherSnapshot, metric: Metric, days: List<LocalDate>, zone: ZoneId): Double? =
        value(w, metric, if (days.size > 1) Period.WEEKEND else Period.TODAY, days.first(), zone)

    fun holds(c: Condition, v: Double): Boolean {
        val lo = minOf(c.value, c.value2); val hi = maxOf(c.value, c.value2)
        return when (c.op) {
            Op.BELOW -> v < c.value; Op.ABOVE -> v > c.value
            Op.AT_MOST -> v <= c.value; Op.AT_LEAST -> v >= c.value
            Op.BETWEEN -> v in lo..hi; Op.OUTSIDE -> v < lo || v > hi
        }
    }

    data class Verdict(val fires: Boolean, val explanation: String)

    fun evaluate(rule: Rule, w: WeatherSnapshot, today: LocalDate, zone: ZoneId, now: Instant = Instant.now()): Verdict {
        val parts = rule.conditions.map { c ->
            val v = value(w, c.metric, rule.period, today, zone, now, rule.fromHour, rule.toHour)
            Triple(c, v, v != null && holds(c, v))
        }
        val text = parts.joinToString("、") { (c, v, ok) -> "${if (ok) "✓" else "✗"} ${c.metric.label} ${v?.let { shown(c.metric, it) + c.metric.unit } ?: "無資料"}" }
        val fires = parts.isNotEmpty() && if (rule.match == Match.ALL) parts.all { it.third } else parts.any { it.third }
        return Verdict(fires, "${rule.period.label}：$text")
    }

    fun conditionText(c: Condition) = when (c.op) {
        Op.BETWEEN, Op.OUTSIDE -> "${c.metric.label}${c.op.label} ${shown(c.metric, minOf(c.value, c.value2))}–${shown(c.metric, maxOf(c.value, c.value2))}${c.metric.unit}"
        else -> "${c.metric.label}${c.op.label} ${shown(c.metric, c.value)}${c.metric.unit}"
    }

    /** A rule's number as shown: temperatures in the chosen unit (differences without the offset). */
    fun shown(m: Metric, v: Double): String = when {
        m.unit != "°" -> fmt(v)
        m == Metric.SWING || m == Metric.COOLING || m == Metric.WARMING -> io.atmos.weather.ui.Temp.gap(v).toString()
        else -> io.atmos.weather.ui.Temp.of(v).toString()
    }
    fun fmt(v: Double) = if (abs(v - v.roundToInt()) < .05) "${v.roundToInt()}" else "%.1f".format(java.util.Locale.US, v)

    /** Is [hour] inside the rule's quiet hours? */
    fun quiet(r: Rule, hour: Int): Boolean {
        if (r.quietFrom < 0 || r.quietTo < 0 || r.quietFrom == r.quietTo) return false
        return if (r.quietFrom < r.quietTo) hour in r.quietFrom until r.quietTo else hour >= r.quietFrom || hour < r.quietTo
    }

    /** Ready-made rules people can add with one tap. */
    fun templates(): List<Rule> = listOf(
        Rule("tpl-wash", "適合洗車／露營", 1 shl 4, 20, 0, Period.WEEKEND,
            listOf(Condition(Metric.RAIN, Op.BELOW, 20.0), Condition(Metric.WIND, Op.BELOW, 3.0)), "週末好天氣，適合洗車或露營", icon = "🚗"),
        Rule("tpl-laundry", "明天適合晾衣服", 127, 21, 0, Period.TOMORROW,
            listOf(Condition(Metric.RAIN, Op.BELOW, 20.0)), "明天降雨機率低，衣服可以拿出去晾", icon = "👕"),
        Rule("tpl-cold", "明天變冷提醒", 127, 21, 30, Period.TOMORROW,
            listOf(Condition(Metric.LOW, Op.BELOW, 14.0)), "明天最低溫偏低，記得多穿一件", icon = "🧥"),
        Rule("tpl-run", "晨跑空氣好", 31, 6, 0, Period.TODAY,
            listOf(Condition(Metric.AQI, Op.BELOW, 51.0), Condition(Metric.RAIN, Op.BELOW, 30.0)), "空氣好又不太會下雨，適合出門晨跑", icon = "🏃"),
        Rule("tpl-umbrella", "快下雨了", 127, 0, 0, Period.NEXT_3H,
            listOf(Condition(Metric.RAIN, Op.AT_LEAST, 60.0)), "接下來 3 小時很可能下雨，出門帶傘",
            trigger = Trigger.WATCH, actions = setOf(Action.NOTIFY, Action.WIDGET), open = Open.RADAR, cooldownHours = 4, icon = "☔"),
        Rule("tpl-drop", "明天大降溫", 127, 20, 0, Period.TOMORROW,
            listOf(Condition(Metric.COOLING, Op.AT_LEAST, 6.0)), "明天比今天冷很多，準備外套", actions = setOf(Action.NOTIFY, Action.SPEAK), icon = "🥶"),
        Rule("tpl-heat", "高溫要補水", 127, 0, 0, Period.NEXT_6H,
            listOf(Condition(Metric.FEELS_HIGH, Op.AT_LEAST, 36.0)), "體感很熱，多喝水、避開中午曝曬",
            trigger = Trigger.WATCH, cooldownHours = 12, icon = "🥵"),
        Rule("tpl-storm", "雷雨警戒", 127, 0, 0, Period.NEXT_3H,
            listOf(Condition(Metric.THUNDER, Op.AT_LEAST, 1.0), Condition(Metric.RAIN, Op.AT_LEAST, 70.0)), "可能有雷雨，戶外活動請找地方避雨",
            match = Match.ANY, trigger = Trigger.WATCH, actions = setOf(Action.NOTIFY, Action.VIBRATE, Action.LIVE), open = Open.RADAR, cooldownHours = 3, icon = "⛈️"),
        Rule("tpl-dry", "適合曬棉被", 1 shl 5 or (1 shl 6), 8, 0, Period.TODAY,
            listOf(Condition(Metric.RAIN, Op.BELOW, 10.0), Condition(Metric.HUMIDITY, Op.BELOW, 70.0), Condition(Metric.UV, Op.AT_LEAST, 5.0)),
            "今天乾爽又有太陽，棉被拿出來曬", icon = "☀️"),
        Rule("tpl-bike", "通勤騎車舒適", 31, 7, 0, Period.NEXT_3H,
            listOf(Condition(Metric.RAIN, Op.BELOW, 30.0), Condition(Metric.WIND, Op.AT_MOST, 4.0), Condition(Metric.TEMP, Op.BETWEEN, 15.0, 30.0)),
            "通勤時段天氣舒適，適合騎車", icon = "🚲"),
    )
}
