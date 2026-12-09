package io.atmos.weather.earthquake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MalaysiaQuakesTest {
    @Test fun malaysiaIsItsOwnRegion() {
        assertEquals(AbroadEew.Region.MALAYSIA, AbroadEew.region(3.139, 101.687)) // Kuala Lumpur
        assertEquals(AbroadEew.Region.MALAYSIA, AbroadEew.region(5.98, 116.07))   // Kota Kinabalu
        assertEquals(AbroadEew.Region.MALAYSIA, AbroadEew.region(1.55, 110.35))   // Kuching
        assertNotEquals(AbroadEew.Region.MALAYSIA, AbroadEew.region(1.29, 103.85)) // Singapore
        assertEquals(null, AbroadEew.region(25.03, 121.56))                          // Taipei stays CWA
    }
    @Test fun readsMetMalaysiaBulletins() {
        val raw = """[{"utcdatetime":"2023-10-09T03:50:50","localdatetime":"2023-10-09T11:50:50","lat":0.350031,"lon":122.238975,"depth":135.0,
            "location":"Semenanjung Minahassa, Sulawesi","location_original":"Minahassa Peninsula, Sulawesi","n_distancemas":"613km SE Semporna, Sabah",
            "n_distancerest":"97km W Gorontalo, Indonesia","magdefault":5.5,"magtypedefault":"mb","status":"NORMAL","visible":true}]"""
        val r = MalaysiaQuakes.parse(raw).single()
        assertEquals(5.5, r.magnitude, .01); assertEquals(135.0, r.depthKm!!, .01); assertEquals("MetMalaysia", r.category)
        assertEquals(java.time.Instant.parse("2023-10-09T03:50:50Z"), r.origin)
        assertTrue(r.location.contains("Semporna"))
    }
    @Test fun readsEmscRealtimeEvents() {
        val raw = """{"action":"create","data":{"type":"Feature","properties":{"unid":"20250101_0001","time":"2025-01-01T00:00:05.0Z",
            "flynn_region":"SOUTHERN SUMATRA, INDONESIA","lat":-3.1,"lon":101.2,"depth":-30.0,"mag":6.4,"magtype":"mw"}}}"""
        val e = MalaysiaQuakes.emsc(raw, 1_000L)!!
        assertEquals("emsc-20250101_0001", e.id); assertEquals(30.0, e.depthKm!!, .01); assertEquals(6.4, e.magnitude!!, .01)
        assertEquals(java.time.Instant.parse("2025-01-01T00:00:05Z").toEpochMilli(), e.originAtMs)
    }
    @Test fun tsunamiWarningsAreFound() {
        val raw = """[{"warning_issue":{"issued":"2025-01-01T10:00:00","title_en":"Tsunami Warning"},"valid_to":"2099-01-01T00:00:00",
            "heading_en":"Tsunami Warning","text_en":"Waves expected","instruction_en":"Move inland"},
            {"warning_issue":{"issued":"2025-01-01T10:00:00","title_en":"Strong Wind"},"valid_to":"2099-01-01T00:00:00","heading_en":"Strong Wind"}]"""
        assertEquals(1, MalaysiaQuakes.tsunamiWarnings(raw).size)
    }
    @Test fun statesLoadAndDrillsEstimate() {
        val ctx = RuntimeEnvironment.getApplication()
        val atlas = kotlinx.coroutines.runBlocking { JapanPrefectureAtlas.load(ctx, JapanPrefectureAtlas.MALAYSIA) }
        assertEquals(16, atlas!!.prefectures.size)
        val drill = MalaysiaDrills.scenario(ctx, 1_000_000L, sumatra = true)
        val pts = kotlinx.coroutines.runBlocking { MalaysiaDrills.statePoints(ctx, drill) }
        assertEquals(16, pts.size); assertTrue(pts.any { (it.intensity ?: 0.0) >= 1.0 })
    }
}
