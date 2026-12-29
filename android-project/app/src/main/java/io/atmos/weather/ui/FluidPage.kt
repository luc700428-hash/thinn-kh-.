package io.atmos.weather.ui

import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Tablets and unfolded foldables held sideways pull pages out of what was tapped like liquid; everything else opens them as cards. */
@Composable internal fun rememberLiquidPages():Boolean {
    val c=LocalConfiguration.current;val kind=LocalDevicePosture.current?.kind
    return FluidWarp.available&&c.screenWidthDp>c.screenHeightDp&&minOf(c.screenWidthDp,c.screenHeightDp)>=(if(kind!=null&&kind!=DeviceKind.PHONE)480 else 600)
}

/** Asks the display for its top refresh rate while a page moves, also when 高更新率 is switched off for the weather. */
internal object TopRate {
    suspend fun <T> during(view:View,block:suspend ()->T):T {
        HighRefreshWindow.motion(view,true)
        try {return block()} finally {HighRefreshWindow.motion(view,false)}
    }
}

/**
 * Waits until what was just built is on the screen. Painting a page for the first time keeps the
 * graphics chip busy for several frames; a page that set out before that was done lost exactly those,
 * the first and fastest of its way. Never waits for more than a quarter of a second.
 */
internal suspend fun View.awaitPicture() {
    // (Tests have no screen a picture could reach.)
    if(isAttachedToWindow&&isHardwareAccelerated&&!LiquidGlassKit.softwareRenderedDevice&&android.os.Build.FINGERPRINT!="robolectric")withTimeoutOrNull(250L){suspendCancellableCoroutine<Unit>{go->
        val done=Runnable{if(go.isActive)go.resume(Unit)};val seen=viewTreeObserver
        seen.registerFrameCommitCallback(done);invalidate()
        go.invokeOnCancellation{if(seen.isAlive)seen.unregisterFrameCommitCallback(done)}
    }}
    withFrameNanos{}
}

/** Where in a full-window page the sheet itself lies, told by the sheet ([fluidFrame]): only that grows out of what was tapped. */
internal class FluidFrame(private val tell:(Rect)->Unit) {
    var page:androidx.compose.ui.layout.LayoutCoordinates?=null
    /** It was pushed away by hand: nothing flies home any more. */
    var plain:()->Unit={}
    private var last:Rect?=null
    fun found(sheet:androidx.compose.ui.layout.LayoutCoordinates) {
        val on=page?.takeIf{it.isAttached&&sheet.isAttached}?:return
        // Measured on the page itself, never on the screen: the page is being scaled meanwhile, and a
        // place that follows the scale that follows the place would never come to rest.
        val r=on.localBoundingBoxOf(sheet,clipBounds=false);val was=last
        if(was!=null&&maxOf(kotlin.math.abs(was.left-r.left),kotlin.math.abs(was.top-r.top),maxOf(kotlin.math.abs(was.right-r.right),kotlin.math.abs(was.bottom-r.bottom)))<.5f)return
        last=r;tell(r)
    }
}
internal val LocalFluidFrame=staticCompositionLocalOf<FluidFrame?>{null}
/** Marks the sheet inside a transparent full-window page. */
@Composable internal fun Modifier.fluidFrame():Modifier {
    val frame=LocalFluidFrame.current?:return this
    return onGloballyPositioned{frame.found(it)}
}

/**
 * A page in a window of its own (or laid over its parent on a tablet) that grows out of what was
 * tapped and, however it is closed, goes back into it. The moment it leaves the composition its last
 * picture is handed to the window underneath ([FluidLanding]), which carries it home, so every page
 * gets the same way back without having to wait for its own close animation.
 */
@Stable internal class FluidShot {
    val travel=FluidTravel()
    val gesture=Animatable(0f)
    var pull by mutableStateOf(Offset.Zero)
    var origin by mutableStateOf<Rect?>(null)
    var source:TouchOrigin.Pressed?=null
    /** The page's corner on the screen and its size, and the sheet's place in it. */
    var corner by mutableStateOf(Offset.Zero)
    var size=Size.Zero
    var frame by mutableStateOf<Rect?>(null)
    var density=1f
    /** How round this screen is. */
    var screen=ScreenCorners.NONE
    var reduce=false
    /** The page as it was last seen, taken the moment a finger came down or a back swipe began: what goes home when its window is gone. */
    var photo:android.graphics.Bitmap?=null
    var photoAt=0L
    /** The picture on its way home, on the window that shows it. */
    var layer:GraphicsLayer?=null
    var context:GraphicsContext?=null
    /** A newer picture came while the page was already on its way: it carries on with that. */
    var renew:(()->Unit)?=null
    /** It had a window of its own, which takes a moment to vanish. */
    var windowed=false
    /** The landing place inside this page's own window, which leaves with it. */
    var own:FluidLanding.Host?=null
    private var gone=false
    fun look(at:Offset=corner)=FluidLook.of(travel,size,frame,origin?.translate(-at.x,-at.y),density,gesture.value,pull,reduce,screen)
    fun leave() {
        if(gone)return;gone=true
        val to=FluidLanding.under(own)
        if(to==null||reduce||photo==null||android.os.SystemClock.uptimeMillis()-photoAt>PageCamera.FRESH||size.width<=0f||travel.value<.02f||LiquidGlassKit.softwareRenderedDevice||!to.take(this))release()
    }
    fun release() {
        val c=context;val l=layer;layer=null
        photo=null;renew=null;if(c!=null&&l!=null)runCatching{c.releaseGraphicsLayer(l)}
    }
}

/**
 * Photographs a page off its window, everything on it included: the round worlds too, which no layer can
 * keep. Drawing lists cannot be kept instead: when a window goes, the system empties them, and all that
 * came home was a bare drop in the page's colour.
 */
internal class PageCamera(private val view:View) {
    private var spare:android.graphics.Bitmap?=null;private var busy=false
    private fun window():android.view.Window? {
        (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.let{return it.window}
        var c=view.context;while(c is android.content.ContextWrapper){if(c is android.app.Activity)return c.window;c=c.baseContext};return null
    }
    fun take(shot:FluidShot,done:()->Unit={}) {
        val w=shot.size.width.toInt();val h=shot.size.height.toInt()
        if(busy||android.os.Build.VERSION.SDK_INT<26||shot.reduce||LiquidGlassKit.softwareRenderedDevice||!shot.travel.grown.whole||shot.gesture.value>0f||w<8||h<8){done();return}
        val window=window();if(window==null||!view.isAttachedToWindow){done();return}
        val k=minOf(1f,WIDE/minOf(w,h).toFloat());val bw=(w*k).toInt();val bh=(h*k).toInt()
        val b=spare?.takeIf{it.width==bw&&it.height==bh&&!it.isRecycled}?:runCatching{android.graphics.Bitmap.createBitmap(bw,bh,android.graphics.Bitmap.Config.ARGB_8888)}.getOrNull()
        if(b==null){done();return}
        spare=null;busy=true
        val at=IntArray(2).also{window.decorView.getLocationOnScreen(it)};val x=(shot.corner.x-at[0]).toInt().coerceAtLeast(0);val y=(shot.corner.y-at[1]).toInt().coerceAtLeast(0)
        runCatching {android.view.PixelCopy.request(window,android.graphics.Rect(x,y,x+w,y+h),b,{result->
            busy=false
            // Handed to the graphics chip at once: a whole screen of pixels on its way there would cost the flight home its first frames.
            if(result==android.view.PixelCopy.SUCCESS){b.prepareToDraw();val old=shot.photo;shot.photo=b;shot.photoAt=android.os.SystemClock.uptimeMillis();spare=old;shot.renew?.invoke()}
            done()
        },android.os.Handler(android.os.Looper.getMainLooper()))}.onFailure{busy=false;done()}
    }
    /** The same, waited for: before a back swipe draws the page in. */
    suspend fun now(shot:FluidShot)=kotlinx.coroutines.withTimeoutOrNull(110){kotlinx.coroutines.suspendCancellableCoroutine<Unit>{go->take(shot){if(go.isActive)go.resumeWith(Result.success(Unit))}}}
    companion object {/** So long a finger must rest before it counts as a press. */ const val STILL=40L;/** The page's own picture is always better than none. */ const val FRESH=600_000L;const val JUST_NOW=1_000L;private const val WIDE=1080}
}

/** Closed pages on their way home, drawn by the window that lies underneath them. */
internal object FluidLanding {
    class Host(private val scope:CoroutineScope,private val view:View,private val graphics:GraphicsContext) {
        val homing=mutableStateListOf<FluidShot>()
        var corner by mutableStateOf(Offset.Zero)
        fun take(shot:FluidShot):Boolean {
            if(!view.isAttachedToWindow)return false
            // The page's own drawings die with its window; its photo is laid on a layer of this one.
            val photo=shot.photo?.takeIf{!it.isRecycled}?:return false;val layer=runCatching{graphics.createGraphicsLayer()}.getOrNull()?:return false
            val whole=IntSize(shot.size.width.toInt().coerceAtLeast(1),shot.size.height.toInt().coerceAtLeast(1))
            fun put(b:android.graphics.Bitmap)=layer.record(androidx.compose.ui.unit.Density(shot.density),androidx.compose.ui.unit.LayoutDirection.Ltr,whole){drawImage(b.asImageBitmap(),dstSize=whole,filterQuality=androidx.compose.ui.graphics.FilterQuality.Medium)}
            put(photo);shot.renew={shot.photo?.takeIf{shot.layer===layer&&!it.isRecycled}?.let(::put)}
            shot.layer=layer;shot.context=graphics
            homing.add(shot)
            scope.launch(start=CoroutineStart.UNDISPATCHED) {
                try {
                    // The page's own window goes away first; its picture lies exactly where it was.
                    if(shot.windowed)repeat(2){withFrameNanos{}}
                    TopRate.during(view){shot.travel.go(false){shot.source?.land()}}
                } finally {drop(shot)}
            }
            return true
        }
        private fun drop(shot:FluidShot) {homing.remove(shot);shot.release()}
        fun clear() {homing.toList().forEach(::drop)}
        fun DrawScope.draw() {
            for(shot in homing) {
                val layer=shot.layer?:continue
                val by=shot.corner-corner
                drawRect(Color.Black,alpha=FluidMotion.DIM*(shot.travel.value*(1f-.55f*shot.gesture.value)).coerceIn(0f,1f))
                val look=shot.look()
                translate(by.x,by.y) {
                    // The page itself, all the way: only at the very end does it melt into what was tapped.
                    layer.wear(look);drawLayer(layer);with(look){rim()}
                }
            }
        }
    }
    private val hosts=ArrayList<Host>()
    fun add(host:Host){hosts.add(host)}
    fun remove(host:Host){hosts.remove(host)}
    /** The window right under the one that is leaving. */
    fun under(own:Host?):Host? =(if(own==null)hosts else hosts.subList(0,hosts.indexOf(own).coerceAtLeast(0))).lastOrNull()
    val any:Boolean get()=hosts.isNotEmpty()
}
/** The place where closed pages are drawn on their way home: the last thing in each window, untouchable. */
@Composable internal fun FluidLandingHost(told:(FluidLanding.Host)->Unit={}) {
    val view=LocalView.current;val scope=rememberCoroutineScope()
    val graphics=LocalGraphicsContext.current;val host=remember{FluidLanding.Host(scope,view,graphics)}
    DisposableEffect(host){FluidLanding.add(host);told(host);onDispose{FluidLanding.remove(host);host.clear()}}
    // A layer of its own: a page on its way home is drawn here for every frame, and the window's own content is not drawn along with it.
    Box(Modifier.fillMaxSize().onGloballyPositioned{host.corner=it.positionInWindow()+view.windowOnScreen()}.graphicsLayer().drawBehind{with(host){draw()}})
}

/** For the activity's root. */
@Composable fun PagesComingHome()=FluidLandingHost()

@Composable internal fun FluidPage(onBack:(()->Unit)?,shot:FluidShot=remember{FluidShot()},content:@Composable ()->Unit) {
    val reduce=rememberAppleReduceMotion();val view=LocalView.current;val density=LocalDensity.current
    val liquid=rememberLiquidPages();val scope=rememberCoroutineScope()
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    remember{shot.origin=TouchOrigin.recentBox();shot.source=TouchOrigin.recentSource();shot.travel.liquid=liquid;shot}
    val camera=remember(view){PageCamera(view)}
    SideEffect{shot.density=density.density;shot.reduce=reduce}
    LaunchedEffect(Unit) {
        if(reduce)shot.travel.snap(1f) else {
            view.awaitPicture()
            TopRate.during(view){shot.travel.go(true){haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.LAND)}}
            // From now on there is always a picture of it, also when it is closed by a tap too quick to be photographed.
            delay(220);if(shot.photo==null)camera.take(shot)
        }
    }
    DisposableEffect(shot){onDispose{shot.leave()}}
    if(onBack!=null)PredictiveBackHandler {events ->
        try {
            // The finger's touch on the edge has mostly taken it already.
            if(android.os.SystemClock.uptimeMillis()-shot.photoAt>PageCamera.JUST_NOW)camera.now(shot)
            TopRate.during(view){
                var from:Offset?=null
                events.collect {
                    val at=Offset(it.touchX,it.touchY);val start=from?:at.also{p->from=p}
                    shot.pull=at-start;shot.gesture.snapTo(if(reduce)0f else it.progress.coerceIn(0f,1f))
                }
            }
            onBack()
            // Still here (it asked something first): it opens out again.
            delay(700);shot.gesture.animateTo(0f,spring(.82f,380f))
        } catch(cancel:CancellationException) {
            scope.launch{shot.gesture.animateTo(0f,spring(.82f,380f))};throw cancel
        }
    }
    val anchor=remember{PageAnchor()}
    Box(Modifier.fillMaxSize().onGloballyPositioned{anchor.rest=it;shot.corner=it.positionInWindow()+view.windowOnScreen();shot.size=it.size.toSize();shot.screen=ScreenCorners.of(view)}
        .pointerInput(camera){awaitEachGesture{
            val first=androidx.compose.ui.input.pointer.PointerEventPass.Initial;val down=awaitFirstDown(requireUnconsumed=false,pass=first);val edge=32.dp.toPx()
            // A swipe from the edge may be going back: at once. Otherwise only a finger that stays put, for that is a
            // button being pressed; the start of a scroll is never held up by a photo.
            if(down.position.x>edge&&down.position.x<size.width-edge){
                val slop=viewConfiguration.touchSlop
                val moved=withTimeoutOrNull(PageCamera.STILL){var gone=false;while(!gone){val e=awaitPointerEvent(first);val c=e.changes.firstOrNull{it.id==down.id};if(c==null||!c.pressed)break;gone=(c.position-down.position).getDistance()>slop};gone}
                if(moved==true)return@awaitEachGesture
            }
            camera.take(shot)
        }}) {
        // Under a sheet the page below stays dimmed; a full page only needs it on the way. Only this layer's strength changes: nothing is drawn again.
        Box(Modifier.fillMaxSize().graphicsLayer {
            val sheet=shot.frame!=null;val p=if(reduce)1f else (shot.travel.value*(1f-.55f*shot.gesture.value)).coerceIn(0f,1f)
            alpha=if(p>.001f&&(sheet||!reduce&&(!shot.travel.grown.whole||shot.gesture.value>0f)))FluidMotion.DIM*p else 0f
            compositingStrategy=androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        }.background(Color.Black))
        Box(Modifier.fillMaxSize().drawWithContent{drawContent();with(shot.look()){rim()}}.graphicsLayer{wear(shot.look())}) {
            val frame=remember{FluidFrame{shot.frame=it}.also{it.plain={shot.photo=null}}}
            Box(Modifier.fillMaxSize().onPlaced{frame.page=it;anchor.page=it}) {
                CompositionLocalProvider(LocalAppearInPlace provides true,LocalFluidFrame provides frame,LocalPageAnchor provides anchor){content()}
            }
        }
    }
}
