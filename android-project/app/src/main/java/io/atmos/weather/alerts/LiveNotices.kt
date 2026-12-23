package io.atmos.weather.alerts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.atmos.weather.comfort.RainSoon
import java.time.Duration
import java.time.Instant

/**
 * 即時通知: what is happening, or about to, where you are, each with when it starts and ends.
 *
 * - 即時降雨 from the 15-minute rain forecast: starts in N minutes, lasts M minutes.
 * - The CWA hazards issued for your county (豪雨、大雨、雷雨、強風、低溫…), with their official
 *   issue, start and end times and the first sentence of the official text.
 */
object LiveNotices {
    enum class Kind { RAIN, STORM, WIND, COLD, HEAT, FOG, TYPHOON, CLOSURE, AIR, UV, OTHER }

    data class Notice(
        val id: String,
        val kind: Kind,
        val title: String,
        val sentence: String,
        val issuedAt: Instant,
        val startsAt: Instant,
        /** Null when the end is not known yet (rain lasting past the two-hour forecast). */
        val endsAt: Instant?,
        /** The CWA hazard title, so its card can open the official warning page. */
        val hazardTitle: String? = null,
        /** The 15-minute rain amounts, for the precipitation chart. */
        val slots: List<RainSoon.Slot> = emptyList(),
        /** r120: a nearby rain gauge measured this rain (so the card does not say it is only a forecast). */
        val measured: Boolean = false,
        /** r121: a band of rain the gauges watched move this way (第一波、第二波…). */
        val approaching: Boolean = false,
        /** 26.1.006: when the radar picture was taken that this rests on; null where only a forecast speaks. */
        val radarAt: Instant? = null,
        /** The chance (%) that it rains right here, where it is known. */
        val chance: Int? = null,
        /** Rain close by, or only forecast: said as such, never as 「正在下雨」. */
        val unsure: Boolean = false,
        /** The person said it themselves. */
        val told: Boolean = false,
    ) {
        fun started(now: Instant) = !now.isBefore(startsAt)
        fun over(now: Instant) = endsAt?.let { !now.isBefore(it) } ?: false
    }

    /** The county hazards last fetched by the weather page (kept here so every screen sees them). */
    var hazards by mutableStateOf<List<CwaCountyHazard>>(emptyList())
    /** 26.1.006: what the person sees at this moment, rain or none (set by the weather page). */
    var reportRain: ((Boolean) -> Unit)? = null
    /** Opens the official warning page for a hazard (set by the weather page). */
    var openHazard: (String) -> Unit = {}
    /** A notification asked to open the page. */
    var openRequested by mutableStateOf(false)

    /** Issued by the authorities (CWA warnings, typhoon, closures), not read from the forecast by us. */
    fun official(n: Notice): Boolean = n.kind == Kind.TYPHOON || n.kind == Kind.CLOSURE || n.hazardTitle != null ||
        n.id.startsWith("bulletin") || n.id.startsWith("cwa-") || n.title.endsWith("特報") || "警報" in n.title

    fun kindOf(phenomenon: String): Kind = when {
        listOf("雷").any { it in phenomenon } -> Kind.STORM
        listOf("雨").any { it in phenomenon } -> Kind.RAIN
        listOf("風", "浪").any { it in phenomenon } -> Kind.WIND
        listOf("低溫", "寒").any { it in phenomenon } -> Kind.COLD
        listOf("高溫", "熱").any { it in phenomenon } -> Kind.HEAT
        listOf("霧").any { it in phenomenon } -> Kind.FOG
        else -> Kind.OTHER
    }

    /** 即時降雨 from the minute forecast, or null when the next two hours stay dry. */
    fun rain(outlook: RainSoon.Outlook?, issuedAt: Instant, now: Instant): Notice? {
        val o = outlook?.takeIf { !it.dry } ?: return null
        // r125: rain that is falling started before this reading. Stamped exactly "now", the card
        // read 「1 分鐘後開始下雨」 under 「正在下雨」 whenever the page's clock was a moment behind.
        val start = if (o.rainingNow) now.minusSeconds(15 * 60) else now.plus(Duration.ofMinutes((o.startsInMin ?: 0).toLong()))
        val end = o.stopsInMin?.let { now.plus(Duration.ofMinutes(it.toLong())) }
        // The big line already says when; the sentence says how hard and for how long.
        val strength = when { o.peakMmPerHour >= 15 -> "大雨"; o.peakMmPerHour >= 4 -> "明顯的雨"; o.peakMmPerHour >= 1 -> "小雨"; else -> "零星小雨" }
        if (o.guess || o.maybe) return Notice("rain", Kind.RAIN, "即時降雨",
            if (o.guess) "只有天氣預報這樣說，雷達和雨量站還沒有量到" else "這裡可能飄幾滴，機率 ${o.chance ?: 40}%",
            issuedAt, now.minusSeconds(60), now.plus(Duration.ofMinutes(30)), slots = o.slots, radarAt = o.radarAt, chance = o.chance, unsure = true)
        val lasting = when {
            o.radarAt != null && o.stopUnknown -> "還看不出什麼時候停"
            o.radarAt != null && !o.rainingNow -> "機率 ${o.chance ?: 50}%"
            o.waveLed -> "雨帶正朝你這裡移動"
            o.stopUnknown -> "預報還看不出什麼時候停"
            o.stopsInMin == null -> "兩小時內不會停"
            else -> "預計持續約 ${(((o.stopsInMin - (o.startsInMin ?: 0)) + 2) / 5 * 5).coerceAtLeast(5)} 分鐘"
        }
        // r121: with more bands on the way, this first lot of rain is 第一波.
        val title = (if (o.rainingNow) "正在下雨" else "即時降雨") + if (o.laterWaves.any { it.first == 2 }) " · 第一波" else ""
        return Notice("rain", Kind.RAIN, title, "$strength，$lasting", issuedAt, start, end, slots = o.slots,
            measured = o.rainingNow && o.observed?.raining == true, approaching = o.waveLed,
            radarAt = listOfNotNull(o.fastAt, o.radarAt).maxOrNull(), chance = o.chance, told = o.told && o.rainingNow)
    }

    /** r121: one card for each further band of rain on its way (第二波、第三波…), each with its own times. */
    fun waves(outlook: RainSoon.Outlook?, issuedAt: Instant, now: Instant): List<Notice> =
        outlook?.laterWaves.orEmpty().map { (n, a) ->
            val strength = when { a.mmPerHour >= 15 -> "大雨"; a.mmPerHour >= 4 -> "明顯的雨"; a.mmPerHour >= 1 -> "小雨"; else -> "零星小雨" }
            Notice("rain-wave-$n", Kind.RAIN, "即時降雨 · ${RainSoon.waveName(n)}", "$strength，雨帶正朝你這裡移動", issuedAt,
                now.plus(Duration.ofMinutes(a.minutes.toLong())), a.untilMinutes?.let { now.plus(Duration.ofMinutes(it.toLong())) },
                approaching = true)
        }

    /** The first sentence of the official text that matches this hazard, when there is one. */
    fun officialSentence(h: CwaCountyHazard, bulletins: List<CwaBulletin>, now: Instant): String {
        val text = bulletins.filter { !it.cancelled && it.expiresAt?.isAfter(now) != false }
            .firstOrNull { b -> h.phenomenon.isNotBlank() && (h.phenomenon in b.title || h.phenomenon in b.text) }?.text
        val sentence = text?.let { clean(it) }
        return sentence ?: when (kindOf(h.phenomenon)) {
            Kind.STORM -> "注意雷擊、強陣風與短時強降雨，在外請躲到室內。"
            Kind.RAIN -> "注意局部大雨與積淹水，避免前往山區與低窪地區。"
            Kind.WIND -> "注意強陣風，固定戶外物品，避免海邊活動。"
            Kind.COLD -> "注意低溫，加強保暖，留意長者與幼兒。"
            Kind.HEAT -> "注意高溫，避免長時間曝曬並多補充水分。"
            Kind.FOG -> "注意能見度不佳，開車放慢速度、開啟霧燈。"
            else -> "請留意中央氣象署公告。"
        }
    }

    fun severe(hazards: List<CwaCountyHazard>, bulletins: List<CwaBulletin>, now: Instant): List<Notice> =
        hazards.filter { now.isBefore(it.expiresAt) }.map { h ->
            Notice("cwa-${h.title}", kindOf(h.phenomenon), h.title, officialSentence(h, bulletins, now),
                h.issuedAt, h.startsAt, h.expiresAt, hazardTitle = h.title)
        }

    /**
     * The first real sentence of an official text, tidied: no 「一、概述：」 numbering, no dangling
     * 「、」 before the full stop, and at most about sixty characters, cut at a comma.
     */
    fun clean(text: String): String? {
        val flat = text.replace(Regex("\\s+"), "")
        val first = flat.split('。').map { it.replace(Regex("^[（(]?[一二三四五六七八九十0-9]+[、.．)）][^：:，,]{0,8}[：:]"), "") }
            .firstOrNull { it.length >= 8 } ?: return null
        var s = first.trimEnd('、', '，', ',', '；', ' ')
        if (s.length > 60) {
            val cut = s.take(60).lastIndexOfAny(charArrayOf('，', '、', '；'))
            s = (if (cut >= 20) s.take(cut) else s.take(58)).trimEnd('、', '，', '；') + "…"
            return s
        }
        return "$s。"
    }

    /** CWA bulletins (大雷雨即時訊息 and others) naming your county that the county hazards do not already cover. */
    fun bulletins(list: List<CwaBulletin>, county: String?, covered: List<Notice>, now: Instant): List<Notice> {
        val c = county?.replace('臺', '台')?.takeIf { it.isNotBlank() } ?: return emptyList()
        return list.filter { b -> b.available(now) && (b.areas.any { it.replace('臺', '台').contains(c) || c.contains(it.replace('臺', '台')) } || c in b.text.replace('臺', '台')) }
            .filterNot { b -> covered.any { n -> n.title.isNotBlank() && (n.title in b.title || b.title.contains(n.title.take(2))) } }
            .filterNot { b -> listOf("颱風", "海嘯", "地震").any { it in b.title } }
            .take(3).map { b ->
                val first = clean(b.text) ?: "請留意中央氣象署公告。"
                Notice("bulletin-${b.title}", kindOf(b.title), b.title.take(24), first, b.issuedAt, b.startsAt ?: b.issuedAt, b.expiresAt, hazardTitle = b.title)
            }
    }

    /** A typhoon warning that reaches you: land warning for your county, or a sea warning. */
    fun typhoon(w: io.atmos.weather.typhoon.VerifiedTyphoonWarning?, county: String?): Notice? {
        w ?: return null
        val land = w.localLandWarning(county)
        if (w.level == io.atmos.weather.typhoon.TyphoonWarningLevel.LAND && !land) return null
        val title = "${w.name}颱風" + if (land) "陸上警報" else "海上警報"
        val sentence = if (land) "你所在的縣市已列入警戒，避免非必要外出，固定門窗與陽台物品。"
            else "避免前往海邊、港口與海上活動，留意是否發布陸上警報。"
        return Notice("typhoon", Kind.TYPHOON, title, sentence, w.issuedAt, w.issuedAt, null, hazardTitle = w.title)
    }

    /** Work and school closures announced for your county today. */
    fun closures(list: List<String>, now: Instant, zone: java.time.ZoneId): List<Notice> {
        val day = now.atZone(zone).toLocalDate()
        return list.take(2).mapIndexed { i, text ->
            Notice("closure-$i", Kind.CLOSURE, "停班停課", text, now, day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant())
        }
    }

    /**
     * What the forecast itself says is coming in the next 24 hours, when no official notice covers
     * it already: very strong UV, dangerous heat, strong wind, snow or ice, and poor air right now.
     */
    fun fromForecast(w: io.atmos.weather.domain.model.WeatherSnapshot, now: Instant, covered: Set<Kind>): List<Notice> {
        val hours = w.hourly.filter { !it.at.isBefore(now.minusSeconds(3600)) && it.at.isBefore(now.plusSeconds(24 * 3600)) }.sortedBy { it.at }
        fun window(id: String, kind: Kind, title: String, sentence: String, test: (io.atmos.weather.domain.model.HourlyWeather) -> Boolean): Notice? {
            if (kind in covered) return null
            val first = hours.indexOfFirst(test).takeIf { it >= 0 } ?: return null
            var last = first; while (last + 1 < hours.size && test(hours[last + 1])) last++
            val start = maxOf(hours[first].at, now.minusSeconds(0)).let { if (hours[first].at.isBefore(now)) now else hours[first].at }
            return Notice(id, kind, title, sentence, w.fetchedAt, start, hours[last].at.plusSeconds(3600))
        }
        val out = listOfNotNull(
            window("uv", Kind.UV, "紫外線過量", "中午前後紫外線很強，避免曝曬，出門記得防曬。") { (it.uvIndex ?: 0.0) >= 8.0 },
            window("heat", Kind.HEAT, "熱傷害警戒", "避免正午曝曬，戶外工作每小時休息，多補充水分。") { (io.atmos.weather.insights.HeatStress.of(it) ?: 0.0) >= 31.0 },
            window("wind", Kind.WIND, "強風", "注意強陣風，固定戶外物品，避免海邊活動。") { (it.windKmh ?: 0.0) >= 50.0 },
            window("ice", Kind.COLD, "可能下雪或結冰", "路面可能結冰濕滑，開車與走路都要小心。") {
                io.atmos.weather.domain.model.PrecipitationKind.of(it).icy && (it.temperatureC ?: 99.0) <= 4.0 &&
                    ((it.precipitationProbabilityPct ?: 0) >= 30 || (it.snowfallCm ?: 0.0) > 0.0)
            },
        ).toMutableList()
        w.usAqi?.takeIf { it > 100 && Kind.AIR !in covered }?.let {
            out += Notice("air", Kind.AIR, "空氣品質不良", "敏感族群減少戶外活動，外出記得戴口罩。", w.fetchedAt, now, null)
        }
        return out
    }

    /** Everything, the most pressing first: already happening, then soonest to start. */
    fun all(rain: Notice?, severe: List<Notice>, now: Instant): List<Notice> =
        (listOfNotNull(rain) + severe).filterNot { it.over(now) }
            .sortedWith(compareBy<Notice>({ !it.started(now) }, { it.startsAt }))

    /** 「25 分鐘後開始」、「98 分鐘後結束」、「進行中」. */
    fun countdown(n: Notice, now: Instant): String {
        fun span(d: Duration): String {
            val m = ((d.seconds + 59) / 60).coerceAtLeast(1)
            return if (m < 120) "$m 分鐘" else "${m / 60} 小時" + if (m % 60 >= 10) " ${m % 60} 分" else ""
        }
        return when {
            !n.started(now) -> "${span(Duration.between(now, n.startsAt))}後開始"
            n.endsAt != null -> "${span(Duration.between(now, n.endsAt))}後結束"
            else -> "進行中"
        }
    }

    /** The big line of a card: 「25 分鐘後開始下雨」、「正在下雨」、「98 分鐘後結束」, or the title itself. */
    fun headline(n: Notice, now: Instant): String = when {
        n.kind == Kind.RAIN && n.unsure -> if (n.radarAt != null) "附近有雨" else "可能有雨"
        n.kind == Kind.RAIN && n.radarAt != null && !n.started(now) -> countdown(n, now).removeSuffix("開始") + "可能下雨"
        !n.started(now) -> countdown(n, now) + if (n.kind == Kind.RAIN) "下雨" else ""
        n.kind == Kind.RAIN -> "正在下雨"
        n.endsAt != null -> countdown(n, now)
        else -> n.title
    }

    /** The length between start and end, like 「20 分鐘」 or 「2 小時」. */
    fun length(n: Notice): String? {
        val end = n.endsAt ?: return null
        val m = Duration.between(n.startsAt, end).toMinutes().coerceAtLeast(1)
        return when {
            m < 60 -> "$m 分鐘"
            m % 60 == 0L && m < 72 * 60 -> "${m / 60} 小時"
            m < 3 * 60 -> "${m / 60} 小時 ${m % 60} 分"
            m < 72 * 60 -> "${m / 60} 小時"
            else -> "${(m + 720) / 1440} 天"
        }
    }
}
