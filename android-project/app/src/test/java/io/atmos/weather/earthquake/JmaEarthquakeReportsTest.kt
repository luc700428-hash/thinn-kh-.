package io.atmos.weather.earthquake

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JmaEarthquakeReportsTest {
    @Test fun readsTheJmaListInOrder() {
        val raw = """{"No1":{"Title":"震源・震度情報","EventID":"20240101161010","time":"2024/01/01 16:10:09","location":"石川県能登地方","magnitude":"7.6","shindo":"7","depth":"10km","latitude":"37.5","longitude":"137.3","info":"この地震により、日本海沿岸で津波警報を発表しています。"},
            "No2":{"time":"2024/01/01 16:06","location":"石川県能登地方","magnitude":"5.5","shindo":"5+","depth":"10km","latitude":"37.5","longitude":"137.2","info":""}}"""
        val r = JmaEarthquakeReports.parse(raw)
        assertEquals(2, r.size)
        assertEquals("石川県能登地方", r[0].location); assertEquals(7.6, r[0].magnitude, .01); assertEquals("7", r[0].maxIntensity)
        assertEquals("5強", r[1].maxIntensity); assertEquals(10.0, r[1].depthKm!!, .01)
        assertEquals(java.time.Instant.parse("2024-01-01T07:10:09Z"), r[0].origin)
    }
}
