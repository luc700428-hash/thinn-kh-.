package io.atmos.weather.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * r142: a release push or the release feed makes the Play build look at Google Play every
 * 15 minutes until Play offers the new version; only Play's answer is ever announced.
 */
class UpdateChaseTest {
    @Test fun aPushCarriesOnlyAVersionNumber() {
        assertEquals("26.0.450",UpdateCheckWorker.pushVersion(" 26.0.450 "))
        assertNull(UpdateCheckWorker.pushVersion(null))
        assertNull(UpdateCheckWorker.pushVersion("26.0.450 tap here"))
        assertNull(UpdateCheckWorker.pushVersion("https://example.com"))
        assertNull(UpdateCheckWorker.pushVersion("26"))
    }

    @Test fun lookingStopsOnceInstalledOrAfterADay() {
        val now=1_000_000L
        assertTrue(UpdateCheckWorker.keepChasing(now,now+UpdateCheckWorker.CHASE_MS,"26.0.450","26.0.449"))
        assertFalse(UpdateCheckWorker.keepChasing(now,now+UpdateCheckWorker.CHASE_MS,"26.0.450","26.0.450"))
        assertFalse(UpdateCheckWorker.keepChasing(now,now+UpdateCheckWorker.CHASE_MS,"26.0.450","26.0.451"))
        assertFalse(UpdateCheckWorker.keepChasing(now+UpdateCheckWorker.CHASE_MS,now+UpdateCheckWorker.CHASE_MS,"26.0.450","26.0.449"))
    }
}
