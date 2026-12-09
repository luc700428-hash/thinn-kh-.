package io.atmos.weather.earthquake

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 海外地震速報: who covers where, the JMA message as an incident, and the local estimate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AbroadEewTest {
    @Test fun regionsFollowWhereThePhoneIs() {
        assertEquals(AbroadEew.Region.JAPAN, AbroadEew.region(35.68, 139.76))   // Tokyo
        assertEquals(AbroadEew.Region.JAPAN, AbroadEew.region(26.21, 127.68))   // Naha
        assertEquals(AbroadEew.Region.CHINA, AbroadEew.region(31.23, 121.47))   // Shanghai
        assertNull(AbroadEew.region(25.03, 121.56))                            // Taipei stays with CWA / ExpTech
        assertEquals(AbroadEew.Region.MALAYSIA, AbroadEew.region(3.14, 101.69)) // Kuala Lumpur: EMSC + MetMalaysia
        assertNull(AbroadEew.region(37.57, 126.98))                            // Seoul
    }

    @Test fun aJmaMessageBecomesAnIncident() {
        val raw = """{"Title":"緊急地震速報（予報）","EventID":"20261201055948","Serial":4,"AnnouncedTime":"2026/12/01 06:00:25","OriginTime":"2026/12/01 05:59:46","Hypocenter":"熊本県天草・芦北地方","Latitude":32.3,"Longitude":130.5,"Magunitude":3.4,"Magnitude":3.4,"Depth":10,"MaxIntensity":"3","isWarn":false,"isCancel":false,"isTraining":false,"isAssumption":false}"""
        val e = AbroadEew.parse(raw, AbroadEew.Region.JAPAN)
        assertNotNull(e); e!!
        assertEquals(4, e.serial); assertEquals(3.4, e.magnitude!!, 1e-9); assertEquals(32.3, e.latitude!!, 1e-9)
        assertEquals(java.time.Instant.parse("2026-11-30T21:00:25Z").toEpochMilli(), e.issuedAtMs)
        assertNull(AbroadEew.parse("""{"type":"heartbeat"}""", AbroadEew.Region.JAPAN))
    }

    @Test fun strongerAndCloserMeansMoreShaking() {
        val near = AbroadEew.estimate(7.0, 20.0, 30.0)!!
        val far = AbroadEew.estimate(7.0, 20.0, 400.0)!!
        val order = listOf("0", "1", "2", "3", "4", "5-", "5+", "6-", "6+", "7")
        assertTrue("$near vs $far", order.indexOf(near) > order.indexOf(far))
        assertTrue(order.indexOf(near) >= order.indexOf("5-"))
    }
}
