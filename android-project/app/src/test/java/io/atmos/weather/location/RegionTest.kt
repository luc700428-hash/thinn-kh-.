package io.atmos.weather.location

import org.junit.Assert.assertEquals
import org.junit.Test

class RegionTest {
    @Test fun placesFallInTheRightArea() {
        assertEquals(Region.Area.TAIWAN, Region.of(25.03, 121.56))   // 臺北
        assertEquals(Region.Area.TAIWAN, Region.of(22.63, 120.30))   // 高雄
        assertEquals(Region.Area.TAIWAN, Region.of(24.43, 118.32))   // 金門
        assertEquals(Region.Area.TAIWAN, Region.of(26.16, 119.95))   // 馬祖
        assertEquals(Region.Area.TAIWAN, Region.of(23.57, 119.58))   // 澎湖
        assertEquals(Region.Area.JAPAN, Region.of(35.68, 139.76))    // 東京
        assertEquals(Region.Area.JAPAN, Region.of(26.21, 127.68))    // 那覇
        assertEquals(Region.Area.JAPAN, Region.of(43.06, 141.35))    // 札幌
        assertEquals(Region.Area.JAPAN, Region.of(33.59, 130.40))    // 福岡
        assertEquals(Region.Area.OTHER, Region.of(35.18, 129.08))    // 釜山
        assertEquals(Region.Area.OTHER, Region.of(37.57, 126.98))    // 首爾
        assertEquals(Region.Area.OTHER, Region.of(3.14, 101.69))     // 吉隆坡
        assertEquals(Region.Area.OTHER, Region.of(22.32, 114.17))    // 香港
        assertEquals(Region.Area.OTHER, Region.of(14.60, 120.98))    // 馬尼拉
    }
}
