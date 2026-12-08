package io.atmos.weather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

/**
 * The one layout every settings detail page uses: the same header, the same scrolling column
 * and the same readable width. On tablets, unfolded foldables and landscape the column stays
 * centred at a comfortable width instead of stretching edge to edge.
 */
@Composable fun SettingsPageScaffold(title:String,onBack:()->Unit,content:@Composable ColumnScope.()->Unit) {
    val palette=MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(palette.background).statusBarsPadding().navigationBarsPadding()) {
        IOSSettingsHeader(title,onBack)
        Box(Modifier.fillMaxSize().appleBouncingScroll().verticalScroll(rememberScrollState()),contentAlignment=Alignment.TopCenter) {
            Column(Modifier.widthIn(max=640.dp).fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                content()
                Spacer(Modifier.height(100.dp))
            }
        }
    }
}

enum class HeroTone { GOOD, NEEDS_ACTION, NEUTRAL }

/**
 * The picture card at the top of a settings page: an animated illustration of what the
 * feature looks like, one line saying what it does, its state and the single thing to do next.
 */
@Composable fun SettingsHeroCard(title:String,caption:String,status:String?,tone:HeroTone,
    primary:Pair<String,()->Unit>?=null,secondary:Pair<String,()->Unit>?=null,art:@Composable BoxScope.()->Unit) {
    val palette=MaterialTheme.colorScheme
    IOSV25SettingsGroup {
        Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(topStart=20.dp,topEnd=20.dp)),contentAlignment=Alignment.Center){art()}
        Column(Modifier.padding(horizontal=16.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(title,color=palette.onSurface,fontSize=20.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                if(status!=null)StatusPill(status,tone)
            }
            Text(caption,color=palette.onSurfaceVariant,fontSize=15.sp,lineHeight=21.sp)
            if(primary!=null)GlassButton(onClick=primary.second,modifier=Modifier.fillMaxWidth().padding(top=4.dp)){Text(primary.first)}
            if(secondary!=null)GlassOutlinedButton(onClick=secondary.second,modifier=Modifier.fillMaxWidth()){Text(secondary.first)}
        }
    }
}

@Composable private fun StatusPill(text:String,tone:HeroTone) {
    val c=when(tone){HeroTone.GOOD->IOSColors.green;HeroTone.NEEDS_ACTION->IOSColors.orange;HeroTone.NEUTRAL->MaterialTheme.colorScheme.onSurfaceVariant}
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(c.copy(alpha=.14f)).padding(horizontal=10.dp,vertical=4.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(text,color=c,fontSize=14.sp,fontWeight=FontWeight.Medium)
    }
}

/** A switch row with the same coloured icon tile as the main settings list. */
@Composable fun IconToggleRow(icon:ImageVector,color:Color,title:String,value:Boolean,change:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight=52.dp).padding(start=15.dp,end=14.dp,top=6.dp,bottom=6.dp),
        verticalAlignment=Alignment.CenterVertically) {
        IOSIconTile(icon,color)
        Spacer(Modifier.width(12.dp))
        Text(title,color=MaterialTheme.colorScheme.onSurface,fontSize=17.sp,modifier=Modifier.weight(1f))
        GlassSwitch(checked=value,onCheckedChange=change)
    }
}

/** "更多選項": details most people never need stay folded away until asked for. */
@Composable fun SettingsDisclosure(title:String,content:@Composable ColumnScope.()->Unit) {
    var open by rememberSaveable(title){mutableStateOf(false)}
    val turn by animateFloatAsState(if(open)180f else 0f,spring(.8f,400f),label="disclosure")
    val palette=MaterialTheme.colorScheme
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel=title){open=!open}.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,color=palette.primary,fontSize=16.sp,modifier=Modifier.weight(1f))
            Icon(Icons.Rounded.ExpandMore,null,tint=palette.primary,modifier=Modifier.size(22.dp).graphicsLayer{rotationZ=turn})
        }
        AnimatedVisibility(open,enter=fadeIn(tween(200))+expandVertically(spring(.9f,380f)),exit=fadeOut(tween(140))+shrinkVertically(tween(220))) {
            Column(verticalArrangement=Arrangement.spacedBy(10.dp)){content()}
        }
    }
}

/** Where this phone shows ongoing events, for [LiveSurfaceArt]. */
enum class SurfaceArt { NOW_BAR, ISLAND, CHIP, NOTIFICATION }

/** Size animated in the layout phase: the loop never recomposes, it only re-measures. */
private fun Modifier.animatedSize(w:()->androidx.compose.ui.unit.Dp,h:()->androidx.compose.ui.unit.Dp)=layout { m,_ ->
    val pw=w().roundToPx().coerceAtLeast(0);val ph=h().roundToPx().coerceAtLeast(0)
    val p=m.measure(androidx.compose.ui.unit.Constraints.fixed(pw,ph));layout(pw,ph){p.place(0,0)}
}
private fun Modifier.fillFraction(f:()->Float)=layout { m,c ->
    val pw=(c.maxWidth*f().coerceIn(0f,1f)).roundToInt();val p=m.measure(androidx.compose.ui.unit.Constraints.fixed(pw,c.maxHeight));layout(pw,c.maxHeight){p.place(0,0)}
}

/**
 * Plays the little demo three times, then rests on its most telling moment ([rest]); it starts
 * again whenever the page comes back. With reduced motion it simply shows that moment.
 */
@Composable internal fun rememberArtLoop(ms:Int,rest:Float,replay:Int=0):State<Float> {
    val t=remember{Animatable(rest)}
    val reduce=rememberAppleReduceMotion()
    LaunchedEffect(reduce,replay){
        if(reduce){t.snapTo(rest);return@LaunchedEffect}
        repeat(3){t.snapTo(0f);t.animateTo(1f,tween(ms,easing=LinearEasing))}
        t.snapTo(0f);t.animateTo(rest,tween((ms*rest).toInt(),easing=LinearEasing))
    }
    return t.asState()
}

/** Grow in, hold while counting down, tuck away. */
private fun openAt(t:Float)=when{t<.12f->0f;t<.30f->FastOutSlowInEasing.transform((t-.12f)/.18f);t<.80f->1f;t<.94f->1f-FastOutSlowInEasing.transform((t-.80f)/.14f);else->0f}

/**
 * A small phone that acts out the feature on a loop: a rain countdown grows out of the
 * Samsung Now Bar, the Xiaomi island or the status-bar chip, ticks down, then tucks away.
 * The animation is read only while laying out and drawing, so it costs no recomposition.
 */
@Composable fun LiveSurfaceArt(kind:SurfaceArt,modifier:Modifier=Modifier) {
    val t=rememberArtLoop(5200,.55f)
    val open={openAt(t.value)}
    val minutes by remember{derivedStateOf{12-((t.value-.30f).coerceIn(0f,.5f)*6f).toInt()}}
    val progress={((t.value-.30f)/.5f).coerceIn(0f,1f)}
    val textAlpha={((open()-.6f)/.4f).coerceIn(0f,1f)}
    val ink=Color(0xFF1C1C1E);val accent=Color(0xFF4FA3FF)
    Box(modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF203A6B),Color(0xFF4B3C8F),Color(0xFFB66A8F)),Offset.Zero,Offset(900f,700f))),
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.fillMaxSize()){drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.22f),Color.Transparent),center,size.minDimension*.55f),size.minDimension*.55f)}
        Box(Modifier.width(118.dp).height(190.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF0E0F14))
            .border(3.dp,Color(0xFF2C2E36),RoundedCornerShape(24.dp)).padding(5.dp)) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(19.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2C4E8A),Color(0xFF6C5A9E),Color(0xFFE29A8B))))) {
                Text("22:01",color=Color.White,fontSize=28.sp,fontWeight=FontWeight.Light,modifier=Modifier.align(Alignment.TopCenter).padding(top=30.dp))
                when(kind) {
                    SurfaceArt.NOW_BAR -> {
                        Row(Modifier.align(Alignment.BottomCenter).padding(bottom=12.dp).animatedSize({lerp(30.dp,100.dp,open())},{28.dp})
                            .clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha=.94f)).padding(horizontal=8.dp),
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(accent))
                            Text("$minutes 分",color=ink,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false,
                                modifier=Modifier.padding(start=5.dp).graphicsLayer{alpha=textAlpha()})
                        }
                        StatusChip(open,minutes,Modifier.align(Alignment.TopStart).padding(start=8.dp,top=6.dp))
                    }
                    SurfaceArt.ISLAND -> {
                        Column(Modifier.align(Alignment.TopCenter).padding(top=4.dp).animatedSize({lerp(30.dp,100.dp,open())},{lerp(11.dp,40.dp,open())})
                            .clip(RoundedCornerShape(14.dp)).background(Color.Black).padding(horizontal=8.dp),
                            verticalArrangement=Arrangement.Center) {
                            Row(Modifier.graphicsLayer{alpha=textAlpha()},verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(10.dp).clip(CircleShape).background(accent));Spacer(Modifier.width(5.dp))
                                Text("$minutes 分",color=Color.White,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false)
                            }
                            Box(Modifier.padding(top=3.dp).fillMaxWidth().height(3.dp).graphicsLayer{alpha=textAlpha()}.clip(CircleShape).background(Color.White.copy(alpha=.2f))) {
                                Box(Modifier.fillMaxHeight().fillFraction(progress).background(accent))
                            }
                        }
                    }
                    SurfaceArt.CHIP, SurfaceArt.NOTIFICATION -> {
                        if(kind==SurfaceArt.CHIP)StatusChip(open,minutes,Modifier.align(Alignment.TopStart).padding(start=8.dp,top=6.dp))
                        Column(Modifier.align(Alignment.BottomCenter).padding(start=7.dp,end=7.dp,bottom=12.dp).fillMaxWidth()
                            .graphicsLayer{alpha=open();translationY=(1f-open())*24.dp.toPx()}
                            .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha=.92f)).padding(7.dp)) {
                            Text("$minutes 分後下雨",color=ink,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
                            Box(Modifier.padding(top=4.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(ink.copy(alpha=.12f))) {
                                Box(Modifier.fillMaxHeight().fillFraction(progress).background(accent))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun StatusChip(open:()->Float,minutes:Int,modifier:Modifier) {
    Row(modifier.graphicsLayer{val o=open();alpha=o;scaleX=.6f+.4f*o;scaleY=.6f+.4f*o}.clip(RoundedCornerShape(99.dp))
        .background(Color(0xFF4FA3FF)).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
        Text("$minutes′",color=Color.White,fontSize=14.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
    }
}

/** The lock-screen weather status acted out: a calm temperature chip, or a card only when rain is coming. */
@Composable fun LockWeatherArt(always:Boolean,off:Boolean,modifier:Modifier=Modifier) {
    val t=rememberArtLoop(4800,.5f)
    val event={val x=t.value;when{off->0f;always->1f;x<.2f->0f;x<.35f->FastOutSlowInEasing.transform((x-.2f)/.15f);x<.8f->1f;x<.92f->1f-(x-.8f)/.12f;else->0f}}
    Box(modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.verticalGradient(listOf(Color(0xFF2C4E8A),Color(0xFF6C5A9E)))),contentAlignment=Alignment.Center) {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Text("22:01",color=Color.White,fontSize=34.sp,fontWeight=FontWeight.Light)
            Row(Modifier.padding(top=8.dp).graphicsLayer{val e=event();alpha=if(off).25f else .35f+.65f*e;scaleX=.9f+.1f*e;scaleY=.9f+.1f*e}
                .clip(RoundedCornerShape(99.dp)).background(Color.White.copy(alpha=.9f)).padding(horizontal=12.dp,vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Text(if(always)"☁ 21°  ☂ 30%" else "☂ 1 小時內下雨",color=Color(0xFF1C1C1E),fontSize=14.sp,fontWeight=FontWeight.Medium)
            }
        }
    }
}

/** A glass card over a bright sky, drawn with the chosen transparency, frost and edge light. */
@Composable fun GlassPreviewArt(opacity:Float,frost:Float,edge:Float,solid:Boolean,modifier:Modifier=Modifier) {
    Box(modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF3A7BD5),Color(0xFF7F5AF0),Color(0xFFF59E66)),Offset.Zero,Offset(900f,500f))),
        contentAlignment=Alignment.Center) {
        // Shapes behind the glass, so its see-through and frost are visible.
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0xFFFFD36B),size.minDimension*.2f,Offset(size.width*.17f,size.height*.28f))
            drawCircle(Color.White.copy(alpha=.75f),size.minDimension*.16f,Offset(size.width*.66f,size.height*.62f))
            drawCircle(Color.White.copy(alpha=.6f),size.minDimension*.12f,Offset(size.width*.75f,size.height*.5f))
        }
        val fill=if(solid)Color(0xFF1C1C1E).copy(alpha=.92f) else Color.White.copy(alpha=(.10f+.45f*frost)*(1.15f-opacity*.9f))
        Column(Modifier.fillMaxWidth(.72f).height(92.dp).clip(RoundedCornerShape(22.dp)).background(fill)
            .border(1.2.dp,Brush.linearGradient(listOf(Color.White.copy(alpha=.15f+.75f*edge),Color.White.copy(alpha=.05f+.2f*edge))),RoundedCornerShape(22.dp))
            .padding(14.dp),verticalArrangement=Arrangement.Center) {
            Text("26°",color=Color.White,fontSize=30.sp,fontWeight=FontWeight.Light)
            Text("晴時多雲",color=Color.White.copy(alpha=.9f),fontSize=14.sp)
        }
    }
}

/** A ball that springs from side to side with the chosen speed and bounce; plays three times. */
@Composable fun MotionPreviewArt(speed:Float,bounce:Float,reduce:Boolean,modifier:Modifier=Modifier) {
    val x=remember{Animatable(0f)}
    var replay by remember{mutableIntStateOf(0)}
    LaunchedEffect(speed,bounce,reduce,replay){
        if(reduce){x.snapTo(1f);return@LaunchedEffect}
        val spec=spring<Float>(dampingRatio=1f-.65f*bounce.coerceIn(0f,1f),stiffness=120f+700f*speed.coerceIn(0f,1f))
        repeat(3){x.animateTo(1f,spec);kotlinx.coroutines.delay(500);x.animateTo(0f,spec);kotlinx.coroutines.delay(500)}
        x.animateTo(1f,spec)
    }
    val accent=MaterialTheme.colorScheme.primary
    Box(modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(18.dp)).background(accent.copy(alpha=.10f))
        .clickable(onClickLabel="重播"){replay++}.padding(horizontal=18.dp),contentAlignment=Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(accent.copy(alpha=.18f)))
        Box(Modifier.fillMaxWidth().layout{m,c->
            val ball=44.dp.roundToPx();val p=m.measure(androidx.compose.ui.unit.Constraints.fixed(ball,ball))
            layout(c.maxWidth,ball){p.place(((c.maxWidth-ball)*x.value).roundToInt(),0)}
        }.clip(CircleShape).background(accent))
    }
}
