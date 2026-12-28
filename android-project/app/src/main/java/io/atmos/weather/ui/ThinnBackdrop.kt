package io.atmos.weather.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.liquidRefraction
import com.kyant.backdrop.highlight.Highlight
import kotlin.math.atan2

/**
 * The scene behind a group of glass pieces. [ThinnBackdropCapture] records it once per frame;
 * every [thinnBackdrop] reads that recording through the Backdrop liquid-glass engine
 * (com.kyant.backdrop, Apache 2.0), which bends it at the rim like a thick lens, brightens its
 * colours and lights the edge.
 */
@Stable
class ThinnBackdrop internal constructor(internal val layer:GraphicsLayer):Backdrop {
    internal var origin by mutableStateOf(Offset.Zero)
    internal var coordinates:LayoutCoordinates?=null
    internal var pixels=IntSize.Zero
    internal var ready=false
    internal var active=true
    internal var failed=false
    /**
     * The scene is one flat colour (a themed page's background). Blurring a flat colour gives the
     * same flat colour, so glass over it skips the blur entirely and keeps only its tint.
     */
    internal var plain by mutableStateOf(false)
    /** The page this scene belongs to, and travels with; null for the scenes of the home screen. */
    internal var page:PageAnchor?=null

    override val isCoordinatesDependent:Boolean=true

    /** Where [glass] lies on this scene; null when the two are not in one window. */
    internal fun under(glass:LayoutCoordinates):Offset? {
        val scene=coordinates?.takeIf{it.isAttached&&glass.isAttached&&it.findRootCoordinates()===glass.findRootCoordinates()}?:return null
        return try {scene.localPositionOf(glass,Offset.Zero)} catch(_:Exception) {null}
    }
    internal fun DrawScope.show(offset:Offset) {if(active&&ready&&!failed)translate(-offset.x,-offset.y) {drawLayer(layer)}}

    override fun DrawScope.drawBackdrop(density:Density,coordinates:LayoutCoordinates?,layerBlock:(GraphicsLayerScope.()->Unit)?) {
        val glass=coordinates?.takeIf{it.isAttached}?:return
        val scene=this@ThinnBackdrop.coordinates?.takeIf{it.isAttached}?:return
        show(under(glass)?:(glass.positionInWindow()-scene.positionInWindow()))
    }
}

/**
 * Where a page rests, however it is travelling just now (一鏡到底, see [FluidMotion]).
 *
 * The layer that carries the page moves and grows, and with every frame of the display everything on
 * the page is told that it has moved. Glass took that literally: each card and button read the home
 * page's living sky again, blurred it and bent it, for every frame, so the page was painted anew the
 * whole way instead of being one finished picture, and no phone does that 120 times a second. Measured
 * on the page itself nothing on it moves, and it is painted once.
 */
@Stable internal class PageAnchor {
    /** The page as what lies on it sees it, inside the layer that travels. */
    var page:LayoutCoordinates?=null
    /** The place where it rests, which never moves. */
    var rest:LayoutCoordinates?=null
    private fun on(thing:LayoutCoordinates):Offset? {
        val p=page?.takeIf{it.isAttached&&thing.isAttached&&it.findRootCoordinates()===thing.findRootCoordinates()}?:return null
        return try {p.localPositionOf(thing,Offset.Zero)} catch(_:Exception) {null}
    }
    /** Where [thing] lies in the window once the page has landed; null when it is not on this page. */
    fun inWindow(thing:LayoutCoordinates):Offset? {val r=rest?.takeIf{it.isAttached}?:return null;return on(thing)?.plus(r.positionInWindow())}
    fun inRoot(thing:LayoutCoordinates):Offset? {val r=rest?.takeIf{it.isAttached}?:return null;return on(thing)?.plus(r.positionInRoot())}
}
internal val LocalPageAnchor=staticCompositionLocalOf<PageAnchor?> {null}

/** The same scene for glass that lies on a page: drawn anew when the glass moves on its page, not when the page moves. */
private data class SceneOnPage(val scene:ThinnBackdrop,val page:PageAnchor):Backdrop {
    override val isCoordinatesDependent:Boolean get()=true
    /** The page's own scene travels along with the glass; any other stays where it is while the page lands over it. */
    private fun place(glass:LayoutCoordinates):Offset? = if(scene.page===page)scene.under(glass) else page.inWindow(glass)
    override fun placeOf(coordinates:LayoutCoordinates):Any? = place(coordinates)
    override fun DrawScope.drawBackdrop(density:Density,coordinates:LayoutCoordinates?,layerBlock:(GraphicsLayerScope.()->Unit)?) {
        val under=scene.coordinates?.takeIf{it.isAttached}?:return
        val place=coordinates?.takeIf{it.isAttached&&scene.page!==page}?.let(page::inWindow)
        with(scene) {if(place!=null)show(place-under.positionInWindow()) else drawBackdrop(density,coordinates,layerBlock)}
    }
}
private fun ThinnBackdrop.onPage(page:PageAnchor?):Backdrop = if(page==null)this else SceneOnPage(this,page)

val LocalThinnBackdrop=staticCompositionLocalOf<ThinnBackdrop?> {null}
// Structural protection survives deferred RenderNode recording.
private val LocalBackdropAncestors=staticCompositionLocalOf<Set<ThinnBackdrop>> {emptySet()}

@Composable fun rememberThinnBackdrop():ThinnBackdrop {
    val layer=rememberGraphicsLayer()
    val page=LocalPageAnchor.current
    val source=remember(layer,page) {ThinnBackdrop(layer).also{it.page=page}}
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {com.kyant.backdrop.SharedRuntimeShaders.prewarm()}
    }
    DisposableEffect(source) {
        source.active=true
        onDispose {source.active=false;source.ready=false;source.pixels=IntSize.Zero;source.coordinates=null}
    }
    return source
}

/** Descendants can sample independent scenes, but never their own capture. */
@Composable fun ThinnBackdropCapture(source:ThinnBackdrop,modifier:Modifier=Modifier,
    enabled:Boolean=true,plain:Boolean=false,content:@Composable BoxScope.()->Unit) {
    SideEffect {source.plain=plain}
    val ancestors=LocalBackdropAncestors.current
    val capture=enabled&&!LiquidGlassKit.softwareRenderedDevice
    val protectedAncestors=remember(ancestors,source,capture){if(capture)ancestors+source else ancestors}
    CompositionLocalProvider(LocalBackdropAncestors provides protectedAncestors) {
        Box(if(capture)modifier.thinnBackdropSource(source) else modifier,content=content)
    }
}

@Composable
private fun Modifier.thinnBackdropSource(source:ThinnBackdrop):Modifier {
    val view=LocalView.current.rootView
    val context=LocalContext.current
    return onGloballyPositioned {
        val xy=IntArray(2);view.getLocationOnScreen(xy)
        source.origin=it.positionInWindow()+Offset(xy[0].toFloat(),xy[1].toFloat())
        source.coordinates=it
    }.drawWithContent {
        val pixels=IntSize(size.width.toInt(),size.height.toInt())
        var recorded=false
        if(source.active && !source.failed && BackdropSampling.canCapture(pixels.width,pixels.height)) {
            try {
                source.layer.record(size=pixels) {this@drawWithContent.drawContent()}
                source.pixels=pixels;source.ready=true;recorded=true
            } catch(error:RuntimeException) {
                source.failed=true;source.ready=false
                io.atmos.weather.CrashDiagnostics.graphicsFailure(context,"backdrop-capture",error)
            }
        } else source.ready=false
        // Show the page by replaying the display list just recorded, instead of drawing the
        // whole page a second time. This halves the cost of every frame on glass screens.
        if(recorded)drawLayer(source.layer) else drawContent()
    }
}

/** True when [thinnBackdrop] here would really paint the scene behind (not a no-op). */
@Composable fun thinnBackdropAvailable(reduceTransparency:Boolean):Boolean {
    val source=LocalThinnBackdrop.current
    return !reduceTransparency && source!=null && source !in LocalBackdropAncestors.current && !LiquidGlassKit.softwareRenderedDevice &&
        GlassQuality.current()!=GlassQuality.Level.LIGHT
}

/** iOS-style tint over glass: see-through where real glass is drawn, solid where it is not. */
@Composable fun glassTint(color:Color,reduceTransparency:Boolean,clear:Float):Color =
    if(thinnBackdropAvailable(reduceTransparency))color.copy(alpha=minOf(color.alpha,clear)) else color

/**
 * Real liquid glass under whatever this modifier wraps: the scene behind, lightly blurred and made
 * more vivid, bent toward the centre along the rim (Android 13+), with a rim highlight facing the
 * sun or moon. [refract] = false keeps the lens shallower for large, scrolling surfaces.
 */
@Composable
fun Modifier.thinnBackdrop(reduceTransparency:Boolean,cornerRadius:Dp=999.dp,focusX:Float=.5f,frostScale:Float=1f,refract:Boolean=true,materialDark:Boolean?=null,
    liquid:Boolean=true):Modifier {
    val source=LocalThinnBackdrop.current
    // Emulators render in software (SwiftShader): re-recording a sampled layer for every glass
    // piece on every frame exhausts its GPU buffers and takes the virtual device down. They get
    // the same translucent material without sampling; real phones keep the full backdrop.
    if(reduceTransparency || source==null || source.plain || source in LocalBackdropAncestors.current || LiquidGlassKit.softwareRenderedDevice) return this
    // Phones that cannot keep up get tinted glass without sampling (see GlassQuality).
    val quality=GlassQuality.current()
    if(quality==GlassQuality.Level.LIGHT) return this
    val appearance=io.atmos.weather.presentation.home.LocalAppearance.current
    val frost=appearance.glassFrost.takeIf{it.isFinite()}?.coerceIn(0f,1f)?:.5f
    val edge=appearance.edgeLight.takeIf{it.isFinite()}?.coerceIn(0f,1f)?:.5f
    val scale=frostScale.takeIf{it.isFinite()}?.coerceIn(.1f,2f)?:1f
    val light=GlassLight.current(follow=true)
    val shape=remember(cornerRadius) {RoundedCornerShape(cornerRadius)}
    val shapeOf=remember(shape) {{shape}}
    val dark=materialDark?:liquidDark()
    val effects=remember(frost,scale,refract,materialDark,quality,dark,liquid) {
        // Liquid Glass material (github.com/zakisheriff/Liquid-Glass): saturate 1.9 / 1.6,
        // brightness 1.04 / .96 and a light blur (6 / 8 px at the default frost), then the
        // Snell's-law squircle bevel bends the scene inward at the rim.
        // Frosted only (liquid = false): a deeper blur, gentle colour, no bending and no rim.
        val blurDp=LiquidMaterial.blurDp(dark)*(.5f+frost)*scale*(if(liquid)1f else 2.6f)
        val block:com.kyant.backdrop.BackdropEffectScope.()->Unit={
            colorControls(brightness=LiquidMaterial.brightness(dark),saturation=if(liquid)LiquidMaterial.saturation(dark) else 1.15f)
            blur(blurDp.dp.toPx())
            val minor=size.minDimension
            // BALANCED: only small controls bend light; large cards keep blur and colour.
            val bends=quality==GlassQuality.Level.FULL||minor<120.dp.toPx()
            if(liquid&&minor>4f&&bends) {
                val shape=LiquidShape.surface(size.width/density,size.height/density)
                liquidRefraction(lens=false,bezel=shape.bezel.dp.toPx(),thickness=shape.thickness.dp.toPx(),
                    strength=if(refract)1f else .6f)
            }
            if(materialDark!=null&&Build.VERSION.SDK_INT>=31) renderEffect?.let{renderEffect=GlassToneEffect.apply(it,materialDark)}
        }
        block
    }
    val highlight=remember {
        // The rim is the library's baked specular hairline, drawn by [liquidRim] below.
        val f:()->Highlight?={null}
        f
    }
    // RenderEffects are ignored on software canvases (bitmap snapshots); keep the material's
    // brightness bounds there with a colour filter so labels stay readable over any scene.
    val onDrawBackdrop=remember(materialDark) {
        val f:DrawScope.(DrawScope.()->Unit)->Unit={draw->
            val canvas=drawContext.canvas
            if(materialDark!=null&&!canvas.nativeCanvas.isHardwareAccelerated) {
                canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero,size),
                    androidx.compose.ui.graphics.Paint().apply{colorFilter=GlassToneEffect.softwareColorFilter(materialDark)})
                draw();canvas.restore()
            } else draw()
        }
        f
    }
    val glass=drawBackdrop(backdrop=source.onPage(LocalPageAnchor.current),shape=shapeOf,effects=effects,highlight=highlight,shadow=null,onDrawBackdrop=onDrawBackdrop)
    return if(liquid) glass.liquidRim(cornerRadius,light,dark,strength=.55f+.9f*edge) else glass
}

/** A glass card or control: the glass, then a tint that stays light enough to see through. */
@Composable
fun Modifier.thinnGlass(reduceTransparency:Boolean,cornerRadius:Dp,tint:Color,clear:Float=.42f,
    refract:Boolean=true,frostScale:Float=1f,liquid:Boolean=true):Modifier {
    if(!liquid) {
        // Frosted cards: the still frost below, never a live blur (see [FrostSky]).
        val sky=LocalFrostSky.current
        val frost=sky!=null&&!reduceTransparency
        val shape=RoundedCornerShape(cornerRadius)
        return (if(frost)stillFrost(sky!!) else this)
            .background(if(frost)tint.copy(alpha=minOf(tint.alpha,clear)) else tint,shape)
    }
    return thinnBackdrop(reduceTransparency,cornerRadius,frostScale=frostScale,refract=refract,liquid=liquid)
        .background(glassTint(tint,reduceTransparency,clear),RoundedCornerShape(cornerRadius))
}

/**
 * The sky behind the weather page's frosted cards, as the colours of its gradient from the top of
 * the window to the bottom.
 *
 * A frosted card blurs so deeply that what shows through is the sky's colour at that height, with
 * the rain, clouds and skyline melted away. Blurring the live scene for every card on every frame
 * did exactly that at a high price: with the rain moving, ten cards meant ten full-card blurs per
 * frame, which saturated the GPU and made the page stutter. Painting the sky's colour at the card's
 * height looks the same and costs one gradient fill, so scrolling stays smooth on every phone.
 */
@Immutable class FrostSky(val colors:List<Color>,val dark:Boolean) {
    override fun equals(other:Any?)=other is FrostSky&&other.colors==colors&&other.dark==dark
    override fun hashCode()=colors.hashCode()*31+dark.hashCode()
}
val LocalFrostSky=staticCompositionLocalOf<FrostSky?> {null}

private class FrostSlice {
    val top=mutableFloatStateOf(0f)
    val height=mutableFloatStateOf(1f)
}

/** Frost lifts the colour a little, like light scattered in ground glass. */
internal fun frostedSkyColor(color:Color,dark:Boolean):Color =
    if(dark)androidx.compose.ui.graphics.lerp(color,Color.White,.05f) else androidx.compose.ui.graphics.lerp(color,Color.White,.16f)

@Composable private fun Modifier.stillFrost(sky:FrostSky):Modifier {
    val slice=remember {FrostSlice()}
    val colors=remember(sky) {sky.colors.map {frostedSkyColor(it,sky.dark)}.ifEmpty {listOf(Color.Transparent,Color.Transparent)}
        .let {if(it.size==1)listOf(it[0],it[0]) else it}}
    val page=LocalPageAnchor.current
    // Only the drawing reads the position, so scrolling moves the gradient without recomposing.
    return onGloballyPositioned {
        val root=it.findRootCoordinates()
        slice.top.floatValue=(page?.inRoot(it)?:it.positionInRoot()).y
        slice.height.floatValue=root.size.height.toFloat().coerceAtLeast(1f)
    }.drawBehind {
        val top=slice.top.floatValue
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(colors,startY=-top,endY=slice.height.floatValue-top))
    }
}
