package io.atmos.weather.ui
import org.junit.Assert.*
import org.junit.Test
class RefreshRatePolicyTest {
    private fun mode(id:Int,hz:Float,w:Int=1080)=RefreshRatePolicy.Mode(id,w,2400,hz)
    @Test fun prefers144WhenHardwareSupportsIt() {
        assertEquals(3,RefreshRatePolicy.choose(listOf(mode(1,60f),mode(2,120f),mode(3,144f)),1080,2400)!!.id)
    }
    @Test fun doesNotChangeScreenResolutionToGetAHighRate() {
        assertEquals(1,RefreshRatePolicy.choose(listOf(mode(1,90f),mode(2,120f,720)),1080,2400)!!.id)
    }
    @Test fun accepts119Point88AndFallsBackOn90HzHardware() {
        assertEquals(119.88f,RefreshRatePolicy.choose(listOf(mode(1,60f),mode(2,119.88f)),1080,2400)!!.hz,.001f)
        assertEquals(90f,RefreshRatePolicy.choose(listOf(mode(1,60f),mode(2,90f)),1080,2400)!!.hz,.001f)
    }
    @Test fun alwaysTakesTheHighestRateTheDisplayOffers() {
        assertEquals(3,RefreshRatePolicy.choose(listOf(mode(1,120f),mode(2,165.9f),mode(3,240f)),1080,2400)!!.id)
        assertEquals(2,RefreshRatePolicy.choose(listOf(mode(1,60f),mode(2,144f),mode(3,120f)),1080,2400)!!.id)
    }
    @Test fun selectsTheTopRateAndNeverChangesTheCurrentResolution() {
        assertEquals(4,RefreshRatePolicy.choose(listOf(mode(1,120f),mode(2,144f),mode(3,165.9f),mode(4,166f),mode(5,240f,720)),1080,2400)!!.id)
        assertEquals(165f,RefreshRatePolicy.choose(listOf(mode(1,60f),mode(2,165f)),1080,2400)!!.hz,0f)
    }
    @Test fun ignoresCorruptModesAndKeepsResolution() {
        assertNull(RefreshRatePolicy.choose(listOf(mode(1,Float.NaN),mode(2,-1f)),1080,2400))
        assertEquals(1,RefreshRatePolicy.choose(listOf(mode(1,120f),mode(2,144f,720)),1080,2400)!!.id)
        assertEquals(60f,RefreshRatePolicy.choose(listOf(mode(1,60f)),1080,2400)!!.hz,0f)
    }
}
