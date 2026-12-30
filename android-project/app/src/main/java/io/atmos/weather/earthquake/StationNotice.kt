package io.atmos.weather.earthquake

import android.content.Context
import io.atmos.weather.ui.I18n
import io.atmos.weather.ui.hanScript
import java.util.Locale

/** The township a station stands in, by the number the provider gives with it. Never guessed from the nearest name. */
internal object StationAreas {
    private class Area(val county: String, val town: String, val latin: String, val simplified: String)
    @Volatile private var all: Map<String, Area>? = null
    private fun parse(text: String) = text.lineSequence().map { it.split('\t') }.filter { it.size >= 5 }.associate { it[0] to Area(it[1], it[2], it[3], it[4]) }
    /** 「臺南永康」 as one speaks, short enough for one line: 「臺南北區」 keeps its 區, 花蓮縣花蓮市 is 「花蓮市」. */
    internal fun spoken(county: String, town: String): String { val a = county.dropLast(1); val b = if (town.length > 2) town.dropLast(1) else town; return if (a == b) town else a + b }
    /** 「臺南永康」, or in Latin letters 「Yongkang, Tainan City」 for those who do not read Han. */
    private fun of(c: Context, code: String?): Area? = if (code == null) null else (all ?: runCatching { parse(c.assets.open("locations/station_areas.tsv").bufferedReader().use { it.readText() }) }.getOrDefault(emptyMap()).also { if (it.isNotEmpty()) all = it })[code]
    /** 「臺南市」 */
    fun county(c: Context, code: String?): String? = of(c, code)?.county
    fun name(c: Context, code: String?): String? { val a = of(c, code) ?: return null
        return if (I18n.current == I18n.Lang.ZH_CN) a.simplified.let { spoken(it.take(3), it.drop(3)) } else if (I18n.current.hanScript() || a.latin.isEmpty()) spoken(a.county, a.town) else a.latin + ", " + I18n.t(a.county) }
}

/** What the reminder of a station says: how strongly it shook and where first, so that a narrow screen never cuts it off. */
internal object StationNotice {
    class Words(val title: String, val detail: String)
    fun of(t: StationDetectionGate.Trigger, place: String?): Words {
        val level = t.intensity?.let(SeismicLiveIntensity::grade)?.takeIf { it != "0" }; val gal = t.pgaGal?.let { if (it < 10) "%.1f".format(Locale.ROOT, it) else "%.0f".format(Locale.ROOT, it) }
        val shaking = when { level == null -> "加速度 $gal gal"; level.length > 1 -> "震度 $level"; else -> "震度 $level 級" }
        val title = shaking + " · " + if (place != null) "${place}測站" else "測站 ${t.stationId}"
        val which = listOfNotNull(if (place != null) "測站 ${t.stationId}" else null, if (level != null && gal != null) "加速度 $gal gal" else null).joinToString(" · ")
        return Words(title, listOf(which, "ExpTech 第三方測站，不是官方警報").filter { it.isNotEmpty() }.joinToString("\n")) }
}
