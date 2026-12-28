package io.atmos.weather.ui

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.hypot

internal class RainLayout(val world:RainCollisionWorld) {
    var origin=Offset.Zero;var density=1f;var collisionBottom=Float.POSITIVE_INFINITY
    val frame=mutableLongStateOf(0L)
    val particles=WeatherSurfacePhysics()
    val glyphs=HashMap<Int,Pair<LayoutCoordinates,CollisionContour>>()
    fun refreshGlyph(id:Int,coords:LayoutCoordinates,shape:CollisionContour) {
        if(glyphs[id]?.first!==coords||glyphs[id]?.second!==shape)glyphs[id]=coords to shape
        if(!coords.isAttached)return
        val at=(coords.positionInWindow()-origin)/density
        world.surface(id,at.x+shape.offsetX,at.y+shape.offsetY,at.x+shape.offsetX+shape.width,at.y+shape.offsetY+shape.height,0f)
        world.surfaces[id]?.let{it.contour=shape;it.active=!coords.boundsInWindow().isEmpty;it.clipBottom=collisionBottom}
    }
    fun refreshAll(){cards.forEach{(id,p)->refresh(id,p.first,p.second)};glyphs.forEach{(id,p)->refreshGlyph(id,p.first,p.second)}}
    val cards=HashMap<Int,Pair<LayoutCoordinates,Float>>()
    fun refresh(id:Int,coords:LayoutCoordinates,radius:Float) {
        if(cards[id]?.first!==coords||cards[id]?.second!=radius)cards[id]=coords to radius
        if(!coords.isAttached)return
        val at=(coords.positionInWindow()-origin)/density
        world.surface(id,at.x,at.y,at.x+coords.size.width/density,at.y+coords.size.height/density,radius)
        world.surfaces[id]?.let{it.active=!coords.boundsInWindow().isEmpty;it.clipBottom=collisionBottom}
    }
}
internal val LocalRainLayout=staticCompositionLocalOf<RainLayout?> {null}
private val surfaceIds=AtomicInteger(1)

/** Registers the actual laid-out card, including scroll/translation, with the rain world. */
@Composable fun Modifier.weatherCollisionSurface(radius:Dp=24.dp):Modifier {
    val layout=LocalRainLayout.current ?: return this
    val id=remember {surfaceIds.getAndIncrement()}
    val radiusDp=radius.value
    DisposableEffect(layout,id) {onDispose {layout.cards.remove(id);layout.world.remove(id);layout.particles.remove(id)}}
    // On a page that travels it is told so for every frame; the rain rests meanwhile and looks for itself afterwards.
    return onGloballyPositioned {if(!DecorFrames.atRest||id !in layout.cards)layout.refresh(id,it,radiusDp)}
}

/** One foreground Canvas for all visible cards. Its particles never intercept input.
 * Simulation/rendering follows display-vsync; fixed 240 Hz physics makes speed FPS-independent.
 */
@Composable internal fun RainCollisionScene(intensity:Float,windKmh:Float,modifier:Modifier=Modifier,
    style:WeatherPhysicsStyle=WeatherPhysicsStyle(rain=intensity),strongWind:Boolean=false,lightningEvent:Int=0,
    lightBackdrop:Boolean=false,active:Boolean=true,content:@Composable BoxScope.()->Unit) {
    val layout=remember {RainLayout(RainCollisionWorld())}
    val world=layout.world
    val particles=layout.particles
    world.speedScale=style.speed;world.radiusScale=style.radius;world.gusts=strongWind
    val density=LocalDensity.current.density
    val reduce=rememberAppleReduceMotion()
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var started by remember(lifecycle) {mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))}
    val frame=layout.frame
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver {_,_->started=lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)}
        lifecycle.addObserver(observer);onDispose {lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(lightningEvent,style.thunder,reduce,active){
        if(active&&lightningEvent>0&&style.thunder&&!reduce)particles.strike(world.surfaces.values,world.width,world.height,lightningEvent)
    }
    val film=AppIntro.playing.value
    // Falling rain, splashes and gusts are drawn at the panel's top rate (120 Hz and above).
    HighRateMotion(active&&started&&!reduce&&!film&&(style.active||strongWind))
    LaunchedEffect(style,windKmh,strongWind,started,reduce,active,film) {
        if(!active||!started || reduce || film) {world.clearAir();particles.clearAir();frame.longValue++;return@LaunchedEffect}
        var last=decorFrame()
        while(style.active||strongWind||world.hasMotion||particles.hasMotion)awaitDecorFrame(last,DecorFrames.PARTICLES).let {now ->
            val dt=((now-last)/1_000_000_000.0).toFloat();last=now
            layout.refreshAll()
            world.step(dt,style.rain,windKmh*3.2f)
            particles.step(dt,style,windKmh,strongWind,world.width,world.height,world.surfaces.values)
            frame.longValue++
        }
    }
    CompositionLocalProvider(LocalRainLayout provides layout) {
        Box(modifier.onGloballyPositioned {coords ->
            layout.origin=coords.positionInWindow();layout.density=density
            world.width=coords.size.width/density;world.height=coords.size.height/density
            layout.refreshAll()
        }) {
            content()
            // Own render layer: a particle frame re-records only this canvas, never the cards beneath.
            val neck=remember {Path()}
            Canvas(Modifier.matchParentSize().zIndex(10f).graphicsLayer()) {
                frame.longValue // Draw-phase dependency only; card text does not recompose every frame.
                // Water reflects neutral sky light rather than being dyed by the interface theme.
                val water=if(lightBackdrop)Color(0xFF587782) else Color(0xFFD6EAF4)
                world.air.forEach {drop ->
                    val p=Offset(drop.x*density,drop.y*density)
                    if(drop.drip) {
                        // A falling drop: round at the front, drawn a little long by its speed (motion blur).
                        val r=drop.radius*density
                        val speed=hypot(drop.vx,drop.vy).coerceAtLeast(1f)
                        val streak=(speed/900f).coerceIn(0f,1.2f)
                        drawWaterBead(p,r,r*(1.05f+streak),water,lightBackdrop,angle=Math.toDegrees(kotlin.math.atan2(-drop.vx.toDouble(),drop.vy.toDouble())).toFloat())
                    } else {
                        val speed=hypot(drop.vx,drop.vy).coerceAtLeast(1f)
                        val length=(style.trail+drop.vy*.006f)*density
                        val tail=Offset(drop.vx/speed*length,drop.vy/speed*length)
                        drawLine((if(lightBackdrop)Color(0xFF68858C) else Color(0xFFD4EAF1)).copy(alpha=if(style.rain<.2f).30f else .48f),p-tail,p,(drop.radius*.7f).coerceAtLeast(.55f)*density,StrokeCap.Round)
                    }
                }
                world.sparks.forEach {spark ->
                    val p=Offset(spark.x*density,spark.y*density)
                    drawLine((if(lightBackdrop)water else Color.White).copy(alpha=(spark.life/.6f).coerceIn(0f,.65f)),
                        p-Offset(spark.vx*.012f,spark.vy*.012f)*density,p,.9f*density,StrokeCap.Round)
                }
                drawWeatherSurfaceEffects(particles,world,density,windKmh,lightBackdrop)
                world.surfaces.values.forEach {surface ->
                    if(!surface.active)return@forEach
                    if(surface.wet>.005f&&surface.contour==null) {
                        drawLine(water.copy(alpha=surface.wet*.23f),
                            Offset((surface.left+surface.r)*density,surface.top*density),
                            Offset((surface.right-surface.r)*density,surface.top*density),1.1f*density,StrokeCap.Round)
                    }
                    // The wet track: a faint film that dries from the edges.
                    surface.trail.forEach {t ->
                        val life=(t[3]/1.6f).coerceIn(0f,1f)
                        val y=(surface.top+t[1])*density
                        if(y>surface.clipBottom*density)return@forEach
                        drawCircle(water.copy(alpha=.10f*life),t[2]*density*(.6f+.4f*life),Offset((surface.left+t[0])*density,y))
                    }
                    surface.beads.forEach {bead ->
                        val point=world.beadPoint(surface,bead)
                        if(point.y>surface.clipBottom)return@forEach
                        val r=world.radius(bead)*density
                        val stretch=(bead.neckAge/.25f).coerceIn(0f,1f)
                        // A moving bead is drawn longer along its path, a resting one squats; both wobble a little.
                        val motion=(bead.speed/180f).coerceIn(0f,1f)
                        val wob=kotlin.math.sin(bead.wobble)*.06f*(1f-stretch)
                        val center=Offset(point.x*density,point.y*density+stretch*r*1.4f)
                        if(stretch>0f) {
                            neck.reset();neck.apply {
                                moveTo(center.x-r*.65f,point.y*density)
                                cubicTo(center.x-r*.15f,center.y-r,center.x-r,center.y,center.x,center.y+r)
                                cubicTo(center.x+r,center.y,center.x+r*.15f,center.y-r,center.x+r*.65f,point.y*density);close()
                            }
                            drawPath(neck,water.copy(alpha=.16f))
                        }
                        drawWaterBead(center,r*(1f+wob),r*(1.6f+stretch*.5f+motion*.45f-wob)*.5f,water,lightBackdrop)
                    }
                }
            }
        }
    }
}

/** Glyph registrations stay in the same viewport as ordinary weather cards. */
@Composable internal fun Modifier.weatherGlyphCollisionSurfaces(contours:List<CollisionContour>):Modifier {
    val layout=LocalRainLayout.current?:return this
    val ids=remember(contours){contours.map{surfaceIds.getAndIncrement()}}
    DisposableEffect(layout,ids){onDispose{ids.forEach{layout.glyphs.remove(it);layout.world.remove(it);layout.particles.remove(it)}}}
    return onGloballyPositioned{coords->contours.forEachIndexed{i,shape->layout.refreshGlyph(ids[i],coords,shape)}}
}

/** Constrain contact to the visible forecast; the sky remains full window behind Dock. */
@Composable internal fun Modifier.weatherCollisionViewport():Modifier {
 val layout=LocalRainLayout.current?:return this
 return onGloballyPositioned {coords->layout.collisionBottom=(coords.positionInWindow().y-layout.origin.y+coords.size.height)/layout.density}
}

/**
 * One water bead on glass: almost clear in the middle, a darker rim where the light bends away,
 * a bright caustic opposite the light (a drop is a small lens), and a sharp highlight. [rx] × [ry]
 * are its half-axes; [angle] turns a falling drop along its path.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaterBead(c:Offset,rx:Float,ry:Float,water:Color,light:Boolean,angle:Float=0f) {
    if(rx<=.2f||ry<=.2f)return
    rotate(angle,c) {
        val tl=Offset(c.x-rx,c.y-ry);val sz=Size(rx*2,ry*2)
        drawOval(Brush.radialGradient(listOf(water.copy(alpha=.05f),water.copy(alpha=.10f),(if(light)Color(0xFF20343C) else Color(0xFF0E1A22)).copy(alpha=.30f)),
            c+Offset(-rx*.18f,-ry*.22f),maxOf(rx,ry)*1.15f),tl,sz)
        drawOval((if(light)Color(0xFF2E4650) else Color(0xFF09131A)).copy(alpha=.30f),tl,sz,style=Stroke((rx*.16f).coerceIn(.5f,2.2f)))
        // Caustic: light focused through the drop lands low and to the far side.
        drawOval(Color.White.copy(alpha=.30f),Offset(c.x-rx*.42f,c.y+ry*.28f),Size(rx*.84f,ry*.46f))
        drawArc(Color.White.copy(alpha=.55f),200f,90f,false,Offset(c.x-rx*.78f,c.y-ry*.80f),Size(rx*1.56f,ry*1.55f),style=Stroke((rx*.12f).coerceIn(.45f,1.6f),cap=StrokeCap.Round))
        drawCircle(Color.White.copy(alpha=.92f),(minOf(rx,ry)*.22f).coerceAtLeast(.5f),Offset(c.x-rx*.34f,c.y-ry*.40f))
    }
}
