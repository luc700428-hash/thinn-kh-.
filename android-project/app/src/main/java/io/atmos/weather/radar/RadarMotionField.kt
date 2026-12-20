package io.atmos.weather.radar

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.*

/**
 * Measured motion of the rain between two radar pictures, used to compute the pictures in between:
 * each one moves the earlier picture forward and the later one back along this field (see
 * RadarTemporalPainter), so rain bands travel and change shape instead of two pictures being laid
 * over each other.
 */
internal data class RadarFlowGrid(val columns:Int,val rows:Int,val dx:FloatArray,val dy:FloatArray)
internal data class RadarFlowPair(val forward:Map<RadarTile,RadarFlowGrid>,val backward:Map<RadarTile,RadarFlowGrid>)

/**
 * r131: dense optical flow by coarse-to-fine block matching.
 * 1. Each picture is sampled to an intensity field (128 samples per tile) and reduced to 1/2 and
 *    1/4 scale.
 * 2. The motion of the whole rain system is found first at 1/4 scale (up to 40 samples, about 160
 *    pixels of a tile, between two pictures).
 * 3. Every 8 samples a vector is refined from that motion at 1/4, 1/2 and full scale (a small search
 *    at each), so single cells can move differently from the system.
 * 4. A vector that does not match well takes the system's motion (rain that appears or fades still
 *    drifts with its surroundings), and the field is smoothed twice.
 * r124-r130 matched once, at 64 samples, and set every unsure place to "no motion": most of a
 * picture then stayed where it was and the two pictures were simply faded into each other.
 */
internal object RadarMotionField {
    const val SAMPLES=128
    /** Mesh cells along a tile's edge: one vector every [STEP] samples (16 pixels of a 512 tile). */
    const val MESH=16
    const val STEP=SAMPLES/MESH
    private const val RADIUS=4
    private const val GLOBAL_SEARCH=10
    private const val SEARCH_COARSE=3
    private const val SEARCH_FINE=2

    internal data class Field(val width:Int,val height:Int,val values:FloatArray)

    /** Mean of [factor]×[factor] blocks. */
    internal fun reduce(f:Field,factor:Int):Field {
        if(factor<=1)return f
        val w=max(1,f.width/factor);val h=max(1,f.height/factor);val out=FloatArray(w*h)
        for(y in 0 until h)for(x in 0 until w) {
            var sum=0f
            for(j in 0 until factor)for(i in 0 until factor)sum+=f.values[(y*factor+j)*f.width+x*factor+i]
            out[y*w+x]=sum/(factor*factor)
        }
        return Field(w,h,out)
    }

    /** Mismatch of a window around (x,y) in [a] against the window moved by (dx,dy) in [b], 0 = equal. */
    private fun score(a:Field,b:Field,x:Int,y:Int,dx:Int,dy:Int,radius:Int):Float {
        var difference=0f;var activity=0f;var samples=0
        for(py in y-radius..y+radius) {
            if(py !in 0 until a.height)continue
            val qy=py+dy
            if(qy !in 0 until b.height)continue
            for(px in x-radius..x+radius) {
                val qx=px+dx
                if(px !in 0 until a.width||qx !in 0 until b.width)continue
                val first=a.values[py*a.width+px];val second=b.values[qy*b.width+qx]
                difference+=abs(first-second);activity+=max(first,second);samples++
            }
        }
        val size=(2*radius+1)*(2*radius+1)
        return if(samples<size/3||activity<size*.04f)Float.POSITIVE_INFINITY else difference/activity
    }

    /** Whole-picture motion at the coarse scale; (0,0) when nothing moves recognisably, null when empty. */
    internal fun systemMotion(a:Field,b:Field):Pair<Int,Int>? {
        fun cost(dx:Int,dy:Int):Float {
            var difference=0f;var activity=0f
            for(y in 0 until a.height) {
                val qy=y+dy;if(qy !in 0 until b.height)continue
                for(x in 0 until a.width) {
                    val qx=x+dx;if(qx !in 0 until b.width)continue
                    val first=a.values[y*a.width+x];val second=b.values[qy*b.width+qx]
                    difference+=abs(first-second);activity+=max(first,second)
                }
            }
            return if(activity<1f)Float.POSITIVE_INFINITY else difference/activity
        }
        val still=cost(0,0)
        if(!still.isFinite())return null
        var best=still;var bx=0;var by=0
        for(dy in -GLOBAL_SEARCH..GLOBAL_SEARCH)for(dx in -GLOBAL_SEARCH..GLOBAL_SEARCH) {
            if(dx==0&&dy==0)continue
            val c=cost(dx,dy)+.002f*(dx*dx+dy*dy)
            if(c<best){best=c;bx=dx;by=dy}
        }
        // A real shared motion matches clearly better than standing still.
        return if(best<.6f&&best<still*.85f)bx to by else 0 to 0
    }

    private data class Mosaic(val field:Field,val column:Int,val row:Int)
    private fun mosaic(images:Map<RadarTile,ImageBitmap>):Mosaic? {
        if(images.isEmpty())return null
        val left=images.keys.minOf{it.column};val right=images.keys.maxOf{it.column}
        val top=images.keys.minOf{it.y};val bottom=images.keys.maxOf{it.y}
        // Extreme world-wrap views remain bounded and use the normal cross-fade instead.
        if(right-left>=4||bottom-top>=4||images.keys.map{it.z}.distinct().size!=1)return null
        val width=(right-left+1)*SAMPLES;val height=(bottom-top+1)*SAMPLES
        val out=FloatArray(width*height);val pixels=IntArray(SAMPLES*SAMPLES)
        images.forEach{(tile,image)->
            val original=image.asAndroidBitmap()
            val small=Bitmap.createScaledBitmap(original,SAMPLES,SAMPLES,true)
            small.getPixels(pixels,0,SAMPLES,0,0,SAMPLES,SAMPLES)
            for(y in 0 until SAMPLES)for(x in 0 until SAMPLES) {
                val color=pixels[y*SAMPLES+x];val alpha=(color ushr 24)/255f
                val green=(color ushr 8)and 255
                // Stronger echoes (less green: yellow, red, purple) weigh more, so cores line up.
                out[((tile.y-top)*SAMPLES+y)*width+(tile.column-left)*SAMPLES+x]=alpha*(1f+.25f*(255-green)/255f)
            }
            if(small!==original)small.recycle()
        }
        return Mosaic(Field(width,height,out),left,top)
    }

    /** Dense vectors (in full-scale samples) every [STEP] samples, for [from] → [to]. */
    internal fun dense(from:Field,to:Field,checkActive:()->Unit={}):Pair<FloatArray,FloatArray> {
        val half=reduce(from,2);val halfTo=reduce(to,2)
        val quarter=reduce(from,4);val quarterTo=reduce(to,4)
        val columns=from.width/STEP+1;val rows=from.height/STEP+1
        val dx=FloatArray(columns*rows);val dy=FloatArray(columns*rows)
        val system=systemMotion(quarter,quarterTo)?:return dx to dy
        val sx=system.first*4f;val sy=system.second*4f
        fun search(a:Field,b:Field,x:Int,y:Int,startX:Int,startY:Int,range:Int):Triple<Int,Int,Float> {
            var best=score(a,b,x,y,startX,startY,RADIUS);var bx=startX;var by=startY
            for(j in -range..range)for(i in -range..range) {
                if(i==0&&j==0)continue
                val c=score(a,b,x,y,startX+i,startY+j,RADIUS)+.0015f*(i*i+j*j)
                if(c<best){best=c;bx=startX+i;by=startY+j}
            }
            return Triple(bx,by,best)
        }
        for(gy in 0 until rows) {
            checkActive()
            for(gx in 0 until columns) {
                val x=min(gx*STEP,from.width-1);val y=min(gy*STEP,from.height-1)
                // r132: also search around "no motion", so parts that stand still (land, coast,
                // fixed echoes) are not dragged along with the moving system.
                val moving=search(quarter,quarterTo,x/4,y/4,system.first,system.second,SEARCH_COARSE)
                val q=if(system.first==0&&system.second==0)moving
                    else search(quarter,quarterTo,x/4,y/4,0,0,SEARCH_COARSE).let{still->if(still.third<moving.third)still else moving}
                val h=search(half,halfTo,x/2,y/2,q.first*2,q.second*2,SEARCH_FINE)
                val f=search(from,to,x,y,h.first*2,h.second*2,SEARCH_FINE)
                val i=gy*columns+gx
                if(f.third.isFinite()&&f.third<.5f){dx[i]=f.first.toFloat();dy[i]=f.second.toFloat()}
                else {dx[i]=sx;dy[i]=sy}
            }
        }
        repeat(2){smooth(dx,columns,rows);smooth(dy,columns,rows)}
        return dx to dy
    }

    private fun smooth(v:FloatArray,columns:Int,rows:Int) {
        val copy=v.copyOf()
        for(y in 0 until rows)for(x in 0 until columns) {
            var sum=0f;var n=0
            for(j in -1..1)for(i in -1..1) {
                val xx=x+i;val yy=y+j
                if(xx in 0 until columns&&yy in 0 until rows){sum+=copy[yy*columns+xx];n++}
            }
            v[y*columns+x]=sum/n
        }
    }

    fun estimate(first:Map<RadarTile,ImageBitmap>,second:Map<RadarTile,ImageBitmap>,checkActive:()->Unit={}):RadarFlowPair? {
        if(first.keys!=second.keys)return null
        val a=mosaic(first)?:return null;val b=mosaic(second)?:return null
        if(a.column!=b.column||a.row!=b.row||a.field.width!=b.field.width||a.field.height!=b.field.height)return null
        fun calculate(from:Mosaic,to:Mosaic,images:Map<RadarTile,ImageBitmap>):Map<RadarTile,RadarFlowGrid> {
            val columns=from.field.width/STEP+1
            val (dx,dy)=dense(from.field,to.field,checkActive)
            return images.mapValues{(tile,image)->
                val vx=FloatArray((MESH+1)*(MESH+1));val vy=FloatArray(vx.size)
                for(y in 0..MESH)for(x in 0..MESH) {
                    val sample=((tile.y-from.row)*MESH+y)*columns+(tile.column-from.column)*MESH+x
                    vx[y*(MESH+1)+x]=dx[sample]*image.width/SAMPLES
                    vy[y*(MESH+1)+x]=dy[sample]*image.height/SAMPLES
                }
                RadarFlowGrid(MESH,MESH,vx,vy)
            }
        }
        val forward=calculate(a,b,first);checkActive()
        return RadarFlowPair(forward,calculate(b,a,second))
    }
}
