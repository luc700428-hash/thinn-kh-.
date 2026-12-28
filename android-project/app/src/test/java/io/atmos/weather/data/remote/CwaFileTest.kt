package io.atmos.weather.data.remote

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/** 26.1.016: one station out of the file of all of them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CwaFileTest {
    /** Laid out as the Weather Administration does, one blank more for every step in. */
    private fun file(names: List<String>, minute: Int = 10) = ("{\n \"cwaopendata\": {\n  \"dataset\": {\n   \"Station\": [\n" + names.withIndex().joinToString(",\n") { (i, n) ->
        "    {\n     \"StationName\": \"$n\",\n     \"StationId\": \"C0X%03d\",\n     \"ObsTime\": {\n      \"DateTime\": \"2026-12-27T03:$minute:00+08:00\"\n     },\n     \"GeoInfo\": {\n      \"Coordinates\": [\n       {\n        \"CoordinateName\": \"WGS84\",\n        \"StationLatitude\": \"24.%03d\",\n        \"StationLongitude\": \"121.500\"\n       }\n      ],\n      \"StationAltitude\": \"9.0\",\n      \"Note\": \"{a \\\"brace\\\" that is none\"\n     },\n     \"WeatherElement\": {\n      \"Weather\": \"陰\",\n      \"WindDirection\": \"60.0\",\n      \"WindSpeed\": \"2.0\",\n      \"AirTemperature\": \"%d.5\",\n      \"RelativeHumidity\": \"80\",\n      \"AirPressure\": \"1010.0\"\n     }\n    }".format(i, i, 10 + i % 20) } + "\n   ]\n  }\n }\n}").toByteArray()
    private val names = List(60) { listOf("三興", "羅東", "蘇澳(港)", "陽明山")[it % 4] + it }

    @Test fun oneStationIsReadOutOfItsPart() {
        val all = file(names); val at = CwaFile.places(all); assertEquals(60, at.size)
        for (i in listOf(0, 17, 59)) { val id = "C0X%03d".format(i); val p = at.getValue(id); val part = all.copyOfRange(maxOf(0, p - 700), minOf(all.size, p + 1500))
            val entry = CwaFile.entry(part, id)!!; assertEquals(names[i], JSONObject(entry).getString("StationName"))
            val o = CwaSurfaceObservations.parse("{\"records\":{\"Station\":[$entry]}}").single(); assertEquals(10 + i % 20 + .5, o.temperature, 1e-9); assertEquals("陰", o.description); assertEquals(Instant.parse("2026-12-26T19:10:00Z"), o.at) }
    }
    @Test fun oneStationMoreOrLessBeforeItDoesNotLoseIt() {
        val at = CwaFile.places(file(names)).getValue("C0X030"); val later = String(file(names, 20)).let { it.replaceFirst(Regex("    \\{\n     \"StationName\": \"三興0\".*?\n    \\},\n", RegexOption.DOT_MATCHES_ALL), "") }.toByteArray()
        val part = later.copyOfRange(at - 2_600, minOf(later.size, at + 4_600)); assertTrue(CwaFile.entry(part, "C0X030")!!.contains("03:20:00"))
    }
    @Test fun aPartWithoutItOrCutOffSaysSo() {
        val all = file(names); val p = CwaFile.places(all).getValue("C0X020"); assertNull(CwaFile.entry(all.copyOfRange(p + 40, p + 300), "C0X020")); assertNull(CwaFile.entry(all.copyOfRange(p - 60, p + 200), "C0X020")); assertNull(CwaFile.entry(ByteArray(0), "C0X020"))
    }
    @Test fun onlyThePublicCopyOfTheWeatherAdministrationIsFollowed() {
        assertTrue(CwaFile.allowed("https://${CwaSurfaceObservations.MIRROR_HOST}/Observation/O-A0003-001.json")); for (bad in listOf("http://${CwaSurfaceObservations.MIRROR_HOST}/x", "https://example.com/x", "", "x")) assertFalse(bad, CwaFile.allowed(bad))
    }
    @Test fun theAirOfAnHourSurvivesBeingKept() {
        val a = AirQualityCurrent(42, 12.5, null, 1.0, 2.0, 3.0, 4.0, .25, 0.0); assertEquals(a, readAir(a.write())); assertNull(readAir("no"))
    }
}
