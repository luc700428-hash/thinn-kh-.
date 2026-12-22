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
    val gesture=remember {Animatable(0f)}
    val scope=rememberCoroutineScope()
    // 26.1 一鏡到底: the page grows out of what was tapped and goes back into it, in one continuous
    // motion. One spring value (0 closed, 1 open) drives it; opening, closing and opening again
    // before the last motion ended simply send the same spring to a new target, so the page turns
    // around mid-way with its current speed instead of jumping or starting over.
    val open=remember{Animatable(if(visible)1f else 0f)}
    var shown by remember{mutableStateOf(visible)}
    var origin by remember{mutableStateOf(TouchOrigin.recent())}
    // The page opened last is on top. Opening B while A is still going home used to depend on the
    // order of the two in the code, so A could shrink away over the new page.
    var depth by remember{mutableFloatStateOf(0f)}
    val haptics=io.atmos.weather.haptics.LocalHapticEngine.current
    LaunchedEffect(visible,reduce) {
        if(visible) {
            gesture.snapTo(0f)
            if(!shown||open.value<.02f)origin=TouchOrigin.recent()
            depth=FluidMotion.nextDepth()
            shown=true
            if(reduce)open.snapTo(1f) else {
                open.animateTo(1f,FluidMotion.open)
                // The page lands: one soft low tick as it settles into place.
                haptics?.play(io.atmos.weather.haptics.HapticEngine.Event.LAND)
            }
        } else {
            if(reduce)open.snapTo(0f) else open.animateTo(0f,FluidMotion.close)
            shown=false
        }
    }
    if(visible) HideDock()
    PredictiveBackHandler(enabled=visible) {events ->
        try {
            events.collect {gesture.snapTo(if(reduce)0f else it.progress.coerceIn(0f,1f))}
            onBack()
        } catch(cancel:CancellationException) {
            scope.launch {gesture.animateTo(0f,spring(.82f,430f))}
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
    BoxWithConstraints(Modifier.zIndex(depth).fillMaxSize().padding(start=inset).onGloballyPositioned{
        // Window to screen: where this window sits on the screen (it is not always at 0,0).
        val screen=IntArray(2);val window=IntArray(2);view.getLocationOnScreen(screen);view.getLocationInWindow(window)
        corner=it.positionInWindow()+androidx.compose.ui.geometry.Offset((screen[0]-window[0]).toFloat(),(screen[1]-window[1]).toFloat())}) {
        val width=constraints.maxWidth.toFloat();val height=constraints.maxHeight.toFloat()
        val radius=with(density){FluidMotion.CORNER_DP.dp.toPx()}
        // What lies behind steps back a little while a page travels over it.
        Box(Modifier.fillMaxSize().drawBehind{val p=(open.value*(1f-gesture.value)).coerceIn(0f,1f);if(p>.001f)drawRect(androidx.compose.ui.graphics.Color.Black,alpha=(if(reduce)0f else .13f)*p)})
        // A page on its way home is only a picture: it is laid out beside the screen and drawn back in
        // place, so a finger (and TalkBack) goes through it and the next page can be opened at once.
        val aside=if(visible)0 else constraints.maxWidth*3
        Box(Modifier.fillMaxSize().then(if(visible)Modifier else Modifier.clearAndSetSemantics{}).drawWithContent{if(aside==0)drawContent() else translate(left=-aside.toFloat()){this@drawWithContent.drawContent()}}
            .offset{androidx.compose.ui.unit.IntOffset(aside,0)}.graphicsLayer {
            val p=open.value
            val pose=FluidMotion.pose(p,origin?.let{it-corner},width,height,reduce)
            scaleX=pose.scale;scaleY=pose.scale
            transformOrigin=androidx.compose.ui.graphics.TransformOrigin(pose.pivotX,pose.pivotY)
            // The back swipe still pulls the page to the right, as before.
            translationX=gesture.value*width
            alpha=pose.alpha*(1f-.12f*gesture.value)
            val r=radius*pose.round
            if(r>.5f){shape=androidx.compose.foundation.shape.RoundedCornerShape(r);clip=true} else {shape=androidx.compose.ui.graphics.RectangleShape;clip=false}
        }.background(MaterialTheme.colorScheme.background)){
            // Fixed detail controls retain a readable area above a floating Dock.
            // The outer background still fills the page behind its clear glass.
            val bottom=LocalWorkspaceBottomClearance.current
            CompositionLocalProvider(LocalWorkspaceBottomClearance provides 0.dp) {
                // A full-bleed page keeps the dock clearance to pad its own scrolling content.
                if(fullBleed) CompositionLocalProvider(LocalWorkspaceBottomClearance provides bottom){Box(Modifier.fillMaxSize()){AppearSequenceScope{CompositionLocalProvider(LocalDetailPageHost provides true){content()}}}}
                else AdaptivePageFrame(Modifier.padding(bottom=bottom)){AppearSequenceScope{CompositionLocalProvider(LocalDetailPageHost provides true){content()}}}
            }
        }
    }
}

/**
 * 26.1: where the finger last went down on the screen (raw screen pixels), recorded by
 * MainActivity for every touch. A page opened right after a tap grows out of that spot; one opened
 * without a recent tap (a notification, a link) grows from the middle of the screen.
 */
object TouchOrigin {
    @Volatile private var x=0f
    @Volatile private var y=0f
    @Volatile private var at=0L
    fun down(rawX:Float,rawY:Float){x=rawX;y=rawY;at=android.os.SystemClock.uptimeMillis()}
    /** The last touch if it was within [withinMs], else null. */
    fun recent(withinMs:Long=1200L):androidx.compose.ui.geometry.Offset? =
        if(at>0L&&android.os.SystemClock.uptimeMillis()-at<=withinMs)androidx.compose.ui.geometry.Offset(x,y) else null
}

/**
 * 26.1 流體動效: the springs and the shape of a page's continuous open and close. Only layer
 * properties change per frame (scale, corner, alpha), so the page is never laid out or recomposed
 * while it moves and runs at the screen's full refresh rate.
 */
object FluidMotion {
    /** The page starts at this share of the screen around the tapped spot. */
    const val START_SCALE=.14f
    const val CORNER_DP=34f
    /** Slightly under-damped: the page arrives softly with a hint of settle, about 0.45 s. */
    val open=spring<Float>(dampingRatio=.86f,stiffness=300f)
    /** Critically damped and a bit quicker: it goes home without bouncing past it. */
    val close=spring<Float>(dampingRatio=1f,stiffness=420f)

    private var depth=0f
    /** A layer order that only grows: whatever opens now lies over everything opened before. */
    internal fun nextDepth():Float {depth+=1f;return depth}

    data class Pose(val scale:Float,val pivotX:Float,val pivotY:Float,val alpha:Float,val round:Float)

    /**
     * The page at openness [p] (0 closed … 1 open; a spring may pass 1 a little) growing from
     * [origin] (in the layer's own pixels; null: the middle) inside a [width]×[height] layer.
     */
    fun pose(p:Float,origin:androidx.compose.ui.geometry.Offset?,width:Float,height:Float,reduce:Boolean):Pose {
        if(reduce)return Pose(1f,.5f,.5f,p.coerceIn(0f,1f),0f)
        val k=p.coerceIn(0f,1.08f)
        val scale=START_SCALE+(1f-START_SCALE)*k
        val px=if(origin==null||width<=0f).5f else (origin.x/width).coerceIn(0f,1f)
        val py=if(origin==null||height<=0f).5f else (origin.y/height).coerceIn(0f,1f)
        // Visible almost at once (a tapped card becomes the page), fully opaque by a third of the way.
        val alpha=(k/.32f).coerceIn(0f,1f)
        // Rounded like a card while small, square edges once it fills the screen.
        val round=(1f-k).coerceIn(0f,1f).let{1f-(1f-it)*(1f-it)*(1f-it)}.coerceAtLeast(if(k<.999f).15f else 0f)
        return Pose(scale,px,py,alpha,round)
    }
}

/**
 * 26.1: a full-screen page window (a dialog) grows out of the tapped spot as it opens, with the same
 * spring and shape as [MainDetailLayer]. Its window has no enter animation of its own.
 */
@Composable fun FluidEnter(content:@Composable ()->Unit) {
    val reduce=rememberAppleReduceMotion()
    val origin=remember{TouchOrigin.recent()}
    val open=remember{Animatable(if(reduce)1f else 0f)}
    LaunchedEffect(Unit){if(!reduce)open.animateTo(1f,FluidMotion.open)}
    val view=androidx.compose.ui.platform.LocalView.current
    val density=androidx.compose.ui.platform.LocalDensity.current
    var corner by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned{
        val screen=IntArray(2);val window=IntArray(2);view.getLocationOnScreen(screen);view.getLocationInWindow(window)
        corner=it.positionInWindow()+androidx.compose.ui.geometry.Offset((screen[0]-window[0]).toFloat(),(screen[1]-window[1]).toFloat())}) {
        val width=constraints.maxWidth.toFloat();val height=constraints.maxHeight.toFloat()
        val radius=with(density){FluidMotion.CORNER_DP.dp.toPx()}
        Box(Modifier.fillMaxSize().graphicsLayer {
            val pose=FluidMotion.pose(open.value,origin?.let{it-corner},width,height,reduce)
            scaleX=pose.scale;scaleY=pose.scale;alpha=pose.alpha
            transformOrigin=androidx.compose.ui.graphics.TransformOrigin(pose.pivotX,pose.pivotY)
            val r=radius*pose.round
            if(r>.5f){shape=androidx.compose.foundation.shape.RoundedCornerShape(r);clip=true} else {shape=androidx.compose.ui.graphics.RectangleShape;clip=false}
        }){content()}
    }
}
