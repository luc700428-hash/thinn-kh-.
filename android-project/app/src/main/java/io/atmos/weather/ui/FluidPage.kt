package io.atmos.weather.ui

import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

/** Where in a full-window page the sheet itself lies, told by the sheet ([fluidFrame]): only that grows out of what was tapped. */
internal class FluidFrame(private val tell:(Rect)->Unit) {
    var page:androidx.compose.ui.layout.LayoutCoordinates?=null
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
    var layer:GraphicsLayer?=null
    var context:GraphicsContext?=null
    /** What the page is written on, seen before the page itself. */
    var paper=Color.White
    /** It had a window of its own, which takes a moment to vanish. */
    var windowed=false
    /** The landing place inside this page's own window, which leaves with it. */
    var own:FluidLanding.Host?=null
    private var gone=false
    fun look(at:Offset=corner)=FluidLook.of(travel,size,frame,origin?.translate(-at.x,-at.y),density,gesture.value,pull,reduce,screen)
    fun leave() {
        if(gone)return;gone=true
        val to=FluidLanding.under(own)
        if(to==null||reduce||layer==null||size.width<=0f||travel.value<.02f||LiquidGlassKit.softwareRenderedDevice||!to.take(this))release()
    }
    fun release() {
        val c=context;val l=layer;layer=null
        if(c!=null&&l!=null)runCatching{c.releaseGraphicsLayer(l)}
    }
}

/** Closed pages on their way home, drawn by the window that lies underneath them. */
internal object FluidLanding {
    class Host(private val scope:CoroutineScope,private val view:View) {
        val homing=mutableStateListOf<FluidShot>()
        var corner by mutableStateOf(Offset.Zero)
        fun take(shot:FluidShot):Boolean {
            if(!view.isAttachedToWindow)return false
            homing.add(shot)
            scope.launch(start=CoroutineStart.UNDISPATCHED) {
                try {
                    // The page's own window goes away first; its picture lies exactly where it was.
                    if(shot.windowed)delay(40)
                    repeat(2){withFrameNanos{}}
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
                    look.paper(this,shot.paper);layer.wear(look);drawLayer(layer)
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
    val host=remember{FluidLanding.Host(scope,view)}
    DisposableEffect(host){FluidLanding.add(host);told(host);onDispose{FluidLanding.remove(host);host.clear()}}
    Box(Modifier.fillMaxSize().onGloballyPositioned{host.corner=it.positionInWindow()+view.windowOnScreen()}.drawBehind{with(host){draw()}})
}

/** For the activity's root. */
@Composable fun PagesComingHome()=FluidLandingHost()

@Composable internal fun FluidPage(onBack:(()->Unit)?,shot:FluidShot=remember{FluidShot()},content:@Composable ()->Unit) {
    val reduce=rememberAppleReduceMotion();val view=LocalView.current;val density=LocalDensity.current;val context=LocalGraphicsContext.current
    val liquid=rememberLiquidPages();val scope=rememberCoroutineScope()
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    val layer=remember{runCatching{context.createGraphicsLayer()}.getOrNull().also{shot.layer=it;shot.context=context;shot.origin=TouchOrigin.recentBox();shot.source=TouchOrigin.recentSource();shot.travel.liquid=liquid}}
    val paper=androidx.compose.material3.MaterialTheme.colorScheme.background
    SideEffect{shot.density=density.density;shot.reduce=reduce;shot.paper=paper}
    LaunchedEffect(Unit) {
        if(reduce)shot.travel.snap(1f) else {
            repeat(2){withFrameNanos{}}
            TopRate.during(view){shot.travel.go(true){haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.LAND)}}
        }
    }
    DisposableEffect(shot){onDispose{shot.leave()}}
    if(onBack!=null)PredictiveBackHandler {events ->
        try {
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
    Box(Modifier.fillMaxSize().onGloballyPositioned{shot.corner=it.positionInWindow()+view.windowOnScreen();shot.size=it.size.toSize();shot.screen=ScreenCorners.of(view)}
        .drawBehind {
            // Under a sheet the page below stays dimmed; a full page only needs it on the way.
            val sheet=shot.frame!=null;val p=if(reduce)1f else (shot.travel.value*(1f-.55f*shot.gesture.value)).coerceIn(0f,1f)
            if(p>.001f&&(sheet||!reduce&&(!shot.travel.grown.whole||shot.gesture.value>0f)))drawRect(Color.Black,alpha=FluidMotion.DIM*p)
            if(!reduce&&p>0f)shot.look().paper(this,paper)
        }) {
        Box(Modifier.fillMaxSize().graphicsLayer{wear(shot.look())}.drawWithContent {
            // Its picture is only needed for the way home, which emulators that draw in software leave out.
            if(layer==null||layer.isReleased||LiquidGlassKit.softwareRenderedDevice)drawContent() else {layer.record{this@drawWithContent.drawContent()};drawLayer(layer)}
        }) {
            val frame=remember{FluidFrame{shot.frame=it}}
            Box(Modifier.fillMaxSize().onPlaced{frame.page=it}) {
                CompositionLocalProvider(LocalAppearInPlace provides true,LocalFluidFrame provides frame){content()}
            }
        }
    }
}
