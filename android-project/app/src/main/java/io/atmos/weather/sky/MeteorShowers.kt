package io.atmos.weather.sky

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 流星雨: the major annual showers (IMO working list). Each has a radiant — the point the meteors
 * seem to fly out from — its peak date and the days around it when it is active. Peak dates move by
 * about a day from year to year, so they are shown as approximate.
 */
internal class MeteorShower(
    val id: String, val name: String,
    val peakMonth: Int, val peakDay: Int,
    /** Days before and after the peak when the shower is active. */
    val before: Int, val after: Int,
    val raDeg: Double, val decDeg: Double,
    /** Zenithal hourly rate: meteors per hour at the peak under a perfect dark sky, radiant overhead. */
    val zhr: Int,
    val speedKmS: Int,
    val parent: String,
    /** How sharp the peak is (days for the rate to fall to about a third). */
    val width: Double,
) {
    /** J2000 unit vector of the radiant. */
    val xyz: FloatArray = StarSky.vec(raDeg, decDeg)
}

internal object MeteorShowers {
    val all = listOf(
        MeteorShower("QUA", "象限儀座流星雨", 1, 3, 6, 9, 230.0, 49.0, 110, 41, "小行星 2003 EH1", .6),
        MeteorShower("LYR", "天琴座流星雨", 4, 22, 8, 8, 271.0, 34.0, 18, 49, "柴契爾彗星", 1.0),
        MeteorShower("ETA", "寶瓶座η流星雨", 5, 6, 17, 22, 338.0, -1.0, 50, 66, "哈雷彗星", 4.0),
        MeteorShower("SDA", "南寶瓶座δ流星雨", 7, 31, 19, 23, 340.0, -16.0, 25, 41, "麥克霍茲彗星", 5.0),
        MeteorShower("CAP", "摩羯座α流星雨", 7, 30, 27, 16, 307.0, -10.0, 5, 23, "NEAT 彗星", 5.0),
        MeteorShower("PER", "英仙座流星雨", 8, 12, 26, 12, 48.0, 58.0, 100, 59, "斯威夫特－塔特爾彗星", 2.0),
        MeteorShower("DRA", "天龍座流星雨", 10, 8, 2, 2, 262.0, 54.0, 10, 20, "賈可比尼－津納彗星", .7),
        MeteorShower("ORI", "獵戶座流星雨", 10, 21, 19, 17, 95.0, 16.0, 20, 66, "哈雷彗星", 3.0),
        MeteorShower("STA", "南金牛座流星雨", 10, 10, 30, 41, 32.0, 9.0, 5, 27, "恩克彗星", 8.0),
        MeteorShower("NTA", "北金牛座流星雨", 11, 12, 23, 28, 58.0, 22.0, 5, 29, "恩克彗星", 8.0),
        MeteorShower("LEO", "獅子座流星雨", 11, 17, 11, 13, 152.0, 22.0, 15, 71, "坦普爾－塔特爾彗星", 1.5),
        MeteorShower("GEM", "雙子座流星雨", 12, 14, 10, 6, 112.0, 33.0, 150, 35, "小行星法厄同", 1.2),
        MeteorShower("URS", "小熊座流星雨", 12, 22, 5, 4, 217.0, 76.0, 10, 33, "塔特爾彗星", 1.0),
    )

    /** The peak nearest to [date] (this year's, last year's or next year's). */
    fun nearestPeak(s: MeteorShower, date: LocalDate): LocalDate =
        (date.year - 1..date.year + 1).map { LocalDate.of(it, s.peakMonth, s.peakDay) }
            .minBy { abs(ChronoUnit.DAYS.between(date, it)) }

    /** Days since the peak (negative before it), or null when the shower is not active on [date]. */
    fun daysFromPeak(s: MeteorShower, date: LocalDate): Int? {
        val d = ChronoUnit.DAYS.between(nearestPeak(s, date), date).toInt()
        return d.takeIf { it in -s.before..s.after }
    }

    fun active(date: LocalDate): List<MeteorShower> = all.filter { daysFromPeak(it, date) != null }

    /** The next peaks from [date] on, soonest first. */
    fun upcoming(date: LocalDate): List<Pair<MeteorShower, LocalDate>> = all.map { s ->
        val thisYear = LocalDate.of(date.year, s.peakMonth, s.peakDay)
        s to (if (thisYear.isBefore(date.minusDays(s.after.toLong()))) thisYear.plusYears(1) else thisYear)
    }.sortedBy { it.second }

    /**
     * About how many meteors an hour someone would see from here: the ZHR scaled by how high the
     * radiant is (none when it is below the horizon) and by how far from the peak it is. A dark sky
     * is assumed; city light and moonlight cut it further.
     */
    fun hourlyRate(s: MeteorShower, radiantAltDeg: Double, daysFromPeak: Int?): Int {
        if (daysFromPeak == null || radiantAltDeg <= 0) return 0
        val activity = exp(-abs(daysFromPeak) / s.width).coerceAtLeast(.04)
        return (s.zhr * activity * sin(Math.toRadians(radiantAltDeg))).roundToInt()
    }

    /** The galactic centre (Sagittarius A*), J2000: the brightest part of the Milky Way. */
    val galacticCentre: FloatArray = StarSky.vec(266.405, -28.936)

    fun localDate(at: Instant, zone: ZoneId = ZoneId.systemDefault()): LocalDate = at.atZone(zone).toLocalDate()
}
