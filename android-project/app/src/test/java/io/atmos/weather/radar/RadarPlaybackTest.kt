package io.atmos.weather.radar

import org.junit.Assert.*
import org.junit.Test

class RadarPlaybackTest {
    @Test fun fractionalCursorKeepsRealObservationEndpointsAndTime() {
        val frames=(0..3).map{RadarFrame(it*600L,"/v2/radar/$it")}
        val sample=RadarPlayback.sample(1.375f,frames.size)
        assertEquals(1,sample.lower);assertEquals(2,sample.upper);assertEquals(.375f,sample.fraction,0f)
        assertEquals(825L,sample.time(frames))
        val end=RadarPlayback.sample(3f,4);assertEquals(3,end.lower);assertEquals(3,end.upper);assertEquals(0f,end.fraction,0f)
    }
    @Test fun cursorIsBoundedAtEmptySingleAndNonFiniteInputs() {
        for(n in listOf(0,1,13))for(p in listOf(Float.NaN,Float.NEGATIVE_INFINITY,-100f,0f,100f)) {
            val s=RadarPlayback.sample(p,n)
            assertTrue(s.lower in 0..(n-1).coerceAtLeast(0));assertTrue(s.upper>=s.lower)
            assertTrue(s.fraction.isFinite()&&s.fraction in 0f..1f)
        }
    }
    @Test fun elapsedTimeHasTheSamePlaybackSpeedAt60Through144Hz() {
        for(rate in listOf(60,90,120,144)) {
            var position=0f
            repeat(rate){position=RadarPlayback.advance(position,1_000_000_000L/rate,13)}
            // r119: one second of frames moves by 1000 ms / MILLIS_PER_OBSERVATION at every refresh rate
            // (the speed itself was slowed in r114 and is checked by its own constant).
            assertEquals("Refresh rate must not change weather playback speed",(1000.0/RadarPlayback.MILLIS_PER_OBSERVATION).toFloat(),position,.001f)
        }
        assertTrue(RadarPlayback.advance(0f,10_000_000_000L,13)<.1f)
        assertEquals(12f,RadarPlayback.advance(12f,100_000_000,13),0f)
    }
    @Test fun preloadStartsWithTheCurrentPairAndVisitsEveryFrameExactlyOnce() {
        for(p in listOf(0f,5.4f,12f)) {
            val order=RadarPlayback.loadOrder(13,p)
            assertEquals((0..12).toSet(),order.toSet());assertEquals(13,order.size)
            val pair=RadarPlayback.sample(p,13)
            assertEquals(pair.lower,order.first())
            if(pair.lower!=pair.upper)assertEquals(pair.upper,order[1])
        }
    }
    @Test fun skippedUnavailableObservationsRemainNavigable() {
        assertEquals(3f,RadarPlayback.step(0f,1,listOf(0,3,6)),0f)
        assertEquals(3f,RadarPlayback.step(3.8f,-1,listOf(0,3,6)),0f)
        assertEquals(6f,RadarPlayback.step(3.8f,1,listOf(0,3,6)),0f)
        assertEquals(6f,RadarPlayback.step(6f,1,listOf(0,3,6)),0f)
    }
    @Test fun residentSourceTileBudgetSurvivesWideWindowsAndWorldWrap() {
        for(lon in listOf(-179.99,0.0,120.95,179.99))for(zoom in listOf(2.0,6.5,7.0,16.0)) {
            val tiles=RadarPlayback.tiles(RadarCamera(24.0,lon,zoom),3500f,2200f,1f)
            assertTrue(tiles.isNotEmpty());assertTrue(tiles.size<=RadarTilePolicy.MAX_VISIBLE_TILES)
            assertTrue(tiles.distinctBy{Triple(it.z,it.x,it.y)}.size<=4)
            assertTrue(tiles.all{it.z<=7&&RadarTilePolicy.valid(it,7)})
        }
    }
    @Test fun requestBudgetCountsMissesOnlyAndRespectsTheRollingMinute() {
        val budget=RadarRequestBudget()
        repeat(90){assertEquals(0,budget.reserve(1000))}
        assertEquals(60000,budget.reserve(1000));assertEquals(1,budget.reserve(60999));assertEquals(0,budget.reserve(61000))
    }
    @Test fun gapsAndLoopRestartsNeverAcquireInventedMotion() {
        val a=RadarFrame(1000,"a")
        assertTrue(RadarPlayback.canInterpolate(a,RadarFrame(1600,"b")))
        assertFalse(RadarPlayback.canInterpolate(a,RadarFrame(1000,"b")))
        assertFalse(RadarPlayback.canInterpolate(a,RadarFrame(3000,"b")))
        assertFalse(RadarPlayback.canInterpolate(a,RadarFrame(400,"b")))
    }
    @Test fun aMissingPictureIsCrossedWithAFadeNotAJump() {
        val loaded=listOf(0,1,4,5)
        assertEquals(RadarSample(1,1,0f),RadarPlayback.bridge(1f,loaded))
        assertEquals(RadarSample(1,4,.5f),RadarPlayback.bridge(2.5f,loaded))
        assertEquals(RadarSample(5,5,0f),RadarPlayback.bridge(5f,loaded))
        assertEquals(RadarSample(0,0,0f),RadarPlayback.bridge(-1f,loaded))
        assertNull(RadarPlayback.bridge(1f,emptyList()))
        // Three missing pictures take as long as one step.
        val step=(RadarPlayback.MILLIS_PER_OBSERVATION*1_000_000/20).toLong()
        var p=1f;repeat(20){p=RadarPlayback.advanceBridged(p,step,6,loaded)}
        assertEquals(4f,p,.01f)
        var q=0f;repeat(20){q=RadarPlayback.advanceBridged(q,step,6,(0..5).toList())}
        assertEquals(1f,q,.01f)
    }
    @Test fun twoPicturesAreMixedOnlyBriefly() {
        assertEquals(0f,RadarPlayback.blend(.2f,true),0f);assertEquals(1f,RadarPlayback.blend(.8f,true),0f)
        assertEquals(.5f,RadarPlayback.blend(.5f,true),.001f)
        assertEquals(0f,RadarPlayback.blend(.5f,false),0f);assertEquals(1f,RadarPlayback.blend(1f,false),0f)
        var last=0f
        for(i in 0..100){val b=RadarPlayback.blend(i/100f,false);assertTrue(b>=last);last=b}
    }
    @Test fun rainThatChangesShapeStillMovesWithTheSystem() {
        // Two cells 128 samples apart move 12 samples east; the second one also halves in strength,
        // so it matches poorly on its own and must take the system's motion, not stand still.
        val w=256;val h=128
        fun field(shift:Int,weak:Float)=RadarMotionField.Field(w,h,FloatArray(w*h){i->
            val x=i%w;val y=i/w
            when{y in 40..80&&x in 20+shift..60+shift->1f;y in 40..80&&x in 150+shift..190+shift->weak;else->0f}})
        val (dx,dy)=RadarMotionField.dense(field(0,1f),field(12,.5f))
        val columns=w/(RadarMotionField.SAMPLES/RadarMotionField.MESH)+1
        val second=7*columns+21   // a vector inside the weakening cell (x=168, y=56)
        assertEquals(12f,dx[second],3f);assertEquals(0f,dy[second],1f)
        assertEquals(12f,dx[7*columns+5],3f)
    }
}
