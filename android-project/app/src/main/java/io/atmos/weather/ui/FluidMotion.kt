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
 * The page itself makes the whole way, never a blank drop in its place: it leaves the spot under the
 * finger as a small picture of itself, flies along a parabola like something thrown and grows into
 * the screen; closed, the same page flies back along the same curve and melts into what was tapped.
 * On a tablet or an unfolded foldable held sideways the page is instead pulled out of that spot like
 * liquid, and drawn back into it ([FluidWarp]).
 *
 * Only layer properties change per frame, and while it moves the page is one picture on the graphics
 * chip, so it is never laid out, recomposed or drawn again and runs at the top refresh rate. That
 * holds only as long as nothing on it believes it has moved ([PageAnchor]), its first picture is
 * done before it sets out ([awaitPicture]) and what moves around it rests ([DecorFrames.rest]).
 */
object FluidMotion {
    /** The page's springs: [at] carries it along its curve, [size] makes it larger. */
    internal class Springs(val at:SpringSpec<Float>,val size:SpringSpec<Float>)
    private fun s(damping:Float,stiffness:Float,near:Float=.0006f)=spring(damping,stiffness,near)
    internal val opening=Springs(s(1f,300f),s(.80f,190f))
    /** Going home it is small first and then flies, so the curve is seen. It arrives with speed and is gone at once: a spring that creeps to its end looks stuck. */
    internal val closing=Springs(s(.86f,215f,.0012f),s(.84f,265f,.0012f))
    internal val pulling=s(1f,118f).let{Springs(it,it)}
    internal val sucking=s(1f,140f,.0012f).let{Springs(it,it)}

    /** How far the back swipe draws the page in, and how round its corners get (dp). */
    const val HELD=.10f
    const val HELD_CORNER_DP=36f
    /** The spot under the finger a page comes out of (dp): never smaller, never larger. */
    const val SPOT_MIN_DP=44f
    const val SPOT_MAX_DP=76f
    /** How far the page's way bows out of the straight line, of its length, and at least of the screen's width. */
    const val BOW=.30f
    const val BOW_LEAST=.21f
    /** How much of the spring's swing past the end is seen as the page lands. */
    const val BOUNCE=.55f
    /** What lies behind comes a little closer while a page opens over it, as if the camera moved in. */
    const val CAMERA=.05f
    const val DIM=.32f

    /** How high a page is lifted off what lies behind it on its way (dp), and how bright the light along its edge is. */
    const val LIFT_DP=26f
    const val RIM=.55f
    /** How round a page is in mid-air (dp). */
    const val FLYING_CORNER_DP=30f
    /** 0 lying flat, 1 in full flight: nothing under the finger, nothing once it has landed; a page held back by a swipe hovers too. */
    fun lift(size:Float,held:Float):Float {
        val fly=FluidWarp.ease((size-.08f)/.26f)*(1f-FluidWarp.ease((size-.68f)/.32f))
        return maxOf(fly,.75f*FluidWarp.ease(held*3f)*FluidWarp.ease((size-.08f)/.26f)).coerceIn(0f,1f)
    }

    private var depth=0f
    /** A layer order that only grows: whatever opens now lies over everything opened before. */
    internal fun nextDepth():Float {depth+=1f;return depth}

    @Volatile private var travelling=0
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

    /** The page at one moment, in the layer's pixels: the card's four edges, its corners, and the page inside it ([scale], [x], [y]). */
    data class Pose(val left:Float,val top:Float,val right:Float,val bottom:Float,val corners:ScreenCorners,
        val scale:Float,val x:Float,val y:Float,val alpha:Float,val still:Boolean) {
        val width:Float get()=right-left
        val height:Float get()=bottom-top
        /** The same card as the page's own pixels see it, before it is scaled. */
        fun inside():Pose=copy(left=(left-x)/scale,top=(top-y)/scale,right=(right-x)/scale,bottom=(bottom-y)/scale,corners=corners.let{ScreenCorners(it.lt/scale,it.rt/scale,it.rb/scale,it.lb/scale)})
    }
    /** How far along each spring is: 0 in the tapped thing, 1 the whole page (a little more as it lands). */
    data class Grown(val at:Float,val size:Float) {
        constructor(all:Float):this(all,all)
        val whole:Boolean get()=at==1f&&size==1f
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
    /**
     * Where the page's middle is at [u] of its way from [a] to [b]: a parabola, for it is drawn by three
     * points with the middle one lifted off the straight line, upwards, as a thing is thrown.
     */
    fun arc(a:Offset,b:Offset,u:Float,frame:Rect):Offset {
        val d=b-a;val far=d.getDistance();if(far<1f)return b
        // The side of the line that looks up; straight up and down it bows to the side the page has room on.
        val up=if(kotlin.math.abs(d.x)<frame.width*.02f)Offset(if(a.x<=frame.center.x)1f else -1f,0f) else if(d.x>0f)Offset(d.y,-d.x)/far else Offset(-d.y,d.x)/far
        val bow=2f*maxOf(far*BOW,frame.width*BOW_LEAST*(far/(frame.height*.12f)).coerceAtMost(1f))
        val c=((a+b)/2f+up*bow).let{Offset(it.x.coerceIn(minOf(a.x,frame.left),maxOf(a.x,frame.right)),it.y.coerceIn(minOf(a.y,frame.top),maxOf(a.y,frame.bottom)))}
        val v=1f-u;return a*(v*v)+c*(2f*u*v)+b*(u*u)
    }
    /** The corners a page wears on its way: the screen's own, so the two run parallel; on a square screen it rounds off once it is held back. */
    internal fun worn(screen:ScreenCorners,density:Float,held:Float):ScreenCorners {
        val soft=HELD_CORNER_DP*density*(held*5f).coerceIn(0f,1f);fun c(own:Float)=if(own>=4f*density)own else maxOf(own,soft)
        return ScreenCorners(c(screen.lt),c(screen.rt),c(screen.rb),c(screen.lb))
    }
    /**
     * The page at [g] between [box], the spot it comes out of (null: the middle), and [frame], where
     * the page belongs. [held] is the back swipe's progress and [pullX], [pullY] how far the finger went.
     */
    fun pose(g:Grown,box:Rect?,frame:Rect,density:Float,held:Float=0f,pullX:Float=0f,pullY:Float=0f,reduce:Boolean=false,screen:ScreenCorners=ScreenCorners.NONE):Pose {
        if(reduce)return Pose(frame.left,frame.top,frame.right,frame.bottom,screen,1f,0f,0f,g.size.coerceIn(0f,1f),g.size>=1f)
        val to=rest(frame,held,pullX,pullY);val hold=to.width/frame.width.coerceAtLeast(1f)
        if(g.whole)return Pose(to.left,to.top,to.right,to.bottom,worn(screen,density,held),hold,to.left-frame.left*hold,to.top-frame.top*hold,1f,held<=0f)
        val from=source(box,frame);val k=g.size.coerceAtLeast(0f)
        fun mix(a:Float,b:Float,q:Float)=a+(b-a)*q
        // One picture, larger and smaller in all directions alike: what is on the page stays in proportion all the way.
        val first=minOf(from.width/frame.width.coerceAtLeast(1f),hold);val scale=if(k<=1f)mix(first,hold,k) else hold*(1f+(k-1f)*BOUNCE)
        // Its foot unrolls in the first moments, so it leaves the spot as round as the spot is.
        val open=mix((from.height/(frame.height*first).coerceAtLeast(1f)).coerceAtMost(1f),1f,FluidWarp.ease(k/.42f))
        val w=frame.width*scale;val h=frame.height*scale*open;val mid=arc(from.center,to.center,g.at.coerceIn(0f,1f),frame)
        val left=mid.x-w/2f;val top=mid.y-h/2f;val near=worn(screen,density,held);val round=minOf(from.width,from.height)/2f;val q=FluidWarp.ease(k);val most=minOf(w,h)/2f
        // Round all the way, on a screen with square corners too; they take the screen's own shape as it lands.
        val soft=FLYING_CORNER_DP*density*lift(k,held)
        fun corner(end:Float)=maxOf(mix(round,end,q),soft).coerceIn(0f,most)
        return Pose(left,top,left+w,top+h,ScreenCorners(corner(near.lt),corner(near.rt),corner(near.rb),corner(near.lb)),scale,left-frame.left*scale,top-frame.top*scale,(k/.045f).coerceIn(0f,1f),false)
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

/** One page's way out and back: its two springs, which can be sent the other way at any moment. */
@Stable internal class FluidTravel(start:Float=0f) {
    private val at=Animatable(start).apply{updateBounds(lowerBound=0f)};private val size=Animatable(start).apply{updateBounds(lowerBound=0f)}
    /** Pulled out and drawn back in like liquid ([FluidWarp]) instead of growing as a card. */
    var liquid by mutableStateOf(false)
    val value:Float get()=size.value
    val target:Float get()=size.targetValue
    val running:Boolean get()=size.isRunning||at.isRunning
    val grown:FluidMotion.Grown get()=FluidMotion.Grown(at.value,size.value)
    suspend fun snap(to:Float) {at.snapTo(to);size.snapTo(to)}
    /** [arrived] is told once, when the eye sees the page land (the springs settle a little later). */
    suspend fun go(open:Boolean,arrived:()->Unit={}) {
        val to=if(open)1f else 0f
        val s=if(liquid)if(open)FluidMotion.pulling else FluidMotion.sucking else if(open)FluidMotion.opening else FluidMotion.closing
        // What moves around the page rests until it lies over the screen, or, on its way home, until the eye has seen it arrive.
        var resting=true;DecorFrames.rest(true)
        fun wake(){if(resting){resting=false;DecorFrames.rest(false)}}
        try {FluidMotion.moving{coroutineScope {
            launch{at.animateTo(to,s.at)}
            var told=false
            fun tell(){if(!told){told=true;if(!open)wake();arrived()}}
            launch{size.animateTo(to,s.size){if(kotlin.math.abs(value-to)<.035f)tell()};tell()}
        }}} finally {wake()}
    }
}

/** What a page's layer has to look like right now. Worn by the page itself and, once it has closed, by its picture. */
internal class FluidLook(val alpha:Float,val scale:Float,val x:Float,val y:Float,val drop:FluidMotion.Pose?,val effect:RenderEffect?,val still:Boolean,
    /** The card's own edges on the screen, how high it hovers (0…1) and that height in pixels. */ val card:FluidMotion.Pose?=null,val lift:Float=0f,val height:Float=0f) {
    /** Light along the edge of a page in flight, brighter above than below: a hairline over the page, painted by the chip. */
    fun androidx.compose.ui.graphics.drawscope.DrawScope.rim() {
        val c=card?:return;if(lift<.02f)return
        val w=1.2f*density;val a=FluidMotion.RIM*lift*alpha;val r=(c.corners.most-w/2f).coerceAtLeast(0f)
        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to androidx.compose.ui.graphics.Color.White.copy(alpha=a),.35f to androidx.compose.ui.graphics.Color.White.copy(alpha=a*.30f),1f to androidx.compose.ui.graphics.Color.White.copy(alpha=a*.55f),startY=c.top,endY=c.bottom),
            Offset(c.left+w/2f,c.top+w/2f),Size((c.width-w).coerceAtLeast(0f),(c.height-w).coerceAtLeast(0f)),androidx.compose.ui.geometry.CornerRadius(r),style=androidx.compose.ui.graphics.drawscope.Stroke(w))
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
            if(travel.liquid)FluidWarp.effect(1f-g.size.coerceIn(0f,1f),size,place,FluidMotion.rest(place,held,pull.x,pull.y),FluidMotion.source(box,place),
                maxOf(FluidMotion.worn(corners,density,held).most,16f*density*((1f-g.size)*8f).coerceIn(0f,1f)))?.let{
                return FluidLook(1f,1f,0f,0f,null,it,false)}
            val lift=FluidMotion.lift(g.size,held)
            return FluidLook(pose.alpha,pose.scale,pose.x,pose.y,pose.inside(),null,false,pose,lift,lift*FluidMotion.LIFT_DP*density)
        }
    }
}

/** Lays a page on its [look]: cut to the drop, drawn once and moved as one picture. */
internal fun GraphicsLayerScope.wear(look:FluidLook) {
    alpha=look.alpha;scaleX=look.scale;scaleY=look.scale;translationX=look.x;translationY=look.y
    transformOrigin=TransformOrigin(0f,0f)
    if(look.drop!=null){shape=DropShape(look.drop);clip=true} else {shape=RectangleShape;clip=false}
    // The system's own shadow: worked out by the chip, for any size, in every frame.
    shadowElevation=if(LiquidGlassKit.softwareRenderedDevice)0f else look.height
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
        setRoundRectOutline(Offset(drop.left,drop.top),Size(drop.width.coerceAtLeast(0f),drop.height.coerceAtLeast(0f)),drop.corners.most)
        clip=true
    }
    shadowElevation=if(LiquidGlassKit.softwareRenderedDevice)0f else look.height
    renderEffect=look.effect;compositingStrategy=androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
}
/** The part of a page that shows: a round rectangle, which every graphics chip cuts by itself. (A free curve is painted by the processor, a full screen of it for every frame.) */
private data class DropShape(val drop:FluidMotion.Pose):androidx.compose.ui.graphics.Shape {
    override fun createOutline(size:Size,layoutDirection:androidx.compose.ui.unit.LayoutDirection,density:androidx.compose.ui.unit.Density)=
        androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(Rect(drop.left,drop.top,drop.right,drop.bottom),androidx.compose.ui.geometry.CornerRadius(drop.corners.most)))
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
