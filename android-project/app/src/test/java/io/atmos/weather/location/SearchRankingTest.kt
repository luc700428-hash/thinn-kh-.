package io.atmos.weather.location

import io.atmos.weather.domain.model.GeoPoint
import io.atmos.weather.domain.model.WeatherCity
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchRankingTest {
    private fun c(id: String, name: String, lat: Double, lon: Double) = WeatherCity(id, name, GeoPoint(lat, lon))

    @Test fun exactNameFirstThenPrefixThenTheRest() {
        val list = listOf(
            c("a", "日本 · 北海道 · 新竹町", 43.0, 141.0),
            c("b", "台灣 · 新竹縣 · 竹北市", 24.83, 121.0),
            c("c", "台灣 · 新竹市", 24.80, 120.97),
        )
        assertEquals(listOf("c", "b", "a"), rankSearchResults("新竹市", list).map { it.id })
    }

    @Test fun latinNamesMatchTheirLastPart() {
        val list = listOf(c("x", "France · Île-de-France · Paris", 48.85, 2.35), c("y", "United States · Texas · Paris", 33.66, -95.55),
            c("z", "Germany · Berlin", 52.5, 13.4))
        assertEquals("z", rankSearchResults("Berl", list).first().id)
    }

    @Test fun coordinatesStayOnTop() {
        val list = listOf(c("t", "台灣 · 臺北市", 25.03, 121.56), c("point-25.0-121.5", "座標 · 25.0, 121.5", 25.0, 121.5))
        assertEquals("point-25.0-121.5", rankSearchResults("25.0,121.5", list).first().id)
    }
}
