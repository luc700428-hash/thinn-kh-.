package io.atmos.weather.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 一鏡到底: how a page travels between the thing that was tapped and the whole screen.
 *
 * A page spreads out of the small round spot under the finger, never out of the whole row that was
 * tapped: a drop that grows the same way in all directions, reaches the near edges first and the far
 * ones last, stays round for as long as it can, and lands with a bounce. It closes back into the same
 * spot. On a tablet or an unfolded foldable held sideways the page is instead pulled out of that spot
 * like liquid, and drawn back into it ([FluidWarp]).
 *
 * Only layer properties change per frame, and while it moves the page is one picture on the graphics
 * chip, so it is never laid out, recomposed or drawn again and runs at the top refresh rate.
 */
object FluidMotion {
    /** The page's springs: [x] is its breath (how near it is), [w] and [h] how far the drop has spread sideways and up and down. */
    internal class Springs(val x:SpringSpec<Float>,val y:SpringSpec<Float>,val w:SpringSpec<Float>,val h:SpringSpec<Float>)
    private fun s(damping:Float,stiffness:Float,near:Float=.0006f)=spring(damping,stiffness,near)
    internal val opening=Springs(s(.48f,205f),s(1f,280f),s(.66f,150f),s(.70f,128f))
    internal val closing=Springs(s(1f,300f,.0012f),s(1f,300f,.0012f),s(.98f,290f,.0012f),s(1f,250f,.0012f))
    internal val pulling=s(1f,118f).let{Springs(it,it,it,it)}
    internal val sucking=s(1f,140f,.0012f).let{Springs(it,it,it,it)}

    /** How far the back swipe draws the page in, and how round its corners get (dp). */
    const val HELD=.10f
    const val HELD_CORNER_DP=36f
    /** The spot under the finger a page comes out of (dp): never smaller, never larger. */
    const val SPOT_MIN_DP=44f
    const val SPOT_MAX_DP=76f
    /** How small the page starts inside the drop, and how far it swings past its size as it lands. */
    const val DEPTH=.12f
    const val BOUNCE=.16f
    /** What lies behind comes a little closer while a page opens over it, as if the camera moved in. */
    const val CAMERA=.05f
    const val DIM=.32f

    private var depth=0f
    /** A layer order that only grows: whatever opens now lies over everything opened before. */
    internal fun nextDepth():Float {depth+=1f;return depth}

    private var travelling=0
    /** While a page travels its pictures hold still, so the page stays one finished picture. */
    val busy:Boolean get()=travelling>0
    /**
     * Everything that moves in [block] shares one clock that never leaps: when a frame comes late (a
     * page that is only just being built), the motion goes on from where it was instead of skipping the
     * part nobody saw.
     */
    suspend fun <T> moving(block:suspend ()->T):T {
        travelling++
        try {
            val real=currentCoroutineContext()[MonotonicFrameClock]?:return block()
            return withContext(SteadyClock(real)){block()}
        } finally {travelling--}
    }

    /**
     * The drop at one moment, in the layer's pixels: its four edges, the point ([cx], [cy]) it spreads
     * from, how round each quarter is (1 an ellipse, 0 as round as the screen: [corners]), and the page inside it ([scale], [x], [y]).
     */
    data class Pose(val left:Float,val top:Float,val right:Float,val bottom:Float,val cx:Float,val cy:Float,
        val roundLT:Float,val roundRT:Float,val roundRB:Float,val roundLB:Float,val corners:ScreenCorners,
        val scale:Float,val x:Float,val y:Float,val alpha:Float,val still:Boolean,
        /** How solid the bare drop is under the page. */
        val paper:Float=1f) {
        val width:Float get()=right-left
        val height:Float get()=bottom-top
        /** The same drop as the page's own pixels see it, before it is scaled. */
        fun inside():Pose=copy(left=(left-x)/scale,top=(top-y)/scale,right=(right-x)/scale,bottom=(bottom-y)/scale,cx=(cx-x)/scale,cy=(cy-y)/scale,corners=corners.let{ScreenCorners(it.lt/scale,it.rt/scale,it.rb/scale,it.lb/scale)})
        /** One radius for phones that can only cut round rectangles on the chip (before Android 13). */
        val plainCorner:Float get()=maxOf(corners.most,minOf(width,height)/2f*(roundLT+roundRT+roundRB+roundLB)/4f).coerceIn(0f,minOf(width,height).coerceAtLeast(0f)/2f)
        fun path(to:androidx.compose.ui.graphics.Path=androidx.compose.ui.graphics.Path()):androidx.compose.ui.graphics.Path {
            val l=cx-left;val r=right-cx;val t=cy-top;val b=bottom-cy
            // A quarter of an ellipse in each corner, as large as that corner is still far from its place.
            fun rx(e:Float,k:Float,c:Float)=maxOf(e*k,c).coerceIn(0f,e.coerceAtLeast(0f))
            val c=corners
            val ax=rx(l,roundLT,c.lt);val ay=rx(t,roundLT,c.lt);val bx=rx(r,roundRT,c.rt);val by=rx(t,roundRT,c.rt);val dx=rx(r,roundRB,c.rb);val dy=rx(b,roundRB,c.rb);val ex=rx(l,roundLB,c.lb);val ey=rx(b,roundLB,c.lb);val q=1f-.5523f
            to.reset();to.moveTo(left+ax,top);to.lineTo(right-bx,top);to.cubicTo(right-bx*q,top,right,top+by*q,right,top+by)
            to.lineTo(right,bottom-dy);to.cubicTo(right,bottom-dy*q,right-dx*q,bottom,right-dx,bottom)
            to.lineTo(left+ex,bottom);to.cubicTo(left+ex*q,bottom,left,bottom-ey*q,left,bottom-ey)
            to.lineTo(left,top+ay);to.cubicTo(left,top+ay*q,left+ax*q,top,left+ax,top);to.close()
            return to
        }
    }
    /** How far along each spring is: 0 in the tapped thing, 1 the whole page (a little more as it lands). */
    data class Grown(val x:Float,val y:Float,val w:Float,val h:Float) {
        constructor(all:Float):this(all,all,all,all)
        val whole:Boolean get()=x==1f&&y==1f&&w==1f&&h==1f
    }

    /** Where a page rests: the whole of [frame], or drawn in like a held card while a back swipe is under way. */
    fun rest(frame:Rect,held:Float,pullX:Float,pullY:Float):Rect {
        val g=held.coerceIn(0f,1f).let{1f-(1f-it)*(1f-it)};if(g<=0f)return frame
        val inX=frame.width*HELD*g/2f;val inY=frame.height*HELD*g/2f
        // It leans towards the finger, never out of its frame.
        val x=(pullX*.06f).coerceIn(-inX*.8f,inX*.8f);val y=(pullY*.10f).coerceIn(-inY*.8f,inY*.8f)
        return Rect(frame.left+inX+x,frame.top+inY+y,frame.right-inX+x,frame.bottom-inY+y)
    }
    /** What the page comes out of: the spot [box], or one in the middle. Never thinner than a finger, never outside [frame]. */
    fun source(box:Rect?,frame:Rect):Rect {
        val b=box?:Rect(frame.center,minOf(frame.width,frame.height)*.06f)
        val w=b.width.coerceIn(24f,maxOf(24f,frame.width));val h=b.height.coerceIn(24f,maxOf(24f,frame.height))
        val x=b.center.x.coerceIn(frame.left,frame.right);val y=b.center.y.coerceIn(frame.top,frame.bottom)
        return Rect(x-w/2,y-h/2,x+w/2,y+h/2)
    }
    /** The round spot of what was tapped that lies under the finger [at]. */
    fun spot(box:Rect,at:Offset,density:Float):Rect {
        val side=minOf(box.width,box.height).coerceIn(SPOT_MIN_DP*density,SPOT_MAX_DP*density);val r=side/2f
        fun put(v:Float,a:Float,b:Float)=if(b-a<=side)(a+b)/2f else v.coerceIn(a+r,b-r)
        return Rect(Offset(put(at.x,box.left,box.right),put(at.y,box.top,box.bottom)),r)
    }
    /** Grows like a drop: as fast in every direction until an edge is near, then easing into it. */
    private fun reach(k:Float,far:Float,most:Float):Float {
        if(far<=.5f)return if(k>0f)1f else 0f
        fun q(u:Float):Float {val v=u*u;return u/kotlin.math.sqrt(kotlin.math.sqrt(1f+v*v))}
        val a=1.30f*most/far;return q(k*a)/q(a)
    }
    /** The corners a page wears on its way: the screen's own, so the two run parallel; on a square screen it rounds off once it is held back. */
    internal fun worn(screen:ScreenCorners,density:Float,held:Float):ScreenCorners {
        val soft=HELD_CORNER_DP*density*(held*5f).coerceIn(0f,1f);fun c(own:Float)=if(own>=4f*density)own else maxOf(own,soft)
        return ScreenCorners(c(screen.lt),c(screen.rt),c(screen.rb),c(screen.lb))
    }
    /** The springs swing back a little after they land; the edges and the page's size no longer follow them there. */
    private const val EARLY=1.05f

    /**
     * The page at [g] between [box], the spot it comes out of (null: the middle), and [frame], where
     * the page belongs. [held] is the back swipe's progress and [pullX], [pullY] how far the finger went.
     */
    fun pose(g:Grown,box:Rect?,frame:Rect,density:Float,held:Float=0f,pullX:Float=0f,pullY:Float=0f,reduce:Boolean=false,screen:ScreenCorners=ScreenCorners.NONE):Pose {
        if(reduce)return Pose(frame.left,frame.top,frame.right,frame.bottom,frame.center.x,frame.center.y,0f,0f,0f,0f,screen,1f,0f,0f,g.w.coerceIn(0f,1f),g.w>=1f)
        val from=source(box,frame);val to=rest(frame,held,pullX,pullY);val cx=from.center.x.coerceIn(to.left,to.right);val cy=from.center.y.coerceIn(to.top,to.bottom)
        fun mix(a:Float,b:Float,k:Float)=a+(b-a)*k
        val w=(g.w*EARLY).coerceAtLeast(0f).let{if(g.w<=1f)it.coerceAtMost(1f) else 1f};val h=(g.h*EARLY).coerceAtLeast(0f).let{if(g.h<=1f)it.coerceAtMost(1f) else 1f}
        val dl=from.left-to.left;val dr=to.right-from.right;val dt=from.top-to.top;val db=to.bottom-from.bottom;val most=maxOf(maxOf(dl,dr),maxOf(dt,db),1f)
        val kl=reach(w,dl,most);val kr=reach(w,dr,most);val kt=reach(h,dt,most);val kb=reach(h,db,most)
        fun round(a:Float,b:Float):Float {val q=((a*b-.30f)/.70f).coerceIn(0f,1f);return 1f-q*q*(3f-2f*q)}
        // The page inside comes nearer while the drop opens, swings a little past its size and settles.
        val near=if(g.x<1f)1f-DEPTH*(1f-(g.x*EARLY).coerceIn(0f,1f)) else 1f+(g.x-1f)*BOUNCE
        val hold=to.width/frame.width.coerceAtLeast(1f);val scale=near*hold
        return Pose(mix(from.left,to.left,kl),mix(from.top,to.top,kt),mix(from.right,to.right,kr),mix(from.bottom,to.bottom,kb),cx,cy,
            round(kl,kt),round(kr,kt),round(kr,kb),round(kl,kb),worn(screen,density,held),
            scale,cx+(to.left-frame.left*hold-cx)*near,cy+(to.top-frame.top*hold-cy)*near,FluidWarp.ease((g.w-.03f)/.30f),g.whole&&held<=0f,(g.w/.045f).coerceIn(0f,1f))
    }
    fun pose(p:Float,box:Rect?,width:Float,height:Float,density:Float,held:Float=0f,pullX:Float=0f,pullY:Float=0f,reduce:Boolean=false,screen:ScreenCorners=ScreenCorners.NONE)=
        pose(Grown(p),box,Rect(0f,0f,width,height),density,held,pullX,pullY,reduce,screen)
}

/** Time for one motion: as real time, but a frame that came late never counts for more than [LEAP]. */
internal class SteadyClock(private val real:MonotonicFrameClock):MonotonicFrameClock {
    private var last=Long.MIN_VALUE;private var shown=0L
    override suspend fun <R> withFrameNanos(onFrame:(Long)->R):R=real.withFrameNanos{now->
        if(last==Long.MIN_VALUE)shown=now else if(now>last)shown+=(now-last).coerceAtMost(LEAP)
        last=now;onFrame(shown)
    }
    companion object {const val LEAP=24_000_000L}
}

/** One page's way out and back: its four springs, which can be sent the other way at any moment. */
@Stable internal class FluidTravel(start:Float=0f) {
    private val x=Animatable(start);private val y=Animatable(start);private val w=Animatable(start);private val h=Animatable(start)
    /** Pulled out and drawn back in like liquid ([FluidWarp]) instead of growing as a card. */
    var liquid by mutableStateOf(false)
    val value:Float get()=w.value
    val target:Float get()=w.targetValue
    val running:Boolean get()=w.isRunning||h.isRunning||x.isRunning||y.isRunning
    val grown:FluidMotion.Grown get()=FluidMotion.Grown(x.value,y.value,w.value,h.value)
    suspend fun snap(to:Float) {x.snapTo(to);y.snapTo(to);w.snapTo(to);h.snapTo(to)}
    /** [arrived] is told once, when the eye sees the page land (the springs settle a little later). */
    suspend fun go(open:Boolean,arrived:()->Unit={}) {
        val to=if(open)1f else 0f
        val s=if(liquid)if(open)FluidMotion.pulling else FluidMotion.sucking else if(open)FluidMotion.opening else FluidMotion.closing
        FluidMotion.moving{coroutineScope {
            launch{x.animateTo(to,s.x)};launch{y.animateTo(to,s.y)};launch{h.animateTo(to,s.h)}
            var told=false
            launch{w.animateTo(to,s.w){if(!told&&kotlin.math.abs(value-to)<.035f){told=true;arrived()}};if(!told)arrived()}
        }}
    }
}

/** What a page's layer has to look like right now. Worn by the page itself and, once it has closed, by its picture. */
internal class FluidLook(val alpha:Float,val scale:Float,val x:Float,val y:Float,val drop:FluidMotion.Pose?,val effect:RenderEffect?,val still:Boolean,private val sheet:FluidMotion.Pose?=null) {
    /**
     * The drop is a clean sheet of [colour] before it is a page: what is written on it only appears
     * once there is room to read it, so two texts never lie on top of each other. Drawn under the page.
     */
    fun paper(on:DrawScope,colour:androidx.compose.ui.graphics.Color) {
        val p=sheet?:return;if(alpha>=1f||p.paper<=0f||p.width<=0f||p.height<=0f)return
        if(DropShape.free)on.drawPath(p.path(),colour,p.paper)
        else on.drawRoundRect(colour,Offset(p.left,p.top),Size(p.width,p.height),androidx.compose.ui.geometry.CornerRadius(p.plainCorner),alpha=p.paper)
    }
    companion object {
        /**
         * [size] is the layer's, [frame] the page's place in it (the whole layer for a full page, the
         * sheet for a sheet). [box] is what was tapped, in the layer's own pixels.
         */
        fun of(travel:FluidTravel,size:Size,frame:Rect?,box:Rect?,density:Float,held:Float,pull:Offset,reduce:Boolean,screen:ScreenCorners=ScreenCorners.NONE):FluidLook {
            val place=frame?:Rect(Offset.Zero,size);val g=travel.grown;val corners=screen.of(place,size)
            val pose=FluidMotion.pose(g,box,place,density,held,pull.x,pull.y,reduce,corners)
            if(pose.still||size.width<=0f||place.width<=0f)return FluidLook(pose.alpha,1f,0f,0f,null,null,true)
            if(reduce)return FluidLook(pose.alpha,1f,0f,0f,null,null,false)
            if(travel.liquid)FluidWarp.effect(1f-g.w.coerceIn(0f,1f),size,place,FluidMotion.rest(place,held,pull.x,pull.y),FluidMotion.source(box,place),
                maxOf(FluidMotion.worn(corners,density,held).most,16f*density*((1f-g.w)*8f).coerceIn(0f,1f)))?.let{
                return FluidLook(1f,1f,0f,0f,null,it,false)}
            return FluidLook(pose.alpha,pose.scale,pose.x,pose.y,pose.inside(),null,false,pose)
        }
    }
}

/** Lays a page on its [look]: cut to the drop, drawn once and moved as one picture. */
internal fun GraphicsLayerScope.wear(look:FluidLook) {
    alpha=look.alpha;scaleX=look.scale;scaleY=look.scale;translationX=look.x;translationY=look.y
    transformOrigin=TransformOrigin(0f,0f)
    if(look.drop!=null){shape=DropShape(look.drop);clip=true} else {shape=RectangleShape;clip=false}
    renderEffect=look.effect
    // The page is kept as a picture while it travels: letters are not cut anew for every size it passes.
    // (Emulators that draw in software lose track of such pictures, so there it is drawn directly.)
    compositingStrategy=if(look.still)androidx.compose.ui.graphics.CompositingStrategy.Auto
        else if(LiquidGlassKit.softwareRenderedDevice)androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        else androidx.compose.ui.graphics.CompositingStrategy.Offscreen
}
/** The same for the picture a closed page leaves behind. */
internal fun androidx.compose.ui.graphics.layer.GraphicsLayer.wear(look:FluidLook,fade:Float=1f) {
    alpha=look.alpha*fade;scaleX=look.scale;scaleY=look.scale;translationX=look.x;translationY=look.y;pivotOffset=Offset.Zero
    val drop=look.drop
    if(drop==null){setRectOutline();clip=false} else {
        if(DropShape.free)setPathOutline(drop.path()) else setRoundRectOutline(Offset(drop.left,drop.top),Size(drop.width.coerceAtLeast(0f),drop.height.coerceAtLeast(0f)),drop.plainCorner)
        clip=true
    }
    renderEffect=look.effect;compositingStrategy=androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
}
/** The part of a page that shows. From Android 13 on the chip cuts along any curve; before that, along a round rectangle. */
private data class DropShape(val drop:FluidMotion.Pose):androidx.compose.ui.graphics.Shape {
    override fun createOutline(size:Size,layoutDirection:androidx.compose.ui.unit.LayoutDirection,density:androidx.compose.ui.unit.Density)=
        if(free)androidx.compose.ui.graphics.Outline.Generic(drop.path())
        else androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(Rect(drop.left,drop.top,drop.right,drop.bottom),androidx.compose.ui.geometry.CornerRadius(drop.plainCorner)))
    companion object {val free:Boolean get()=android.os.Build.VERSION.SDK_INT>=33}
}

/**
 * Tablets and unfolded foldables held sideways: the page is pulled out of what was tapped and drawn
 * back into it. The side nearest to it goes first, narrowing into a neck, and the rest follows. The
 * page itself is bent on the graphics chip, line by line, so nothing is laid out or drawn again.
 */
internal object FluidWarp {
    /** Which way it is drawn in: along the height or the width, towards the end or the start. */
    data class Way(val sideways:Boolean,val back:Boolean)
    fun way(box:Rect,rest:Rect):Way {
        val nx=(box.center.x-rest.center.x)/(rest.width/2f).coerceAtLeast(1f);val ny=(box.center.y-rest.center.y)/(rest.height/2f).coerceAtLeast(1f)
        return if(kotlin.math.abs(ny)*1.15f>=kotlin.math.abs(nx))Way(false,ny<0f) else Way(true,nx<0f)
    }
    private fun mix(a:Float,b:Float,k:Float)=a+(b-a)*k
    fun ease(v:Float):Float {val x=v.coerceIn(0f,1f);return x*x*x*(x*(x*6f-15f)+10f)}
    /** [r] seen so that the page is drawn in downwards. */
    private fun turned(r:Rect,size:Size,way:Way):Rect {
        val a=if(way.sideways)Rect(r.top,r.left,r.bottom,r.right) else r
        val length=if(way.sideways)size.width else size.height
        return if(way.back)Rect(a.left,length-a.bottom,a.right,length-a.top) else a
    }
    /** Where the page's point at [u], [v] (0…1, along the way it is drawn in) lies at [t] (0 open, 1 drawn in). As the shader has it, for the tests. */
    fun point(u:Float,v:Float,t:Float,page:Rect,box:Rect):Offset {
        val far=mix(page.top,box.top,ease((t-.22f)/.78f));val near=mix(page.bottom,box.bottom,ease(t/.62f))
        val y=mix(far,near,v);val d=((near-y)/page.height).coerceIn(0f,1f);val neck=ease(t*2f-d)
        return Offset(mix(mix(page.left,box.left,neck),mix(page.right,box.right,neck),u),y)
    }
    private var shader:android.graphics.RuntimeShader?=null
    private var broken=false
    /** Phones with Android 13 or later bend pages on the chip; elsewhere they grow as cards. */
    val available:Boolean get()=!broken&&android.os.Build.VERSION.SDK_INT>=33&&!LiquidGlassKit.softwareRenderedDevice
    fun effect(t:Float,size:Size,frame:Rect,rest:Rect,box:Rect,corner:Float):RenderEffect? {
        if(android.os.Build.VERSION.SDK_INT<33||!available)return null
        return try {
            val s=shader?:android.graphics.RuntimeShader(SOURCE).also{shader=it}
            val way=way(box,rest);val length=if(way.sideways)size.width else size.height
            fun put(name:String,r:Rect)=turned(r,size,way).let{s.setFloatUniform(name,it.left,it.top,it.right,it.bottom)}
            put("page",rest);put("box",box);put("src",frame)
            s.setFloatUniform("t",t);s.setFloatUniform("len",length);s.setFloatUniform("corner",corner)
            s.setFloatUniform("side",if(way.sideways)1f else 0f);s.setFloatUniform("back",if(way.back)1f else 0f)
            android.graphics.RenderEffect.createRuntimeShaderEffect(s,"content").asComposeRenderEffect()
        } catch(_:RuntimeException){broken=true;null}
    }
    private const val SOURCE="""
uniform shader content;
uniform float4 page; uniform float4 box; uniform float4 src;
uniform float t; uniform float len; uniform float corner; uniform float side; uniform float back;
float ease(float v){ float x=clamp(v,0.0,1.0); return x*x*x*(x*(x*6.0-15.0)+10.0); }
half4 at(float2 c){
  c=clamp(c,src.xy+0.5,src.zw-0.5);
  if(back>0.5) c.y=len-c.y;
  return content.eval(side>0.5?c.yx:c);
}
half4 main(float2 p){
  float2 q=side>0.5?p.yx:p;
  if(back>0.5) q.y=len-q.y;
  float far=mix(page.y,box.y,ease((t-0.22)/0.78));
  float near=mix(page.w,box.w,ease(t/0.62));
  if(q.y<far-1.0||q.y>near+1.0) return half4(0.0);
  float d=clamp((near-q.y)/max(page.w-page.y,1.0),0.0,1.0);
  float neck=ease(t*2.0-d);
  float l=mix(page.x,box.x,neck); float r=mix(page.z,box.z,neck);
  float w=max(r-l,1.0); float h=max(near-far,1.0);
  float c=min(corner,0.5*min(w,h));
  float2 e=float2(max(l+c-q.x,q.x-(r-c)),max(far+c-q.y,q.y-(near-c)));
  float edge=length(max(e,float2(0.0)))+min(max(e.x,e.y),0.0)-c;
  float a=clamp(0.5-edge,0.0,1.0);
  if(a<=0.0) return half4(0.0);
  float2 g=(src.zw-src.xy)/float2(w,h);
  float2 s=src.xy+(q-float2(l,far))*g;
  half4 col;
  if(max(g.x,g.y)<1.25) col=at(s);
  else {
    col=at(s+float2(-0.375,-0.125)*g)+at(s+float2(0.125,-0.375)*g)+at(s+float2(0.375,0.125)*g)+at(s+float2(-0.125,0.375)*g);
    if(max(g.x,g.y)>3.0) col=(col+at(s+float2(-0.45,0.45)*g)+at(s+float2(0.45,-0.45)*g)+at(s+float2(-0.05,-0.05)*g)+at(s+float2(0.45,0.45)*g))*0.125;
    else col*=0.25;
  }
  // What was tapped takes over from the last of it.
  return col*half(a*(1.0-smoothstep(0.90,1.0,t)));
}
"""
}
