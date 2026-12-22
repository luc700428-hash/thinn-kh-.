package io.atmos.weather.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.animation.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
}

/** Skips drawing while a detail page covers it (state read only while drawing). */
fun androidx.compose.ui.Modifier.hiddenUnderDetail(): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.drawWithContent { if (!DetailCover.covered) drawContent() })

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
    // it. One spring value (0 closed, 1 open) drives it; opening, closing and opening again before
    // the last motion ended simply send the same spring to a new target, so the page turns around
    // mid-way with its current speed instead of jumping or starting over.
    val open=remember{Animatable(if(visible)1f else 0f)}
    // The back swipe holds the page like a card: it draws in a little under the finger (never pushed
    // aside) and, let go, carries on from there into the place it came from.
    val gesture=remember{Animatable(0f)}
    var pull by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    val scope=rememberCoroutineScope()
    var shown by remember{mutableStateOf(visible)}
    var origin by remember{mutableStateOf(TouchOrigin.recentBox())}
    // The page opened last is on top. Opening B while A is still going home used to depend on the
    // order of the two in the code, so A could shrink away over the new page.
    var depth by remember{mutableFloatStateOf(0f)}
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    LaunchedEffect(visible,reduce) {
        if(visible) {
            if(!shown||open.value<.02f){origin=TouchOrigin.recentBox();gesture.snapTo(0f)}
            else launch{gesture.animateTo(0f,FluidMotion.open)}
            depth=FluidMotion.nextDepth()
            shown=true
            if(reduce)open.snapTo(1f) else {
                FluidMotion.moving{open.animateTo(1f,FluidMotion.open)}
                // The page lands: one soft low tick as it settles into place.
                haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.LAND)
            }
        } else {
            if(reduce)open.snapTo(0f) else FluidMotion.moving{open.animateTo(0f,FluidMotion.close)}
            shown=false
            gesture.snapTo(0f)
        }
    }
    if(visible) HideDock()
    PredictiveBackHandler(enabled=visible) {events ->
        try {
            FluidMotion.moving{
                var from:androidx.compose.ui.geometry.Offset?=null
                events.collect {
                    val at=androidx.compose.ui.geometry.Offset(it.touchX,it.touchY);val start=from?:at.also{p->from=p}
                    pull=at-start
                    gesture.snapTo(if(reduce)0f else it.progress.coerceIn(0f,1f))
                }
            }
            onBack()
        } catch(cancel:CancellationException) {
            scope.launch {gesture.animateTo(0f,spring(1f,430f))}
            throw cancel
        }
    }
    if(!shown&&!visible)return
    // Fully open (not moving, not being swiped back) over the whole width: the tabs below can rest.
    // Keyed by [visible]: a plain remember kept the first value (closed), so an open page never
    // counted as covering and the tabs behind it went on drawing every frame.
    val settled by remember(visible) { derivedStateOf { visible && open.value >= 1f && !open.isRunning && gesture.value == 0f } }
    val covering = coversTabs && settled && inset == 0.dp
    DisposableEffect(covering) { if (covering) DetailCover.add(); onDispose { if (covering) DetailCover.remove() } }
    val view=androidx.compose.ui.platform.LocalView.current
    val density=androidx.compose.ui.platform.LocalDensity.current
    var corner by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    BoxWithConstraints(Modifier.zIndex(depth).fillMaxSize().padding(start=inset).onGloballyPositioned{corner=it.positionInWindow()+view.windowOnScreen()}) {
        val width=constraints.maxWidth.toFloat();val height=constraints.maxHeight.toFloat()
        // What lies behind steps back a little while a page travels over it.
        Box(Modifier.fillMaxSize().drawBehind{val p=(open.value*(1f-.55f*gesture.value)).coerceIn(0f,1f);if(p>.001f)drawRect(androidx.compose.ui.graphics.Color.Black,alpha=(if(reduce)0f else .30f)*p)})
        // A page on its way home is only a picture: it is laid out beside the screen and drawn back in
        // place, so a finger (and TalkBack) goes through it and the next page can be opened at once.
        val aside=if(visible)0 else constraints.maxWidth*3
        Box(Modifier.fillMaxSize().then(if(visible)Modifier else Modifier.clearAndSetSemantics{}).drawWithContent{if(aside==0)drawContent() else translate(left=-aside.toFloat()){this@drawWithContent.drawContent()}}
            .offset{androidx.compose.ui.unit.IntOffset(aside,0)}.graphicsLayer {
            fluid(FluidMotion.pose(open.value,origin?.translate(-corner.x,-corner.y),width,height,density.density,gesture.value,pull.x,pull.y,reduce))
        }.background(MaterialTheme.colorScheme.background)){
            // Fixed detail controls retain a readable area above a floating Dock.
            // The outer background still fills the page behind its clear glass.
            val bottom=LocalWorkspaceBottomClearance.current
            CompositionLocalProvider(LocalWorkspaceBottomClearance provides 0.dp) {
                // A full-bleed page keeps the dock clearance to pad its own scrolling content.
                if(fullBleed) CompositionLocalProvider(LocalWorkspaceBottomClearance provides bottom){Box(Modifier.fillMaxSize()){CompositionLocalProvider(LocalDetailPageHost provides true,LocalAppearInPlace provides true){content()}}}
                else AdaptivePageFrame(Modifier.padding(bottom=bottom)){CompositionLocalProvider(LocalDetailPageHost provides true,LocalAppearInPlace provides true){content()}}
            }
        }
    }
}

/** Where this view's window sits on the screen (it is not always at 0,0). */
private fun android.view.View.windowOnScreen():androidx.compose.ui.geometry.Offset {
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
    @Volatile private var x=0f
    @Volatile private var y=0f
    @Volatile private var at=0L
    @Volatile private var pressed:androidx.compose.ui.geometry.Rect?=null
    fun down(rawX:Float,rawY:Float){x=rawX;y=rawY;at=android.os.SystemClock.uptimeMillis();pressed=null}
    /** What the finger is on, in screen pixels. */
    fun pressed(box:androidx.compose.ui.geometry.Rect){if(box.width>1f&&box.height>1f)pressed=box}
    /** The last touch if it was within [withinMs], else null. */
    fun recent(withinMs:Long=1200L):androidx.compose.ui.geometry.Offset? =
        if(at>0L&&android.os.SystemClock.uptimeMillis()-at<=withinMs)androidx.compose.ui.geometry.Offset(x,y) else null
    /** What was tapped, or a small spot under the finger when it did not say how large it is. */
    fun recentBox(withinMs:Long=1200L):androidx.compose.ui.geometry.Rect? {
        val p=recent(withinMs)?:return null
        return pressed?.takeIf{it.inflate(24f).contains(p)}?:androidx.compose.ui.geometry.Rect(p,SPOT)
    }
    private const val SPOT=72f
}

/**
 * 26.1 流體動效: the springs and the shape of a page's continuous open and close. Only layer
 * properties change per frame, and while it moves the page is one picture on the graphics chip
 * ([fluid]), so it is never laid out, recomposed or drawn again and runs at the top refresh rate.
 */
object FluidMotion {
    /** Settles without a bounce: a page is large, and a large thing that overshoots looks loose. About 0.42 s. */
    val open=spring<Float>(dampingRatio=1f,stiffness=340f,visibilityThreshold=.0006f)
    val close=spring<Float>(dampingRatio=1f,stiffness=420f,visibilityThreshold=.0012f)
    /** How far the back swipe draws the page in, and how round its corners get (dp). */
    const val HELD=.10f
    const val HELD_CORNER_DP=36f
    const val BOX_CORNER_DP=22f

    private var depth=0f
    /** A layer order that only grows: whatever opens now lies over everything opened before. */
    internal fun nextDepth():Float {depth+=1f;return depth}

    private var travelling=0
    /** While a page travels its pictures hold still, so the page stays one finished picture. */
    val busy:Boolean get()=travelling>0
    suspend fun <T> moving(block:suspend ()->T):T {travelling++;try{return block()}finally{travelling--}}

    /** The page's frame ([left]…[bottom], in the layer's pixels), its corners, and how far it has faded in. */
    data class Pose(val left:Float,val top:Float,val right:Float,val bottom:Float,val corner:Float,val alpha:Float,val still:Boolean) {
        val width:Float get()=right-left
        val height:Float get()=bottom-top
    }

    /**
     * The page at openness [p] (0 closed … 1 open) between [box], what was tapped (null: a card in
     * the middle), and the whole [width]×[height] layer. [held] is the back swipe's progress and
     * [pullX], [pullY] how far the finger went.
     */
    fun pose(p:Float,box:androidx.compose.ui.geometry.Rect?,width:Float,height:Float,density:Float,held:Float=0f,pullX:Float=0f,pullY:Float=0f,reduce:Boolean=false):Pose {
        val k=p.coerceIn(0f,1f)
        if(reduce)return Pose(0f,0f,width,height,0f,k,k>=1f)
        val g=held.coerceIn(0f,1f).let{1f-(1f-it)*(1f-it)}
        // Held by a back swipe: a card a little smaller than the screen, leaning towards the finger.
        val inX=width*HELD*g/2f;val inY=height*HELD*g/2f
        val x=(pullX*.06f).coerceIn(-inX*.8f,inX*.8f);val y=(pullY*.10f).coerceIn(-inY*.8f,inY*.8f)
        // The page shows only what fits the thing it grows from: same width, its own height.
        val from=(box?:androidx.compose.ui.geometry.Rect(width*.12f,height*.2f,width*.88f,height*.8f)).let{b->
            val l=b.left.coerceIn(0f,width);val t=b.top.coerceIn(0f,height)
            androidx.compose.ui.geometry.Rect(l,t,b.right.coerceIn(l+width.coerceAtMost(24f),maxOf(width,l+24f)),b.bottom.coerceIn(t+height.coerceAtMost(24f),maxOf(height,t+24f)))}
        fun mix(a:Float,b:Float)=a+(b-a)*k
        val whole=HELD_CORNER_DP*density*(held*5f).coerceIn(0f,1f)
        // Round while it is a card on its way, square again only at the very end, under the glass's own corners.
        val travelling=BOX_CORNER_DP*density+(HELD_CORNER_DP-BOX_CORNER_DP)*density*k
        val corner=maxOf(travelling*((1f-k)*14f).coerceIn(0f,1f),whole)
        return Pose(mix(from.left,inX+x),mix(from.top,inY+y),mix(from.right,width-inX+x),mix(from.bottom,height-inY+y),
            corner.coerceAtMost(minOf(mix(from.right-from.left,width),mix(from.bottom-from.top,height))/2f),(k/.22f).coerceIn(0f,1f),k>=1f&&held<=0f)
    }
}

/** Lays a page on its [pose]: as wide as its frame, cut to its height, drawn once and moved as one picture. */
internal fun androidx.compose.ui.graphics.GraphicsLayerScope.fluid(pose:FluidMotion.Pose) {
    alpha=pose.alpha
    if(pose.still||size.width<=0f){scaleX=1f;scaleY=1f;translationX=0f;translationY=0f;clip=false;shape=androidx.compose.ui.graphics.RectangleShape;compositingStrategy=androidx.compose.ui.graphics.CompositingStrategy.Auto;return}
    val k=pose.width/size.width
    transformOrigin=androidx.compose.ui.graphics.TransformOrigin(0f,0f)
    scaleX=k;scaleY=k;translationX=pose.left;translationY=pose.top
    shape=CardFrame(pose.height/k,pose.corner/k);clip=true
    // The page is kept as a picture while it travels: letters are not cut anew for every size it passes.
    // (Emulators that draw in software lose track of such pictures, so there it is drawn directly.)
    compositingStrategy=if(LiquidGlassKit.softwareRenderedDevice)androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha else androidx.compose.ui.graphics.CompositingStrategy.Offscreen
}
/** The upper [height] of a page with round corners. */
private data class CardFrame(val height:Float,val corner:Float):androidx.compose.ui.graphics.Shape {
    override fun createOutline(size:androidx.compose.ui.geometry.Size,layoutDirection:androidx.compose.ui.unit.LayoutDirection,density:androidx.compose.ui.unit.Density)=
        androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(0f,0f,size.width,height.coerceAtMost(size.height),androidx.compose.ui.geometry.CornerRadius(corner)))
}

/**
 * 26.1: a full-screen page window (a dialog) grows out of what was tapped as it opens, with the same
 * spring and shape as [MainDetailLayer]. Its window has no enter animation of its own.
 */
@Composable fun FluidEnter(content:@Composable ()->Unit) {
    val reduce=rememberAppleReduceMotion()
    val origin=remember{TouchOrigin.recentBox()}
    val open=remember{Animatable(if(reduce)1f else 0f)}
    LaunchedEffect(Unit){if(!reduce)FluidMotion.moving{open.animateTo(1f,FluidMotion.open)}}
    val view=androidx.compose.ui.platform.LocalView.current
    val density=androidx.compose.ui.platform.LocalDensity.current
    var corner by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned{corner=it.positionInWindow()+view.windowOnScreen()}) {
        val width=constraints.maxWidth.toFloat();val height=constraints.maxHeight.toFloat()
        Box(Modifier.fillMaxSize().graphicsLayer {
            fluid(FluidMotion.pose(open.value,origin?.translate(-corner.x,-corner.y),width,height,density.density,reduce=reduce))
        }){content()}
    }
}
