package io.atmos.weather.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CoreTest {
    @Test fun wmoCodes() {
        assertEquals(WeatherCondition.CLEAR, wmoCondition(0))
        assertEquals(WeatherCondition.RAIN, wmoCondition(81))
        assertEquals(WeatherCondition.SNOW, wmoCondition(86))
        assertEquals(WeatherCondition.THUNDERSTORM, wmoCondition(95))
        assertEquals(WeatherCondition.UNKNOWN, wmoCondition(null))
    }

    @Test fun everyConditionHasItsOwnSky() {
        assertEquals(SkyDeco.SUN, skyLook(WeatherCondition.CLEAR, true).deco)
        assertEquals(SkyDeco.STARS, skyLook(WeatherCondition.CLEAR, false).deco)
        assertEquals(0xFF1E7FE0, skyLook(WeatherCondition.CLEAR, true).top)
        WeatherCondition.entries.forEach { c -> assertTrue(conditionLabel(c).isNotBlank()) }
    }

    @Test fun temperatures() {
        assertEquals(77, TemperatureMath.shown(25.0, true))
        assertEquals(25, TemperatureMath.shown(25.0, false))
        assertEquals(5, TemperatureMath.gap(3.0, true))
        assertEquals("低於 39°F", TemperatureMath.text("低於 4°C", true))
        assertEquals("68–77°F", TemperatureMath.text("20–25°C", true))
        assertTrue(TemperatureMath.regionPrefersFahrenheit("us"))
        assertFalse(TemperatureMath.regionPrefersFahrenheit("TW"))
    }

    @Test fun crcMatchesTheTables() {
        // Known CRC-32 values; the Android tables are keyed the same way.
        assertEquals(0xCBF43926L, Crc32.of("123456789"))
        assertEquals(0L, Crc32.of(""))
        val t = TranslationTable.parse("${Crc32.of("晴朗").toString(16)}\tClear\n${Crc32.of("兩行").toString(16)}\tTwo\\nlines\n")
        assertEquals("Clear", t["晴朗"]); assertEquals("Two\nlines", t["兩行"]); assertEquals(null, t["多雲"])
    }

    @Test fun phoneLanguages() {
        assertEquals("zh-TW", Languages.fromTag("zh-Hant-TW"))
        assertEquals("zh-HK", Languages.fromTag("zh-Hant-HK"))
        assertEquals("zh-CN", Languages.fromTag("zh-Hans-CN"))
        assertEquals("id", Languages.fromTag("in-ID"))
        assertEquals("ja", Languages.fromTag("ja-JP"))
        assertEquals("en", Languages.fromTag("sv-SE"))
        assertEquals(Languages.codes.toSet(), Languages.names.keys)
    }

    @Test fun placesAreNamedNeutrally() {
        assertEquals("台灣 · 台北市", PlaceNames.name("TW", "Taiwan, Province of China", "台北市", null))
        assertEquals("香港", PlaceNames.name("HK", "中國", "香港特別行政區", null))
        assertEquals("新疆 · 烏魯木齊", PlaceNames.name("CN", "中國", "新疆維吾爾自治區", "烏魯木齊"))
        assertEquals("台灣 · 釣魚台", PlaceNames.name("JP", "日本", null, null, GeoPoint(25.75, 123.5)))
        assertEquals("目前位置 · -33.87, 151.21", PlaceNames.fallback(GeoPoint(-33.8688, 151.2093)))
    }

    @Test fun simplifiedToTraditional() {
        HanChars.use(mapOf('台' to '台', '湾' to '灣', '东' to '東'))
        assertEquals("東京", HanChars.traditional("东京"))
        HanChars.use(emptyMap())
    }

    /**
     * r146: a pair with a character outside the basic plane (two UTF-16 units) no longer shifts the
     * pairs after it. With the r145 reading, 歡 became 欤 (合歡山 showed as 合欤山) and 樓 became 榄.
     */
    @Test fun pairsAfterAWideCharacterStayAligned() {
        HanChars.load("东東暅\uD84C\uDE36欢歡欤歟楼樓榄欖")
        assertEquals("合歡山東峰", HanChars.traditional("合欢山东峰"))
        assertEquals("合歡山", HanChars.traditional("合歡山"))
        assertEquals("台北101大樓", HanChars.traditional("台北101大楼"))
        assertEquals("台北101大樓", HanChars.traditional("台北101大樓"))
        assertEquals("歟欖", HanChars.traditional("欤榄"))
        assertEquals("暅", HanChars.traditional("暅"))
        HanChars.use(emptyMap())
    }

    /** r146: names saved with the misread characters are put right; simplified sources are only converted. */
    @Test fun namesSavedWithMisreadCharactersArePutRight() {
        HanChars.load("区區园園杨楊欢歡湾灣")
        assertEquals("台灣 · 南投縣 · 合歡山", PlaceNames.clean("台灣 · 南投縣 · 合欤山"))
        assertEquals("台灣 · 新北市 · 樹林區", PlaceNames.clean("台灣 · 新北市 · 栖林區"))
        assertEquals("台灣 · 屏東縣 · 來義鄉", PlaceNames.clean("台灣 · 屏東縣 · 杨義鄉"))
        assertEquals("台灣 · 桃園市 · 楊梅區", PlaceNames.clean("台湾 · 桃园市 · 杨梅区"))
        assertEquals("中國 · 上海 · 楊浦區", PlaceNames.clean("中國 · 上海 · 杨浦区"))
        HanChars.use(emptyMap())
    }
}
