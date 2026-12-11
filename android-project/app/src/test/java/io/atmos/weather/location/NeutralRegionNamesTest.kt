package io.atmos.weather.location

import org.junit.Assert.*
import org.junit.Test

/** Hong Kong and Macau by their own name; 新疆 and 西藏 searchable but without a country prefix or title. */
class NeutralRegionNamesTest {
    private val banned = Regex("中[國国]|中[華华]人民共和|特[別别]行政[區区]|自治[區区]|(?i)\\bChina\\b|\\bSAR\\b|Autonomous")

    @Test fun hongKongIsNeverChinaHongKong() {
        val names = listOf(
            LocationLabels.name("HK", "香港", "九龍", "旺角"),
            LocationLabels.name("CN", "中國", "香港特別行政區", "油尖旺區"),
            LocationLabels.name("CN", "中国", "香港特别行政区", "中西區"),
            LocationLabels.name(null, null, null, "中國香港"),
            LocationLabels.name("HK", "Hong Kong SAR, China", null, "Central"),
            LocationLabels.name("MO", "澳門特別行政區", null, "氹仔"),
        )
        names.forEach { assertFalse(it, banned.containsMatchIn(it)) }
        assertEquals("香港 · 九龍 · 旺角", names[0])
        assertEquals("香港 · 油尖旺區", names[1])
        assertEquals("香港", names[3])
        assertEquals("香港 · Central", names[4])
        assertEquals("澳門 · 氹仔", names[5])
    }

    @Test fun storedOldLabelsAreCleanedWhenShown() {
        assertEquals("香港 · 旺角", LocationLabels.display("中國 · 香港特別行政區 · 旺角"))
        assertEquals("Hong Kong", LocationLabels.clean("Hong Kong, China"))
        assertEquals("Hong Kong", LocationLabels.clean("Hong Kong SAR"))
    }

    @Test fun xinjiangAndTibetKeepTheirPlaceWithoutPrefixes() {
        val urumqi = LocationLabels.name("CN", "中國", "新疆維吾爾自治區", "烏魯木齊")
        val lhasa = LocationLabels.name("CN", "中国", "西藏自治区", "拉薩")
        assertEquals("新疆 · 烏魯木齊", urumqi)
        assertEquals("西藏 · 拉薩", lhasa)
        assertEquals("Xinjiang · Kashgar", LocationLabels.name("CN", "China", "Xinjiang Uyghur Autonomous Region", "Kashgar"))
        listOf(urumqi, lhasa).forEach { assertFalse(it, banned.containsMatchIn(it)) }
    }

    @Test fun otherPlacesAreUnchanged() {
        assertEquals("日本 · 東京都 · 東京", LocationLabels.name("JP", "日本", "東京都", "東京"))
        assertEquals("台灣 · 嘉義縣 · 民雄鄉", LocationLabels.name("TW", "Taiwan", "嘉義縣", "民雄鄉"))
    }
}
