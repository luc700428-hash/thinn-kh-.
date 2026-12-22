package io.atmos.weather.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Waiting, in the points the rest of the app is drawn with. Every value that changes per frame is
 * read while drawing: these used to recompose whatever page they stood on, every frame they turned.
 */
@Composable
fun IOSActivityIndicator(modifier:Modifier=Modifier,color:Color=MaterialTheme.colorScheme.onSurfaceVariant,strokeWidth:Dp=2.dp) {
    val reduce=rememberAppleReduceMotion()
    val phase=if(reduce)remember{mutableFloatStateOf(0f)} else rememberInfiniteTransition(label="活動指示").animateFloat(0f,1f,infiniteRepeatable(tween(1050,easing=LinearEasing)),label="繞行")
    Canvas(modifier.defaultMinSize(22.dp,22.dp).semantics {progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate}) {
        pointRing(size.minDimension*.40f,phase.value,color,minOf(size.minDimension*.095f,strokeWidth.toPx()*1.35f))
    }
}

/** Points on a circle; a crest runs round it, each point swelling as it passes. */
internal fun DrawScope.pointRing(radius:Float,phase:Float,color:Color,dot:Float,count:Int=9,shown:Float=1f) {
    for(i in 0 until count) {
        val place=i/count.toFloat();val seen=((shown*count)-i).coerceIn(0f,1f);if(seen<=0f)continue
        val behind=(phase-place).let{it-kotlin.math.floor(it)};val crest=(1f-behind)*(1f-behind)
        val a=(place*2*PI-PI/2).toFloat()
        drawCircle(color.copy(alpha=color.alpha*(.24f+.76f*crest)*seen),dot*(.62f+.62f*crest)*(.4f+.6f*seen),center+Offset(cos(a),sin(a))*radius)
    }
}

/** A line of points; those behind [progress] are lit, the one at its head swells. */
@Composable
fun IOSLinearProgressIndicator(progress:()->Float,modifier:Modifier=Modifier,color:Color=MaterialTheme.colorScheme.primary,
    trackColor:Color=MaterialTheme.colorScheme.surfaceVariant) {
    val value=progress().takeIf{it.isFinite()}?.coerceIn(0f,1f)?:0f
    val smooth=animateFloatAsState(value,tween(if(rememberAppleReduceMotion())0 else 180),label="實際進度")
    Canvas(modifier.fillMaxWidth().height(6.dp).semantics {progressBarRangeInfo=ProgressBarRangeInfo(value,0f..1f)}) {
        val at=smooth.value;pointLine(trackColor,color){x->if(at<=0f)0f else PointGrid.smooth(at+.012f,at-.012f,x)}
    }
}

@Composable
fun IOSLinearProgressIndicator(modifier:Modifier=Modifier,color:Color=MaterialTheme.colorScheme.primary,
    trackColor:Color=MaterialTheme.colorScheme.surfaceVariant) {
    val reduce=rememberAppleReduceMotion()
    val phase=if(reduce)remember{mutableFloatStateOf(.5f)} else rememberInfiniteTransition(label="等待資料").animateFloat(-.2f,1.2f,infiniteRepeatable(tween(1300,easing=FastOutSlowInEasing)),label="進度光點")
    Canvas(modifier.fillMaxWidth().height(6.dp).semantics {progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate}) {
        val at=phase.value;pointLine(trackColor,color){x->PointGrid.bell((x-at)/(if(x>at).05f else .16f))}
    }
}
private inline fun DrawScope.pointLine(rest:Color,lit:Color,amount:(Float)->Float) {
    val gap=8.dp.toPx();val n=(size.width/gap).toInt().coerceAtLeast(2);val step=(size.width-size.height)/(n-1)
    for(i in 0 until n) {val x=i/(n-1f);val k=amount(x).coerceIn(0f,1f);drawCircle(lerp(rest,lit,k),size.height*(.26f+.20f*k),Offset(size.height/2+i*step,center.y))}
}
