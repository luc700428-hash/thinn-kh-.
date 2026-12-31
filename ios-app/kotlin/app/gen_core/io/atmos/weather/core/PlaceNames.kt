package io.atmos.weather.core

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * How places are named, on Android and iPhone alike: always「台灣」, never a spurious province or
 * country title; Hong Kong and Macau by their own name; 新疆 and 西藏 without a country prefix.
 */
object PlaceNames {
    /** Simplified → Traditional before cleaning (each app plugs in its own, language-aware). */
    var traditional: (String) -> String = { HanChars.traditional(it) }

    internal fun twoDecimals(v: Double): String {
        val n = (abs(v) * 100).roundToLong()
        val s = "${n / 100}.${(n % 100).toString().padStart(2, '0')}"
        return if (v < 0 && n != 0L) "-$s" else s
    }

    private val unwanted = Regex("(?i)(Taiwan\\s*[,，(（]?\\s*(?:(?:Province|Republic)\\s*(?:of\\s*)?)?China(?:\\s*[)）])?|Republic\\s+of\\s+China(?:\\s*[(（]?\\s*Taiwan\\s*[)）]?)?|China\\s*[,，/-]?\\s*Taiwan|Chinese\\s+Taipei|Taiwan\\s+Province|Province\\s+of\\s+Taiwan|中[國国]\\s*[,，·/（(-]?\\s*[台臺][灣湾](?:省|地[區区])?(?:\\s*[)）])?|[台臺][灣湾]\\s*[,，(（]\\s*中[國国](?:\\s*[)）])?|中[華华]\\s*[台臺]北|中[華华]民[國国]\\s*[(（]?\\s*[台臺][灣湾]?\\s*[)）]?|中[華华]民[國国]|[台臺][灣湾]省|中[國国][台臺]北|\\bTaiwan\\b)")
    fun isTaiwan(countryCode: String?, countryName: String?): Boolean =
        countryCode?.uppercase() in setOf("TW","TWN","TPE") ||
            countryName?.trim()?.uppercase() in setOf("TW","TWN","TPE") ||
            countryName?.let(::clean)?.contains("台灣") == true

    /**
     * Hong Kong and Macau are named on their own (never 中國香港 / 香港特別行政區 / Hong Kong SAR,
     * China); for 新疆 and 西藏 the country prefix and the "autonomous region" title are left out.
     */
    private val regionTitles = listOf(
        Regex("中[國国]\\s*[·,，/-]?\\s*(?=香港|澳[門门]|新疆|西藏)") to "",
        Regex("(?i)(?:People'?s\\s+Republic\\s+of\\s+)?China\\s*[·,/-]\\s*(?=Hong\\s*Kong|Maca[uo]|Xinjiang|Tibet)") to "",
        Regex("中[華华]人民共和[國国]\\s*[·,，/-]?\\s*(?=香港|澳[門门]|新疆|西藏)") to "",
        Regex("(香港|澳[門门])(?:特[別别]行政[區区])") to "$1",
        Regex("(?i)(Hong\\s*Kong|Maca[uo])(?:\\s+S\\.?A\\.?R\\.?)?(?:\\s*[,，(（]\\s*China\\s*[)）]?)") to "$1",
        Regex("(?i)(Hong\\s*Kong|Maca[uo])\\s+S\\.?A\\.?R\\.?\\b") to "$1",
        Regex("新疆(?:維吾爾|维吾尔)?自治[區区]") to "新疆",
        Regex("西藏自治[區区]") to "西藏",
        Regex("(?i)Xinjiang(?:\\s+Uyghur|\\s+Uygur)?\\s+Autonomous\\s+Region") to "Xinjiang",
        Regex("(?i)Tibet(?:an)?\\s+Autonomous\\s+Region") to "Tibet",
    )
    private val ownNamed = Regex("(?i)香港|澳[門门]|新疆|西藏|Hong\\s*Kong|Maca[uo]|Xinjiang|Tibet")
    private fun regions(raw: String): String = regionTitles.fold(raw) { t, (rx, to) -> rx.replace(t, to) }

    /**
     * r146: until r145 the character table was read out of step (see [HanChars.load]), so about a
     * hundred traditional characters in place names were turned into others: 合歡山 into 合欤山,
     * 樹林區 into 栖林區, 機場 into 杀場, 來義鄉 into 杨義鄉. Names saved then (saved places, recent
     * places, widgets) still carry them. These pairs are each wrong character and the one it
     * replaced; a Taiwan name never has the wrong ones, so there they are put back.
     */
    private const val MISREAD = "杨來极傑梼夢毡斃术曖标柵栅梔枨梘来條柜梟棂梲枪棖枥棗栌棟栉棧样棲梿棶桡椏杩楊枭楓档楨构極杰榪榇榲桥榿枞構枫槍条槓检槤椢槧椝槨楼槮桩槳椤槶椟槼桪樁枢樅榄樓栈標枣樞栾樣槚樧梦樳栖樹桧樺椭樿桢橈桦橋杀機椮橢樯橫欢檁栀檉桤檔桨檜槛檟棁檢樱檣梾檮槠檳柽檸槟檻柠櫃橼櫓榉櫚栊櫛椠櫝檩櫞栏櫟橹櫥横櫧栎櫨枧櫪橱櫫榈櫬栋櫳榝櫸橥櫻树欄杠權椫欏桠欒榅欖椁欞歼歐欧歟欤歡殇歿殒殘殓殞残殤殡殫殚殮殴殯殁殲杂殺毂毀毁毆毵氈毙畢机術毕轂权雜"
    private val misread: Map<Char, Char> by lazy {
        HashMap<Char, Char>().apply { var i = 0; while (i + 1 < MISREAD.length) { put(MISREAD[i], MISREAD[i + 1]); i += 2 } }
    }
    fun repair(raw: String): String {
        if (!(raw.contains("台灣") || raw.contains("臺灣"))) return raw
        if (raw.none { it in misread }) return raw
        // A name that still has other simplified characters came straight from a source in
        // simplified Chinese (杨梅区), not from the old misreading: it is only converted.
        if (raw.any { it !in misread && HanChars.isSimplified(it) }) return raw
        return raw.map { misread[it] ?: it }.joinToString("")
    }

    fun clean(raw: String): String = unwanted.replace(regions(traditional(repair(raw))).replace("臺灣","台灣").replace('\u3000',' '), "台灣")
        .replace("台湾", "台灣")
        .replace(Regex("台灣\\s*[(（]\\s*台灣\\s*[)）]"),"台灣")
        .replace(Regex("台灣(?:\\s*[,·/-]\\s*台灣)+"), "台灣")
        .trim(' ', ',', '·', '-', '/')

    fun name(countryCode: String?, country: String?, region: String?, city: String?,point:GeoPoint?=null): String {
        if(point!=null&&isDiaoyutai(point))return "台灣 · 釣魚台"
        val parts = listOfNotNull(region, city).map { clean(it) }
            .filter { it.isNotBlank() && it != "台灣" }.distinct()
        return if (isTaiwan(countryCode, country)) {
            (listOf("台灣") + parts).joinToString(" · ")
        } else {
            // Hong Kong, Macau, 新疆 and 西藏 are shown by their own name, without a country before it.
            val own = countryCode?.uppercase() in setOf("HK", "MO") || parts.any { ownNamed.containsMatchIn(it) }
            val countryPart = if (own) {
                when (countryCode?.uppercase()) { "HK" -> "香港"; "MO" -> "澳門"; else -> null }
                    ?.takeIf { c -> parts.none { it.contains(c) } }
            } else country?.let(::clean)
            (listOfNotNull(countryPart) + parts).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                .ifBlank { "未知地點" }
        }
    }

    /** Presentation only. Keep full county/district label in storage for weather alerts. */
    fun compact(raw: String): String {
        val tokens = clean(raw).replace(Regex("(?i)\\s+or\\s+"), " · ")
            .split(Regex("\\s*[·,/]\\s*"))
            .map { clean(it).trim() }.filter { it.isNotEmpty() }
            .filterNot { it.equals("or", ignoreCase=true) }
        val unique = tokens.distinct().filterNot { it == "台灣" }
        val tail = unique.lastOrNull()?.takeIf { it != "台灣" && it.isNotBlank() }
        return if (tokens.any { it == "台灣" }) "台灣 · ${tail ?: "目前位置"}"
            else tail ?: "目前位置"
    }

    /** Main location line: Taiwan + municipality/county + actual town/district.
     * For non-Taiwan locations preserve the available country/region/city layers.
     */
    fun display(raw: String): String {
        val parts=clean(raw).replace(Regex("(?i)\\s+or\\s+")," · ")
            .split(Regex("\\s*[·,/]\\s*"))
            .map { clean(it).trim() }.filter {it.isNotEmpty() && !it.equals("or",true)}
            .distinct()
        return if (parts.any { it=="台灣" }) {
            (listOf("台灣") + parts.filterNot{it=="台灣"}.take(2)).joinToString(" · ")
        } else parts.takeLast(3).joinToString(" · ").ifBlank {"目前位置"}
    }

    /** Microcity caption preserves county + district while omitting country-level repetition. */
    fun microcity(raw: String): String {
        val parts = clean(raw).replace(Regex("(?i)\\s+or\\s+"), " · ")
            .split(Regex("\\s*[·,/]\\s*"))
            .map { clean(it).trim() }
            .filter { it.isNotBlank() && it != "台灣" && !it.equals("or",true) }
            .distinct()
        return parts.takeLast(2).joinToString(" · ").ifBlank { "目前位置" }
    }

    /** Approximate county only when a reliable administrative name was unavailable.
     * This fallback is not a substitute for authoritative administrative boundaries. */
    fun countyFromPoint(point: GeoPoint): String? = if (probablyTaiwan(point)) {
        countyCenters.minByOrNull {
            val x=(it.second-point.latitude)*111.0
            val y=(it.third-point.longitude)*101.0
            x*x+y*y
        }?.first?.replace('臺','台')
    } else null

    /** Offline county-level fallback when Geocoder or Google services are unavailable. */
    private val countyCenters = listOf(
        Triple("基隆市",25.1283,121.7419), Triple("臺北市",25.0330,121.5654),
        Triple("新北市",25.0111,121.4657), Triple("桃園市",24.9936,121.3010),
        Triple("新竹市",24.8138,120.9675), Triple("新竹縣",24.8387,121.0177),
        Triple("苗栗縣",24.5602,120.8214), Triple("臺中市",24.1477,120.6736),
        Triple("彰化縣",24.0753,120.5413), Triple("南投縣",23.9609,120.9719),
        Triple("雲林縣",23.7092,120.4313), Triple("嘉義市",23.4801,120.4491),
        Triple("嘉義縣",23.4518,120.2555), Triple("臺南市",22.9997,120.2270),
        Triple("高雄市",22.6273,120.3014), Triple("屏東縣",22.5519,120.5488),
        Triple("宜蘭縣",24.7021,121.7378), Triple("花蓮縣",23.9911,121.6112),
        Triple("臺東縣",22.7583,121.1444), Triple("澎湖縣",23.5712,119.5793),
        Triple("金門縣",24.4493,118.3768), Triple("連江縣",26.1602,119.9499)
    )
    fun probablyTaiwan(point: GeoPoint): Boolean =
        point.latitude in 21.7..26.5 && point.longitude in 118.0..122.2

    fun fallback(point: GeoPoint): String = if(isDiaoyutai(point)) "台灣 · 釣魚台" else if (probablyTaiwan(point)) {
        val nearest = countyCenters.minByOrNull {
            val x = (it.second - point.latitude) * 111.0
            val y = (it.third - point.longitude) * 101.0
            x*x + y*y
        }
        "台灣 · ${nearest?.first ?: "目前位置"}"
    } else "目前位置 · ${twoDecimals(point.latitude)}, ${twoDecimals(point.longitude)}"
    /** User-selected presentation policy, restricted to the island group coordinates. */
    fun isDiaoyutai(p:GeoPoint)=
        (p.latitude in 25.65..26.02&&p.longitude in 123.35..123.78)||
        (p.latitude in 25.85..26.05&&p.longitude in 124.45..124.70)
}
