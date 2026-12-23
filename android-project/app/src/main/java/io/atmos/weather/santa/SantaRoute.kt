package io.atmos.weather.santa

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Christmas Eve, worked out from the clock alone so everyone sees the same Santa:
 *
 * - From midnight on 24 December (the phone's own time) the tracker appears in 工具 and on the home page.
 * - At 09:00 UTC (17:00 in Taiwan) the sleigh leaves the North Pole.
 * - He reaches each place around its own midnight, starting where Christmas Day begins first
 *   (Kiritimati, UTC+14) and following midnight west around the world to American Samoa (UTC−11).
 * - After the last stop he flies home; an hour later (13:00 UTC on the 25th) the tracker disappears.
 */
object SantaRoute {
    data class Stop(val name: String, val lat: Double, val lon: Double, val offsetMin: Int, val weight: Double)

    /** Where he is and what he is doing at one moment. */
    data class Fix(
        val phase: Phase,
        val lat: Double, val lon: Double,
        /** Direction of travel in degrees clockwise from north. */
        val heading: Double,
        /** Index of the last stop reached (−1 before the first). */
        val lastStop: Int,
        /** True while he is on a roof at [lastStop] rather than flying to the next one. */
        val delivering: Boolean,
        val gifts: Long,
        val distanceKm: Double,
        val speedKmh: Double,
        val altitudeM: Int,
        /** When he reaches the next stop (or the pole), null when there is none. */
        val nextAt: Instant?,
    )

    enum class Phase { HIDDEN, PREPARING, FLYING, HOME }

    const val TOTAL_GIFTS = 8_100_000_000L
    const val POLE_LAT = 90.0

    /** Every stop in order, west after east, each zone visited just after its midnight. */
    val stops: List<Stop> = listOf(
        Stop("聖誕島", 1.87, -157.40, 840, .1),
        Stop("努庫阿洛法", -21.14, -175.20, 780, .1), Stop("阿皮亞", -13.83, -171.76, 780, .2),
        Stop("奧克蘭", -36.85, 174.76, 780, 2.0), Stop("威靈頓", -41.29, 174.78, 780, 1.0), Stop("基督城", -43.53, 172.64, 780, .6),
        Stop("蘇瓦", -18.14, 178.44, 720, .9),
        Stop("努美阿", -22.27, 166.46, 660, .3), Stop("雪梨", -33.87, 151.21, 660, 5.5), Stop("坎培拉", -35.28, 149.13, 660, .5),
        Stop("墨爾本", -37.81, 144.96, 660, 5.2), Stop("荷巴特", -42.88, 147.33, 660, .3),
        Stop("阿得雷德", -34.93, 138.60, 630, 1.4),
        Stop("布里斯本", -27.47, 153.03, 600, 2.6), Stop("關島", 13.44, 144.79, 600, .2), Stop("莫士比港", -9.44, 147.18, 600, 9.0),
        Stop("達爾文", -12.46, 130.84, 570, .2),
        Stop("札幌", 43.06, 141.35, 540, 6.0), Stop("仙台", 38.27, 140.87, 540, 5.0), Stop("東京", 35.68, 139.69, 540, 40.0),
        Stop("大阪", 34.69, 135.50, 540, 20.0), Stop("福岡", 33.59, 130.40, 540, 8.0), Stop("釜山", 35.18, 129.08, 540, 10.0),
        Stop("首爾", 37.57, 126.98, 540, 30.0),
        Stop("哈爾濱", 45.80, 126.60, 480, 10.0), Stop("北京", 39.90, 116.40, 480, 21.0), Stop("上海", 31.23, 121.47, 480, 25.0),
        Stop("臺北", 25.03, 121.56, 480, 7.0), Stop("花蓮", 23.99, 121.60, 480, .3), Stop("臺中", 24.15, 120.67, 480, 2.8),
        Stop("嘉義", 23.48, 120.45, 480, .8), Stop("臺南", 22.99, 120.21, 480, 1.9), Stop("高雄", 22.63, 120.30, 480, 2.7),
        Stop("馬尼拉", 14.60, 120.98, 480, 14.0), Stop("香港", 22.32, 114.17, 480, 7.5), Stop("澳門", 22.20, 113.54, 480, .7),
        Stop("廣州", 23.13, 113.26, 480, 19.0), Stop("成都", 30.67, 104.07, 480, 21.0), Stop("古晉", 1.55, 110.34, 480, .7),
        Stop("新加坡", 1.29, 103.85, 480, 5.9), Stop("吉隆坡", 3.14, 101.69, 480, 8.0), Stop("檳城", 5.41, 100.33, 480, 1.8),
        Stop("伯斯", -31.95, 115.86, 480, 2.1),
        Stop("河內", 21.03, 105.85, 420, 8.0), Stop("胡志明市", 10.82, 106.63, 420, 9.0), Stop("雅加達", -6.20, 106.85, 420, 11.0),
        Stop("曼谷", 13.76, 100.50, 420, 11.0),
        Stop("仰光", 16.84, 96.17, 390, 5.0),
        Stop("達卡", 23.81, 90.41, 360, 20.0),
        Stop("加德滿都", 27.72, 85.32, 345, 3.0),
        Stop("加爾各答", 22.57, 88.36, 330, 15.0), Stop("可倫坡", 6.93, 79.86, 330, 2.5), Stop("班加羅爾", 12.97, 77.59, 330, 12.0),
        Stop("新德里", 28.61, 77.21, 330, 30.0), Stop("孟買", 19.08, 72.88, 330, 21.0),
        Stop("馬列", 4.18, 73.51, 300, .2), Stop("喀拉蚩", 24.86, 67.00, 300, 16.0), Stop("塔什干", 41.30, 69.24, 300, 3.0),
        Stop("路易港", -20.16, 57.50, 240, 1.2), Stop("杜拜", 25.20, 55.27, 240, 3.5), Stop("巴庫", 40.41, 49.87, 240, 2.3),
        Stop("德黑蘭", 35.69, 51.39, 210, 9.0),
        Stop("杜哈", 25.29, 51.53, 180, 2.0), Stop("利雅德", 24.71, 46.68, 180, 7.0), Stop("奈洛比", -1.29, 36.82, 180, 5.0),
        Stop("伊斯坦堡", 41.01, 28.98, 180, 15.0), Stop("莫斯科", 55.76, 37.62, 180, 12.0),
        Stop("赫爾辛基", 60.17, 24.94, 120, 1.5), Stop("基輔", 50.45, 30.52, 120, 3.0), Stop("雅典", 37.98, 23.73, 120, 3.7),
        Stop("開羅", 30.04, 31.24, 120, 21.0), Stop("約翰尼斯堡", -26.20, 28.05, 120, 6.0), Stop("開普敦", -33.92, 18.42, 120, 4.6),
        Stop("斯德哥爾摩", 59.33, 18.07, 60, 2.4), Stop("柏林", 52.52, 13.40, 60, 3.7), Stop("維也納", 48.21, 16.37, 60, 2.0),
        Stop("羅馬", 41.90, 12.50, 60, 4.3), Stop("阿姆斯特丹", 52.37, 4.90, 60, 2.5), Stop("巴黎", 48.86, 2.35, 60, 11.0),
        Stop("馬德里", 40.42, -3.70, 60, 6.7), Stop("拉哥斯", 6.52, 3.38, 60, 15.0),
        Stop("倫敦", 51.51, -0.13, 0, 9.0), Stop("都柏林", 53.35, -6.26, 0, 1.4), Stop("雷克雅維克", 64.15, -21.94, 0, .2),
        Stop("里斯本", 38.72, -9.14, 0, 2.9), Stop("阿克拉", 5.60, -0.19, 0, 2.5),
        Stop("普拉亞", 14.93, -23.51, -60, .2),
        Stop("里約熱內盧", -22.91, -43.17, -180, 13.0), Stop("聖保羅", -23.55, -46.63, -180, 22.0),
        Stop("布宜諾斯艾利斯", -34.60, -58.38, -180, 15.0), Stop("聖地牙哥", -33.45, -70.67, -180, 7.0),
        Stop("聖約翰斯", 47.56, -52.71, -210, .2),
        Stop("哈利法克斯", 44.65, -63.58, -240, .4), Stop("聖胡安", 18.47, -66.11, -240, 2.0), Stop("卡拉卡斯", 10.48, -66.90, -240, 3.0),
        Stop("拉巴斯", -16.50, -68.15, -240, 2.0),
        Stop("波士頓", 42.36, -71.06, -300, 5.0), Stop("紐約", 40.71, -74.01, -300, 20.0), Stop("華盛頓", 38.91, -77.04, -300, 6.0),
        Stop("多倫多", 43.65, -79.38, -300, 6.5), Stop("邁阿密", 25.76, -80.19, -300, 6.0), Stop("哈瓦那", 23.11, -82.37, -300, 2.0),
        Stop("波哥大", 4.71, -74.07, -300, 11.0), Stop("利馬", -12.05, -77.04, -300, 11.0),
        Stop("溫尼伯", 49.90, -97.14, -360, .8), Stop("芝加哥", 41.88, -87.63, -360, 9.5), Stop("休士頓", 29.76, -95.37, -360, 7.0),
        Stop("瓜地馬拉市", 14.63, -90.51, -360, 3.0), Stop("墨西哥城", 19.43, -99.13, -360, 22.0),
        Stop("卡加利", 51.05, -114.07, -420, 1.5), Stop("丹佛", 39.74, -104.99, -420, 3.0), Stop("鳳凰城", 33.45, -112.07, -420, 5.0),
        Stop("溫哥華", 49.28, -123.12, -480, 2.6), Stop("西雅圖", 47.61, -122.33, -480, 4.0), Stop("舊金山", 37.77, -122.42, -480, 7.5),
        Stop("洛杉磯", 34.05, -118.24, -480, 13.0),
        Stop("安克拉治", 61.22, -149.90, -540, .4),
        Stop("帕皮提", -17.53, -149.57, -600, .2), Stop("檀香山", 21.31, -157.86, -600, 1.0),
        Stop("帕果帕果", -14.28, -170.70, -660, .05),
    )

    private val totalWeight = stops.sumOf { it.weight }
    private val giftsBefore: DoubleArray = DoubleArray(stops.size + 1).also { a -> for (i in stops.indices) a[i + 1] = a[i] + stops[i].weight }

    fun year(now: Instant): Int = now.atZone(ZoneOffset.UTC).year
    fun takeoff(year: Int): Instant = LocalDate.of(year, 12, 24).atTime(9, 0).toInstant(ZoneOffset.UTC)
    /** Back at the pole after the last stop. */
    fun landing(year: Int): Instant = LocalDate.of(year, 12, 25).atTime(12, 30).toInstant(ZoneOffset.UTC)
    /** The tracker leaves the app half an hour after he is home. */
    fun hideAt(year: Int): Instant = LocalDate.of(year, 12, 25).atTime(13, 0).toInstant(ZoneOffset.UTC)
    /** Midnight on Christmas Eve where the phone is: when the tracker first appears. */
    fun showFrom(year: Int, zone: ZoneId): Instant = LocalDate.of(year, 12, 24).atStartOfDay(zone).toInstant()

    fun visible(now: Instant, zone: ZoneId): Boolean {
        val y = year(now)
        return !now.isBefore(showFrom(y, zone)) && now.isBefore(hideAt(y))
    }

    /** When he reaches each stop this year. */
    fun arrivals(year: Int): List<Instant> {
        val christmas = LocalDate.of(year, 12, 25).atStartOfDay().toInstant(ZoneOffset.UTC)
        val out = ArrayList<Instant>(stops.size)
        var i = 0
        while (i < stops.size) {
            val offset = stops[i].offsetMin
            var j = i; while (j < stops.size && stops[j].offsetMin == offset) j++
            // Midnight in this zone, and the next zone's midnight (or an hour later for the last).
            val start = christmas.minusSeconds(offset * 60L)
            val nextOffset = if (j < stops.size) stops[j].offsetMin else offset - 60
            val slot = (offset - nextOffset) * 60L
            val n = j - i
            for (k in 0 until n) out += start.plusSeconds(slot * k / n)
            i = j
        }
        return out
    }

    private val arrivalCache = HashMap<Int, List<Instant>>()
    private fun arrivalsCached(year: Int) = synchronized(arrivalCache) { arrivalCache.getOrPut(year) { arrivals(year) } }

    /** Where Santa is at [now]. */
    fun fix(now: Instant, zone: ZoneId = ZoneOffset.UTC): Fix {
        val y = year(now)
        if (!visible(now, zone) && now.isBefore(showFrom(y, zone))) return Fix(Phase.HIDDEN, POLE_LAT, 0.0, 0.0, -1, false, 0, .0, .0, 0, null)
        if (!now.isBefore(hideAt(y))) return Fix(Phase.HIDDEN, POLE_LAT, 0.0, 0.0, stops.lastIndex, false, TOTAL_GIFTS, totalDistance(), .0, 0, null)
        val arrive = arrivalsCached(y)
        val off = takeoff(y)
        if (now.isBefore(off)) return Fix(Phase.PREPARING, POLE_LAT, 0.0, 180.0, -1, false, 0, .0, .0, 0, off)
        val land = landing(y)
        if (!now.isBefore(land)) return Fix(Phase.HOME, POLE_LAT, 0.0, 0.0, stops.lastIndex, false, TOTAL_GIFTS, totalDistance(), .0, 0, null)
        // Pole → first stop.
        if (now.isBefore(arrive[0])) {
            val f = frac(off, arrive[0], now)
            val (la, lo) = slerp(POLE_LAT, 0.0, stops[0].lat, stops[0].lon, f)
            val d = km(POLE_LAT, 0.0, stops[0].lat, stops[0].lon)
            return Fix(Phase.FLYING, la, lo, bearing(la, lo, stops[0].lat, stops[0].lon), -1, false, 0, d * f,
                d / hours(off, arrive[0]), cruise(f), arrive[0])
        }
        var i = arrive.indexOfLast { !it.isAfter(now) }
        val s = stops[i]
        val nextAt = if (i + 1 < stops.size) arrive[i + 1] else land
        val (nLat, nLon) = if (i + 1 < stops.size) stops[i + 1].lat to stops[i + 1].lon else POLE_LAT to 0.0
        val gap = (nextAt.epochSecond - arrive[i].epochSecond).coerceAtLeast(1)
        // On the roof for a little under half the gap (at most six minutes), then on the way.
        val dwell = min(gap * .45, 360.0)
        val t = (now.toEpochMilli() - arrive[i].toEpochMilli()) / 1000.0
        val legKm = km(s.lat, s.lon, nLat, nLon)
        val before = distanceTo(i)
        val giftsHere = s.weight / totalWeight * TOTAL_GIFTS
        val giftsSoFar = giftsBefore[i] / totalWeight * TOTAL_GIFTS
        if (t < dwell) {
            return Fix(Phase.FLYING, s.lat, s.lon, bearing(s.lat, s.lon, nLat, nLon), i, true,
                (giftsSoFar + giftsHere * (t / dwell)).toLong(), before, .0, 0, nextAt)
        }
        val f = ((t - dwell) / (gap - dwell)).coerceIn(0.0, 1.0)
        val (la, lo) = slerp(s.lat, s.lon, nLat, nLon, f)
        val speed = legKm / ((gap - dwell) / 3600.0)
        return Fix(Phase.FLYING, la, lo, bearing(la, lo, nLat, nLon), i, false, (giftsSoFar + giftsHere).toLong(),
            before + legKm * f, speed, cruise(f), nextAt)
    }

    /** A gentle climb out of each stop, cruising height in the middle of the leg and a glide down. */
    private fun cruise(f: Double): Int {
        val edge = min(f, 1 - f).coerceAtLeast(0.0)
        return (10_600 * min(1.0, edge / .18)).toInt() / 10 * 10
    }

    private fun distanceTo(i: Int): Double {
        var d = km(POLE_LAT, 0.0, stops[0].lat, stops[0].lon)
        for (k in 0 until i) d += km(stops[k].lat, stops[k].lon, stops[k + 1].lat, stops[k + 1].lon)
        return d
    }
    fun totalDistance(): Double = distanceTo(stops.lastIndex) + km(stops.last().lat, stops.last().lon, POLE_LAT, 0.0)

    /**
     * When he reaches the person: the stop nearest to them in their own time zone, or otherwise
     * a few minutes after their own midnight. Null when they are far from every stop and zone.
     */
    fun arrivalFor(lat: Double, lon: Double, zone: ZoneId, year: Int): Pair<Instant, String?> {
        val arrive = arrivalsCached(year)
        val offset = zone.rules.getOffset(LocalDate.of(year, 12, 25).atStartOfDay().toInstant(ZoneOffset.UTC)).totalSeconds / 60
        val inZone = stops.indices.filter { stops[it].offsetMin == offset }
        val nearest = inZone.minByOrNull { km(lat, lon, stops[it].lat, stops[it].lon) }
        if (nearest != null && km(lat, lon, stops[nearest].lat, stops[nearest].lon) < 400) return arrive[nearest] to stops[nearest].name
        if (nearest != null) return arrive[nearest] to null
        return LocalDate.of(year, 12, 25).atStartOfDay(zone).toInstant().plusSeconds(15 * 60) to null
    }

    // --- spherical helpers ---
    private fun rad(d: Double) = d * PI / 180
    private fun deg(r: Double) = r * 180 / PI
    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val a = sin(rad(lat2 - lat1) / 2).let { it * it } + cos(rad(lat1)) * cos(rad(lat2)) * sin(rad(lon2 - lon1) / 2).let { it * it }
        return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
    fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val y = sin(rad(lon2 - lon1)) * cos(rad(lat2))
        val x = cos(rad(lat1)) * sin(rad(lat2)) - sin(rad(lat1)) * cos(rad(lat2)) * cos(rad(lon2 - lon1))
        return (deg(atan2(y, x)) + 360) % 360
    }
    /** The point a fraction [f] of the way along the great circle between two places. */
    fun slerp(lat1: Double, lon1: Double, lat2: Double, lon2: Double, f: Double): Pair<Double, Double> {
        val p1 = vec(lat1, lon1); val p2 = vec(lat2, lon2)
        val dot = (p1[0] * p2[0] + p1[1] * p2[1] + p1[2] * p2[2]).coerceIn(-1.0, 1.0)
        val w = acos(dot)
        if (w < 1e-9) return lat1 to lon1
        val a = sin((1 - f) * w) / sin(w); val b = sin(f * w) / sin(w)
        val x = a * p1[0] + b * p2[0]; val y = a * p1[1] + b * p2[1]; val z = a * p1[2] + b * p2[2]
        return deg(asin(z.coerceIn(-1.0, 1.0))) to deg(atan2(y, x))
    }
    private fun vec(lat: Double, lon: Double) = doubleArrayOf(cos(rad(lat)) * cos(rad(lon)), cos(rad(lat)) * sin(rad(lon)), sin(rad(lat)))
    private fun frac(a: Instant, b: Instant, now: Instant) =
        ((now.toEpochMilli() - a.toEpochMilli()).toDouble() / max(1L, b.toEpochMilli() - a.toEpochMilli())).coerceIn(0.0, 1.0)
    private fun hours(a: Instant, b: Instant) = max(1L, b.epochSecond - a.epochSecond) / 3600.0
}
