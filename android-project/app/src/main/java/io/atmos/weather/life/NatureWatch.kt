package io.atmos.weather.life

import io.atmos.weather.domain.model.WeatherCity
import io.atmos.weather.ocean.MarineSnapshot
import io.atmos.weather.sky.MeteorShowers
import io.atmos.weather.sky.SkyEphemeris
import io.atmos.weather.sky.StarSky
import io.atmos.weather.snow.PeakSnow
import io.atmos.weather.ui.Temp
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.game.say
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/**
 * What the high mountains, the sky and the sea hold ready (r166): snow within a day, the moon as it comes up in the evening,
 * the night of a meteor shower, high waves off the coast. Each has a switch at the foot of its page, off until it is wanted,
 * and is told once.
 */
internal object NatureWatch {
    /** [key]: told once under this name. */
    class News(val key: String, val id: Int, val title: String, val text: String)
    const val SNOW = "snow"; const val MOON = "moon"; const val METEORS = "meteors"; const val WAVES = "waves"
    /** The chance of snow and the height of the waves from which on one wants to know. */
    const val LIKELY = 40; const val HIGH = 2.5

    fun snow(peaks: List<PeakSnow>, today: LocalDate): News? {
        val p = peaks.filter { it.snow >= LIKELY }.maxByOrNull { it.snow } ?: return null
        return News("$SNOW:$today", 39901, say("{a}可能下雪", "a" to trd(p.peak.label)), say("24 小時內降雪機率最高 {n}%，最低 {t}°", "n" to p.snow, "t" to Temp.of(p.low)))
    }

    /** In the evening, up to an hour before it rises, when at least half of it is lit. */
    fun moon(city: WeatherCity, now: Instant, zone: ZoneId): News? {
        val at = now.atZone(zone); if (at.hour !in 16..22) return null
        val rise = runCatching { SkyEphemeris.day(city, at.toLocalDate(), zone).moonrise }.getOrNull() ?: return null
        if (ChronoUnit.MINUTES.between(at, rise) !in 0..65) return null
        val p = SkyEphemeris.position(city, rise); if (p.fraction < .5) return null
        return News("$MOON:${at.toLocalDate()}", 39902, say("月亮 {t} 升起", "t" to "%02d:%02d".format(Locale.ROOT, rise.hour, rise.minute)), say("從{a}方升起，亮面 {n}%", "a" to trd(StarSky.compass(p.moonAzimuth)), "n" to (p.fraction * 100).roundToInt()))
    }

    /** On the day of the peak, from five in the afternoon on; the small showers are left out. */
    fun meteors(now: Instant, zone: ZoneId): News? {
        val at = now.atZone(zone); if (at.hour !in 17..22) return null
        val s = MeteorShowers.all.filter { it.zhr >= 15 && MeteorShowers.nearestPeak(it, at.toLocalDate()) == at.toLocalDate() }.maxByOrNull { it.zhr } ?: return null
        return News("$METEORS:${s.id}:${at.year}", 39903, say("今晚是{a}的高峰", "a" to trd(s.name)), say("天空夠暗時，每小時最多約 {n} 顆", "n" to s.zhr))
    }

    fun waves(sea: MarineSnapshot, now: Instant, today: LocalDate): News? {
        val most = sea.hours.filter { it.at >= now.minusSeconds(3600) && it.at <= now.plusSeconds(86_400) }.mapNotNull { it.waveHeight }.maxOrNull() ?: return null
        if (most < HIGH) return null
        return News("$WAVES:$today", 39904, say("{a}有大浪", "a" to trd(sea.place.name)), say("24 小時內最高 {n} 公尺，先別靠近海邊", "n" to "%.1f".format(Locale.ROOT, most)))
    }
}
