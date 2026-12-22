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

    private data class Mosaic(val field:Field,val column:Int,val row:Int,val samples:Int)
    /**
     * Samples per tile for a view [span] tiles across: full detail up to 4 tiles, half beyond (26.1:
     * a wide view used to give up and fade the pictures into each other), none past 8.
     */
    internal fun samplesFor(span:Int):Int?=when{span<=4->SAMPLES;span<=8->SAMPLES/2;else->null}
    private fun mosaic(images:Map<RadarTile,ImageBitmap>):Mosaic? {
        if(images.isEmpty())return null
        val left=images.keys.minOf{it.column};val right=images.keys.maxOf{it.column}
        val top=images.keys.minOf{it.y};val bottom=images.keys.maxOf{it.y}
        if(images.keys.map{it.z}.distinct().size!=1)return null
        val samples=samplesFor(maxOf(right-left+1,bottom-top+1))?:return null
        val width=(right-left+1)*samples;val height=(bottom-top+1)*samples
        val out=FloatArray(width*height);val pixels=IntArray(samples*samples)
        images.forEach{(tile,image)->
            val original=image.asAndroidBitmap()
            val small=Bitmap.createScaledBitmap(original,samples,samples,true)
            small.getPixels(pixels,0,samples,0,0,samples,samples)
            for(y in 0 until samples)for(x in 0 until samples) {
                val color=pixels[y*samples+x];val alpha=(color ushr 24)/255f
                val green=(color ushr 8)and 255
                // Stronger echoes (less green: yellow, red, purple) weigh more, so cores line up.
                out[((tile.y-top)*samples+y)*width+(tile.column-left)*samples+x]=alpha*(1f+.25f*(255-green)/255f)
            }
            if(small!==original)small.recycle()
        }
        return Mosaic(Field(width,height,out),left,top,samples)
    }

    /** Bilinear value of a vector grid ([columns]×[rows] points, [step] samples apart) at (x, y) samples. */
    private fun sample(v:FloatArray,columns:Int,rows:Int,step:Int,x:Float,y:Float):Float {
        val gx=(x/step).coerceIn(0f,(columns-1).toFloat());val gy=(y/step).coerceIn(0f,(rows-1).toFloat())
        val x0=gx.toInt().coerceAtMost(columns-2).coerceAtLeast(0);val y0=gy.toInt().coerceAtMost(rows-2).coerceAtLeast(0)
        if(columns<2||rows<2)return v[0]
        val u=gx-x0;val w=gy-y0
        val a=v[y0*columns+x0];val b=v[y0*columns+x0+1];val c=v[(y0+1)*columns+x0];val d=v[(y0+1)*columns+x0+1]
        return (a*(1-u)+b*u)*(1-w)+(c*(1-u)+d*u)*w
    }

    /**
     * 26.1: the motion back from the later picture, worked out from the forward motion (where did
     * the rain now at each point come from), so both pictures travel along one and the same path.
     * Measured separately, the two could disagree a little and the in-between pictures showed the
     * rain twice, softly, which looked like a blur between two pictures.
     */
    internal fun inverse(dx:FloatArray,dy:FloatArray,columns:Int,rows:Int,step:Int):Pair<FloatArray,FloatArray> {
        val bx=FloatArray(dx.size);val by=FloatArray(dy.size)
        for(gy in 0 until rows)for(gx in 0 until columns) {
            val px=(gx*step).toFloat();val py=(gy*step).toFloat()
            // q + F(q) = p, found by a few fixed-point steps from q = p − F(p).
            var qx=px-sample(dx,columns,rows,step,px,py);var qy=py-sample(dy,columns,rows,step,px,py)
            repeat(4){
                val fx=sample(dx,columns,rows,step,qx,qy);val fy=sample(dy,columns,rows,step,qx,qy)
                qx=px-fx;qy=py-fy
            }
            val i=gy*columns+gx;bx[i]=qx-px;by[i]=qy-py
        }
        return bx to by
    }

    /** Dense vectors (in full-scale samples) every [STEP] samples, for [from] → [to]. */
    internal fun dense(from:Field,to:Field,checkActive:()->Unit={},step:Int=STEP):Pair<FloatArray,FloatArray> {
        val half=reduce(from,2);val halfTo=reduce(to,2)
        val quarter=reduce(from,4);val quarterTo=reduce(to,4)
        val columns=from.width/step+1;val rows=from.height/step+1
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
                val x=min(gx*step,from.width-1);val y=min(gy*step,from.height-1)
                // r132: also search around "no motion", so parts that stand still (land, coast,
                // fixed echoes) are not dragged along with the moving system.
                val moving=search(quarter,quarterTo,x/4,y/4,system.first,system.second,SEARCH_COARSE)
                val q=if(system.first==0&&system.second==0)moving
                    else search(quarter,quarterTo,x/4,y/4,0,0,SEARCH_COARSE).let{still->if(still.third<moving.third)still else moving}
                val h=search(half,halfTo,x/2,y/2,q.first*2,q.second*2,SEARCH_FINE)
                val f=search(from,to,x,y,h.first*2,h.second*2,SEARCH_FINE)
                val i=gy*columns+gx
                if(f.third.isFinite()&&f.third<.5f){
                    // 26.1: a fraction of a sample from the shape of the match around the best
                    // whole-sample shift, so slow rain glides instead of stepping a sample at a time.
                    fun sub(minus:Float,plus:Float):Float {
                        if(!minus.isFinite()||!plus.isFinite())return 0f
                        val curve=minus-2f*f.third+plus
                        return if(curve>1e-5f)((minus-plus)/(2f*curve)).coerceIn(-.5f,.5f) else 0f
                    }
                    dx[i]=f.first+sub(score(from,to,x,y,f.first-1,f.second,RADIUS),score(from,to,x,y,f.first+1,f.second,RADIUS))
                    dy[i]=f.second+sub(score(from,to,x,y,f.first,f.second-1,RADIUS),score(from,to,x,y,f.first,f.second+1,RADIUS))
                }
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

    fun estimate(first0:Map<RadarTile,ImageBitmap>,second0:Map<RadarTile,ImageBitmap>,checkActive:()->Unit={}):RadarFlowPair? {
        // 26.1: tiles present in both pictures (one missing tile no longer stops the motion).
        val shared=first0.keys.intersect(second0.keys)
        if(shared.isEmpty())return null
        val first=first0.filterKeys{it in shared};val second=second0.filterKeys{it in shared}
        val a=mosaic(first)?:return null;val b=mosaic(second)?:return null
        if(a.column!=b.column||a.row!=b.row||a.field.width!=b.field.width||a.field.height!=b.field.height)return null
        val samples=a.samples;val step=samples/MESH
        val columns=a.field.width/step+1;val rows=a.field.height/step+1
        val (fx,fy)=dense(a.field,b.field,checkActive,step);checkActive()
        val (bx,by)=inverse(fx,fy,columns,rows,step)
        fun grids(dx:FloatArray,dy:FloatArray,from:Mosaic,images:Map<RadarTile,ImageBitmap>):Map<RadarTile,RadarFlowGrid> =
            images.mapValues{(tile,image)->
                val vx=FloatArray((MESH+1)*(MESH+1));val vy=FloatArray(vx.size)
                for(y in 0..MESH)for(x in 0..MESH) {
                    val at=((tile.y-from.row)*MESH+y)*columns+(tile.column-from.column)*MESH+x
                    vx[y*(MESH+1)+x]=dx[at]*image.width/samples
                    vy[y*(MESH+1)+x]=dy[at]*image.height/samples
                }
                RadarFlowGrid(MESH,MESH,vx,vy)
            }
        return RadarFlowPair(grids(fx,fy,a,first),grids(bx,by,b,second))
    }
}
