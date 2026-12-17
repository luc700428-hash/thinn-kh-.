package io.atmos.weather.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.*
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
import androidx.compose.ui.draw.drawWithContent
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
    LaunchedEffect(visible){if(visible)gesture.snapTo(0f)}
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
    AnimatedVisibility(visible=visible,modifier=Modifier.fillMaxSize().padding(start=inset),
        // iOS navigation: the page slides in from the right edge on a critically damped spring, no fade.
        enter=if(reduce)fadeIn(tween(150)) else slideInHorizontally(AppleMotion.push()){it},
        exit=if(reduce)fadeOut(tween(150)) else slideOutHorizontally(AppleMotion.push()){it}) {
        // Fully open (not sliding, not being swiped back) over the whole width: the tabs below can rest.
        val settled by remember { derivedStateOf { transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible && gesture.value == 0f } }
        val covering = coversTabs && settled && inset == 0.dp
        DisposableEffect(covering) { if (covering) DetailCover.add(); onDispose { if (covering) DetailCover.remove() } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width=constraints.maxWidth.toFloat()
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationX=gesture.value*width;alpha=1f-.12f*gesture.value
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
}
