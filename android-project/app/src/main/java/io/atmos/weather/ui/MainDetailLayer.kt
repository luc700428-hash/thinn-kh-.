package io.atmos.weather.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * How many full-screen detail pages are fully open right now. While one is, the tabs underneath are
 * completely hidden, so they skip drawing: without this every frame of a detail page (scrolling,
 * animating) also repainted the whole weather page or tab behind it, doubling the work.
 */
object DetailCover {
    var count by mutableIntStateOf(0); private set
    val covered: Boolean get() = count > 0
    internal fun add() { count++ }
    internal fun remove() { count = (count - 1).coerceAtLeast(0) }

    /** The page travelling over the tabs, for the camera that moves in with it. */
    internal class Camera(val travel: FluidTravel, val held: () -> Float, val at: androidx.compose.ui.geometry.Offset?)
    internal var camera by mutableStateOf<Camera?>(null)
}

/** Skips drawing while a detail page covers it (state read only while drawing), and comes a little closer, towards what was tapped, while one opens over it. */
fun androidx.compose.ui.Modifier.hiddenUnderDetail(): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.graphicsLayer {
        val c = DetailCover.camera
        val k = if (c == null || LiquidGlassKit.softwareRenderedDevice) 0f else c.travel.value.coerceIn(0f, 1f) * (1f - .55f * c.held())
        if (k > 0f && size.width > 0f) {
            scaleX = 1f + FluidMotion.CAMERA * k; scaleY = scaleX; clip = true
            transformOrigin = c?.at?.let { androidx.compose.ui.graphics.TransformOrigin((it.x / size.width).coerceIn(0f, 1f), (it.y / size.height).coerceIn(0f, 1f)) } ?: androidx.compose.ui.graphics.TransformOrigin.Center
        } else { scaleX = 1f; scaleY = 1f; clip = false }
    }.drawWithContent { if (!DetailCover.covered) drawContent() })

/**
 * Pages that cover the screen hide the phone's floating tab bar (設定 and 搜尋 used to sit on top of
 * their content). Any page can call [HideDock] while it is shown; the bar returns when the last leaves.
 */
object DockHide { var count by mutableIntStateOf(0) }

@Composable fun HideDock() {
    DisposableEffect(Unit) { DockHide.count++; onDispose { DockHide.count = (DockHide.count - 1).coerceAtLeast(0) } }
}

/**
 * Keeps an outgoing detail alive through its transition. Back gestures seek the same layer.
 * [coversTabs]: false for a layer that lives inside a tab (the settings tab's own pages): hiding the
 * tabs under it would hide the layer itself and leave a blank page.
 */
@Composable
/**
 * [fullBleed]: the page paints its own sky edge to edge (即時通知, 聖誕老人追蹤器). On tablets and
 * unfolded foldables the usual centred reading frame left bands of plain background around it.
 */
fun MainDetailLayer(visible:Boolean,onBack:()->Unit,inset:Dp=LocalWorkspaceDetailInset.current,coversTabs:Boolean=true,
                    fullBleed:Boolean=false,content:@Composable ()->Unit) {
    val reduce=rememberAppleReduceMotion()
    // 一鏡到底: the card, row or button that was tapped becomes the page, and the page goes back into
    // it. Opening, closing and opening again before the last motion ended simply send the same springs
    // to a new target, so the page turns around mid-way with its current speed instead of jumping.
    val travel=remember{FluidTravel(if(visible)1f else 0f)}
    // The back swipe holds the page like a card: it draws in a little under the finger (never pushed
    // aside) and, let go, carries on from there into the place it came from.
    val gesture=remember{Animatable(0f)}
    var pull by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    val scope=rememberCoroutineScope()
    var shown by remember{mutableStateOf(visible)}
    var origin by remember{mutableStateOf(TouchOrigin.recentBox())}
    var source by remember{mutableStateOf<TouchOrigin.Pressed?>(null)}
    var picture by remember{mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)}
    // The page opened last is on top. Opening B while A is still going home used to depend on the
    // order of the two in the code, so A could shrink away over the new page.
    var depth by remember{mutableFloatStateOf(0f)}
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    val view=androidx.compose.ui.platform.LocalView.current
    val liquid=rememberLiquidPages()
    LaunchedEffect(visible,reduce) {
        if(visible) {
            if(!shown||travel.value<.02f) {
                travel.liquid=liquid;origin=TouchOrigin.recentBox();source=TouchOrigin.recentSource();gesture.snapTo(0f)
                picture=if(reduce)null else TouchOrigin.picture(source)
            } else launch{gesture.animateTo(0f,spring(.9f,340f))}
            depth=FluidMotion.nextDepth()
            shown=true
            if(reduce)travel.snap(1f) else {
                // The page is built first (that frame is a long one) and only then sets out, so its way is seen from the start.
                if(travel.value<.02f)repeat(2){withFrameNanos{}}
                // It lands: one soft low tick as it settles into place.
                TopRate.during(view){travel.go(true){haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.LAND)}}
            }
        } else {
            if(reduce)travel.snap(0f) else TopRate.during(view){travel.go(false){if(shown)source?.land()}}
            shown=false;picture=null;source=null
            gesture.snapTo(0f)
        }
    }
    if(visible) HideDock()
    PredictiveBackHandler(enabled=visible) {events ->
        try {
            TopRate.during(view){
                var from:androidx.compose.ui.geometry.Offset?=null
                events.collect {
                    val at=androidx.compose.ui.geometry.Offset(it.touchX,it.touchY);val start=from?:at.also{p->from=p}
                    pull=at-start
                    gesture.snapTo(if(reduce)0f else it.progress.coerceIn(0f,1f))
                }
            }
            onBack()
        } catch(cancel:CancellationException) {
            scope.launch {gesture.animateTo(0f,spring(.82f,380f))}
            throw cancel
        }
    }
    if(!shown&&!visible)return
    // Fully open (not moving, not being swiped back) over the whole width: the tabs below can rest.
    // Keyed by [visible]: a plain remember kept the first value (closed), so an open page never
    // counted as covering and the tabs behind it went on drawing every frame.
    val settled by remember(visible) { derivedStateOf { visible && travel.grown.whole && !travel.running && gesture.value == 0f } }
    val covering = coversTabs && settled && inset == 0.dp
    DisposableEffect(covering) { if (covering) DetailCover.add(); onDispose { if (covering) DetailCover.remove() } }
    val density=androidx.compose.ui.platform.LocalDensity.current
    var corner by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    if(coversTabs&&inset==0.dp&&!reduce)DisposableEffect(origin) {
        val mine=DetailCover.Camera(travel,{gesture.value},origin?.center?.minus(corner));DetailCover.camera=mine
        onDispose{if(DetailCover.camera===mine)DetailCover.camera=null}
    }
    BoxWithConstraints(Modifier.zIndex(depth).fillMaxSize().onGloballyPositioned{corner=it.positionInWindow()+view.windowOnScreen()}) {
        val side=with(density){inset.toPx()}
        val whole=androidx.compose.ui.geometry.Size(constraints.maxWidth.toFloat(),constraints.maxHeight.toFloat())
        val frame=androidx.compose.ui.geometry.Rect(side,0f,whole.width,whole.height)
        fun look()=FluidLook.of(travel,whole,frame,origin?.translate(-corner.x,-corner.y),density.density,gesture.value,pull,reduce)
        // What lies behind steps back into the dark a little while a page travels over it.
        Box(Modifier.fillMaxSize().padding(start=inset).drawBehind{val p=(travel.value*(1f-.55f*gesture.value)).coerceIn(0f,1f);if(p>.001f)drawRect(androidx.compose.ui.graphics.Color.Black,alpha=(if(reduce)0f else FluidMotion.DIM)*p)})
        // A page on its way home is only a picture: it is laid out beside the screen and drawn back in
        // place, so a finger (and TalkBack) goes through it and the next page can be opened at once.
        val aside=if(visible)0 else constraints.maxWidth*3
        val ground=MaterialTheme.colorScheme.background
        Box(Modifier.fillMaxSize().then(if(visible)Modifier else Modifier.clearAndSetSemantics{}).drawWithContent{if(aside==0)drawContent() else translate(left=-aside.toFloat()){this@drawWithContent.drawContent()}}
            .offset{androidx.compose.ui.unit.IntOffset(aside,0)}) {
        Box(Modifier.fillMaxSize().graphicsLayer{wear(look())}.padding(start=inset).background(ground)){
            // Fixed detail controls retain a readable area above a floating Dock.
            // The outer background still fills the page behind its clear glass.
            val bottom=LocalWorkspaceBottomClearance.current
            CompositionLocalProvider(LocalWorkspaceBottomClearance provides 0.dp) {
                // A full-bleed page keeps the dock clearance to pad its own scrolling content.
                if(fullBleed) CompositionLocalProvider(LocalWorkspaceBottomClearance provides bottom){Box(Modifier.fillMaxSize()){CompositionLocalProvider(LocalDetailPageHost provides true,LocalAppearInPlace provides true){content()}}}
                else AdaptivePageFrame(Modifier.padding(bottom=bottom)){CompositionLocalProvider(LocalDetailPageHost provides true,LocalAppearInPlace provides true){content()}}
            }
        }
        picture?.let{TappedPicture(it,ground,frame,{travel.liquid},{FluidMotion.morph(travel.value)},::look)}
        }
    }
}

/** Where this view's window sits on the screen (it is not always at 0,0). */
internal fun android.view.View.windowOnScreen():androidx.compose.ui.geometry.Offset {
    val screen=IntArray(2);val window=IntArray(2);getLocationOnScreen(screen);getLocationInWindow(window)
    return androidx.compose.ui.geometry.Offset((screen[0]-window[0]).toFloat(),(screen[1]-window[1]).toFloat())
}

/**
 * 26.1: where the finger last went down on the screen (raw screen pixels), recorded by MainActivity
 * for every touch, and the row, card or button it pressed, told by [IOSPressIndication]. A page
 * opened right after a tap grows out of that; one opened without a recent tap (a notification, a
 * link) comes from the middle of the screen.
 */
object TouchOrigin {
    /** A row, card or button that was pressed: what it looks like, and a small bounce when its page comes back into it. */
    internal interface Pressed {fun picture():androidx.compose.ui.graphics.layer.GraphicsLayer?;fun land()}
    @Volatile private var x=0f
    @Volatile private var y=0f
    @Volatile private var at=0L
    @Volatile private var pressed:androidx.compose.ui.geometry.Rect?=null
    private var source:java.lang.ref.WeakReference<Pressed>?=null
    fun down(rawX:Float,rawY:Float){x=rawX;y=rawY;at=android.os.SystemClock.uptimeMillis();pressed=null;source=null}
    /** What the finger is on, in screen pixels. A touch inside a page's own window is only known from here. */
    fun pressed(box:androidx.compose.ui.geometry.Rect)=pressed(box,null)
    internal fun pressed(box:androidx.compose.ui.geometry.Rect,by:Pressed?) {
        if(box.width<=1f||box.height<=1f)return
        if(recent(400L)?.let{box.inflate(24f).contains(it)}!=true){x=box.center.x;y=box.center.y;at=android.os.SystemClock.uptimeMillis()}
        pressed=box;source=by?.let{java.lang.ref.WeakReference(it)}
    }
    /** The last touch if it was within [withinMs], else null. */
    fun recent(withinMs:Long=1200L):androidx.compose.ui.geometry.Offset? =
        if(at>0L&&android.os.SystemClock.uptimeMillis()-at<=withinMs)androidx.compose.ui.geometry.Offset(x,y) else null
    /** What was tapped, or a small spot under the finger when it did not say how large it is. */
    fun recentBox(withinMs:Long=1200L):androidx.compose.ui.geometry.Rect? {
        val p=recent(withinMs)?:return null
        return pressed?.takeIf{it.inflate(24f).contains(p)}?:androidx.compose.ui.geometry.Rect(p,SPOT)
    }
    internal fun recentSource(withinMs:Long=1200L):Pressed? {
        val p=recent(withinMs)?:return null
        return if(pressed?.inflate(24f)?.contains(p)==true)source?.get() else null
    }
    /** The tapped thing as one picture, to turn into its page on the way. Null where pictures of layers are not to be had. */
    internal suspend fun picture(of:Pressed?):androidx.compose.ui.graphics.ImageBitmap? {
        if(of==null||LiquidGlassKit.softwareRenderedDevice)return null
        return try{of.picture()?.takeIf{it.size.width in 1..6000&&it.size.height in 1..6000}?.toImageBitmap()}
            catch(stop:CancellationException){throw stop}catch(_:Throwable){null}
    }
    private const val SPOT=72f
}
