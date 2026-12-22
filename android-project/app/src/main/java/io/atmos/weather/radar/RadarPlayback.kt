package io.atmos.weather.radar

import kotlin.math.*

/** A continuous cursor between real observations, never between the end and start of a loop. */
internal data class RadarSample(val lower:Int,val upper:Int,val fraction:Float) {
    fun time(frames:List<RadarFrame>):Long {
        val a=frames.getOrNull(lower)?.time?:return 0
        val b=frames.getOrNull(upper)?.time?:a
        return a+((b-a)*fraction).roundToLong()
    }
}

internal object RadarPlayback {
    // r114: slower (was 1100), asked for on 2026-12-18.
    const val MILLIS_PER_OBSERVATION=1600.0
    const val MAX_SOURCE_TILES=4
    /** Phones with plenty of memory hold more, smaller-on-screen tiles: sharper close-ups. */
    const val MAX_SOURCE_TILES_LARGE=9
    fun sourceBudget(totalMemBytes:Long,lowRam:Boolean):Int = when {
        lowRam -> 2
        totalMemBytes>=7_500_000_000L -> MAX_SOURCE_TILES_LARGE
        totalMemBytes>=5_500_000_000L -> 6
        else -> MAX_SOURCE_TILES
    }
    const val MAX_INTERPOLATION_GAP_SECONDS=900L

    fun sample(position:Float,count:Int):RadarSample {
        if(count<=1)return RadarSample(0,0,0f)
        val p=(position.takeIf{it.isFinite()}?:0f).coerceIn(0f,(count-1).toFloat())
        val lower=floor(p).toInt();val upper=ceil(p).toInt().coerceAtMost(count-1)
        return RadarSample(lower,upper,(p-lower).coerceIn(0f,1f))
    }
    fun advance(position:Float,elapsedNanos:Long,count:Int):Float {
        if(count<=1)return 0f
        // A background/resume interval must not fast-forward the history.
        val delta=elapsedNanos.coerceIn(0,100_000_000L)/1_000_000.0/MILLIS_PER_OBSERVATION
        return (position+delta).toFloat().coerceIn(0f,(count-1).toFloat())
    }
    /**
     * r130: how much of the next picture shows at [fraction] of a step. With motion the two are
     * mixed only in the middle (0.3 to 0.7); without, only in the last 40%. Smooth at both ends.
     */
    fun blend(fraction:Float,moving:Boolean):Float {
        val f=fraction.takeIf{it.isFinite()}?.coerceIn(0f,1f)?:0f
        val (from,to)=if(moving) .2f to .8f else .6f to 1f
        val t=((f-from)/(to-from)).coerceIn(0f,1f)
        return t*t*(3f-2f*t)
    }
    /**
     * The step from the last picture back to the first when the loop starts again. r132: it is
     * computed like every other step (the rain glides back along the measured motion) and lasts one
     * step; r127-r131 faded the two pictures into each other in 0.8 s.
     */
    const val WRAP_MILLIS=MILLIS_PER_OBSERVATION
    /**
     * r127: the two loaded pictures around a position and how far between them it is. Used only when
     * a picture could not be loaded: playback then cross-fades across the gap instead of jumping.
     * [loaded] is sorted.
     */
    fun bridge(position:Float,loaded:List<Int>):RadarSample? {
        if(loaded.isEmpty())return null
        val p=position.takeIf{it.isFinite()}?:0f
        val lower=loaded.lastOrNull{it<=p+.0001f}?:return RadarSample(loaded.first(),loaded.first(),0f)
        val upper=loaded.firstOrNull{it>=p-.0001f}?:return RadarSample(lower,lower,0f)
        if(upper<=lower)return RadarSample(lower,lower,0f)
        return RadarSample(lower,upper,((p-lower)/(upper-lower)).coerceIn(0f,1f))
    }
    /** Like [advance], but a gap of missing pictures takes as long as one step, not one per picture. */
    fun advanceBridged(position:Float,elapsedNanos:Long,count:Int,loaded:List<Int>):Float {
        if(count<=1)return 0f
        val p=position.takeIf{it.isFinite()}?:0f
        val lower=loaded.lastOrNull{it<=p+.0001f}
        val next=lower?.let{l->loaded.firstOrNull{it>l}}
        val span=if(lower==null||next==null)1 else next-lower
        val delta=elapsedNanos.coerceIn(0,100_000_000L)/1_000_000.0/MILLIS_PER_OBSERVATION*span
        return (position+delta).toFloat().coerceIn(0f,(count-1).toFloat())
    }
    fun loadOrder(count:Int,position:Float):List<Int> {
        val s=sample(position,count)
        return (listOf(s.lower,s.upper)+(0 until count).sortedBy{abs(it-position)})
            .filter{it in 0 until count}.distinct()
    }
    fun canInterpolate(a:RadarFrame,b:RadarFrame)=b.time-a.time in 1..MAX_INTERPOLATION_GAP_SECONDS
    fun step(position:Float,direction:Int,available:List<Int>):Float {
        val choices=available.sorted()
        return (if(direction<0)choices.lastOrNull{it<position-.001f} else choices.firstOrNull{it>position+.001f})
            ?.toFloat()?:position
    }

    /** Keep all source frames resident without multiplying native tiles at wide viewports. */
    fun tiles(camera:RadarCamera,width:Float,height:Float,density:Float,maxSources:Int=MAX_SOURCE_TILES,maxZoom:Int=RadarTilePolicy.RADAR_MAX_ZOOM):List<RadarTile> {
        var zoom=maxZoom.coerceIn(0,CwaHighDefinitionRadar.MAX_ZOOM)
        while(true) {
            val tiles=RadarProjection.tiles(camera,width,height,density,zoom)
            if(zoom==0 || tiles.distinctBy{Triple(it.z,it.x,it.y)}.size<=maxSources.coerceAtLeast(1))return tiles
            zoom--
        }
    }
}

/** Rolling provider budget. Disk and memory hits do not consume network requests. */
internal class RadarRequestBudget(private val limit:Int=90,private val windowMillis:Long=60_000L) {
    private val sent=ArrayDeque<Long>()
    @Synchronized fun reserve(now:Long):Long {
        while(sent.isNotEmpty() && now-sent.first()>=windowMillis)sent.removeFirst()
        if(sent.size>=limit)return (sent.first()+windowMillis-now).coerceAtLeast(1)
        sent.addLast(now);return 0
    }
}
