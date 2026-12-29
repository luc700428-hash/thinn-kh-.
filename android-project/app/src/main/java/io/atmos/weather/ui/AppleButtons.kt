package io.atmos.weather.ui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The one look of everything in the app that can be pressed: a smooth white capsule with a hairline and a
 * soft shadow under it, or, for the main action, a coloured one that is lit along its edge and throws its own
 * colour on the page. Buttons, round buttons, choices, segments and steppers are all painted here, so
 * they look the same on every page and change in one place.
 */
internal object AppleFace {
    /** The face of an ordinary button on a surface of colour [base] with letters of colour [ink]: white, or by night a step lighter than what it lies on. */
    fun plain(base: Color, ink: Color): Color = if (bright(ink)) lerp(base.copy(alpha = 1f), Color.White, .13f) else Color.White
    /** The raised piece of a segmented control. */
    fun chosen(dark: Boolean): Color = if (dark) Color.White.copy(alpha = .22f) else Color.White
    fun light(c: Color) = c.red * .299f + c.green * .587f + c.blue * .114f
    fun bright(c: Color) = light(c) > .62f
    /** What takes something away is a quiet red, never a loud one. */
    fun dangerFace(plain: Color): Color = lerp(plain.copy(alpha = 1f), Color(0xFFFF453A), if (light(plain) > .5f) .11f else .20f)
    fun dangerInk(dark: Boolean): Color = if (dark) Color(0xFFFF8A7A) else Color(0xFFC4320A)
    /** A colour of its own, not a shade of the page. */
    fun vivid(c: Color) = c.alpha > .5f && maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue) > .2f
    /** Letters on a coloured button. */
    fun inkOn(fill: Color): Color = if (light(fill) > .72f) Color(0xFF10201C) else Color.White
}

/** Paints faces; keeps its brushes for the blur, so a button that moves costs no new objects. */
internal class AppleFacePainter {
    private val contact = Paint(Paint.ANTI_ALIAS_FLAG); private val soft = Paint(Paint.ANTI_ALIAS_FLAG); private var blurred = 0f; private val path = Path()
    private fun blur(u: Float) { if (blurred == u) return; blurred = u; contact.maskFilter = BlurMaskFilter(1.4f * u, BlurMaskFilter.Blur.NORMAL); soft.maskFilter = BlurMaskFilter(8f * u, BlurMaskFilter.Blur.NORMAL) }

    /** [shown]: how much of it is there. [press]: 0…1, pressed it lies closer to the page. */
    fun DrawScope.face(r: Rect, corner: Float, fill: Color, tinted: Boolean, dark: Boolean, shown: Float = 1f, press: Float = 0f, shadow: Boolean = true) {
        if (shown < .01f || r.width <= 0f || r.height <= 0f) return
        val c = corner.coerceAtMost(r.minDimension / 2); val small = (r.minDimension / (46f * density)).coerceIn(.45f, 1.15f); val u = density * small; val round = CornerRadius(c)
        if (shadow) {
            blur(u); val up = 1f - .55f * press
            val under = if (tinted) fill.copy(alpha = (if (dark) .34f else .42f) * fill.alpha * shown * up) else Color.Black.copy(alpha = (if (dark) .34f else .13f) * shown * up)
            soft.color = under.toArgb(); contact.color = Color.Black.copy(alpha = (if (dark) .34f else .10f) * shown).toArgb()
            fun lay() = drawIntoCanvas { val n = it.nativeCanvas; val y = 5f * u * up; val inset = 1.5f * u; n.drawRoundRect(r.left + inset, r.top + y, r.right - inset, r.bottom + y - inset, c, c, soft); n.drawRoundRect(r.left, r.top + .8f * u, r.right, r.bottom + .8f * u, c, c, contact) }
            // A face one can see through shows no shadow through itself.
            if (fill.alpha > .97f && shown > .97f) lay() else { path.rewind(); path.addRoundRect(RoundRect(r, round)); clipPath(path, ClipOp.Difference) { lay() } }
        }
        drawRoundRect(fill.copy(alpha = fill.alpha * shown), r.topLeft, r.size, round)
        val line = (.75f * density).coerceAtLeast(1f)
        fun rim(top: Color, foot: Color, wide: Float, off: Float) = drawRoundRect(Brush.verticalGradient(listOf(top, foot), r.top, r.bottom), Offset(r.left + off, r.top + off), Size(r.width - 2 * off, r.height - 2 * off), CornerRadius((c - off).coerceAtLeast(0f)), style = Stroke(wide))
        if (tinted) {
            drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = .15f * shown), .55f to Color.Transparent, 1f to Color.Black.copy(alpha = .05f * shown), startY = r.top, endY = r.bottom), r.topLeft, r.size, round)
            // A light edge that runs down the inside, and a thin ring of its own darker colour round it.
            rim(Color.White.copy(alpha = .52f * shown), Color.White.copy(alpha = .18f * shown), 1.5f * density * small, .75f * density * small)
            val ring = lerp(fill, Color.Black, .30f).copy(alpha = .38f * shown * fill.alpha); rim(ring, ring, line * .8f, -line * .2f)
        } else if (dark) rim(Color.White.copy(alpha = .24f * shown), Color.White.copy(alpha = .07f * shown), line, line / 2)
        else {
            drawRoundRect(Brush.verticalGradient(0f to Color.Transparent, .5f to Color.Transparent, 1f to Color.Black.copy(alpha = .025f * shown), startY = r.top, endY = r.bottom), r.topLeft, r.size, round)
            rim(Color.Black.copy(alpha = .07f * shown), Color.Black.copy(alpha = .15f * shown), line, line / 2)
        }
        if (press > .01f) drawRoundRect(Color.Black.copy(alpha = (if (tinted) .10f else if (dark) 0f else .05f) * press * shown), r.topLeft, r.size, round)
    }
}

/** Tells a button's face from the outside, so the tests can measure how far apart the buttons of a page lie. */
internal object FaceMark : androidx.compose.ui.node.ModifierNodeElement<FaceMark.Node>() {
    class Node : Modifier.Node()
    override fun create() = Node(); override fun update(node: Node) = Unit; override fun hashCode() = 170; override fun equals(other: Any?) = other === this
}

/** Stands in the place of `clip(shape).background(colour)`: paints the face with its shadow, then keeps what lies on it inside. */
@Composable internal fun Modifier.appleFace(fill: Color, tinted: Boolean = false, dark: Boolean = nightHere(), corner: Dp = 9999.dp, press: () -> Float = { 0f }, shadow: Boolean = true): Modifier {
    val painter = remember { AppleFacePainter() }
    // Chosen, the colour grows from the middle of the plain face; let go, it shrinks back there, from wherever it was.
    val worn = remember { arrayOf<Color?>(null, null) }; worn[if (tinted) 1 else 0] = fill
    val grown = remember { Animatable(if (tinted) 1f else 0f) }; val still = rememberAppleReduceMotion()
    LaunchedEffect(tinted) { val to = if (tinted) 1f else 0f; if (grown.targetValue != to || grown.value != to) { if (still) grown.snapTo(to) else grown.animateTo(to, ButtonMotion.glide()) } }
    return then(FaceMark).drawBehind { with(painter) {
        val g = grown.value; val whole = Rect(Offset.Zero, size); val c = corner.toPx(); val resting = !grown.isRunning && g == (if (tinted) 1f else 0f)
        if (resting || worn[0] == null || worn[1] == null) face(whole, c, fill, tinted, dark, press = press(), shadow = shadow)
        else {
            face(whole, c, worn[0]!!, false, dark, press = press(), shadow = shadow)
            val s = .86f + .14f * g; val inner = Rect(size.width * (1f - s) / 2f, size.height * (1f - s) / 2f, size.width * (1f + s) / 2f, size.height * (1f + s) / 2f)
            face(inner, c * s, worn[1]!!, true, dark, shown = (g * 1.6f).coerceIn(0f, 1f), press = press(), shadow = shadow)
        }
    } }.clip(RoundedCornerShape(corner))
}
/** Whether what lies around is dark: a card of the weather's colours may be so by day. */
@Composable internal fun nightHere(): Boolean = LocalWeatherCardPalette.current?.let { AppleFace.bright(it.ink) } ?: (MaterialTheme.colorScheme.background.red < .5f)
/** An ordinary button's face where it lies: on the page, on a card, on a card of the weather's colours. */
@Composable internal fun plainFace(): Color { val card = LocalWeatherCardPalette.current; val p = MaterialTheme.colorScheme; return AppleFace.plain(card?.fill ?: p.surface, card?.ink ?: p.onSurface) }

/** One half of a stepper: a small grey disc that gives way under the finger. */
@Composable private fun StepDisc(icon: ImageVector, label: String, enabled: Boolean, ink: Color, go: () -> Unit) {
    var down by remember { mutableStateOf(false) }; val k by animateFloatAsState(if (down) 1f else 0f, if (down) ButtonMotion.apple(.16f) else ButtonMotion.strike(), label = "step"); val haptics = LocalHapticEngine.current
    val step by rememberUpdatedState { haptics?.play(HapticEngine.Event.SELECT); go() }; val can by rememberUpdatedState(enabled); val scope = rememberCoroutineScope()
    Box(Modifier.size(48.dp).clip(CircleShape).pointerInput(Unit) {
        detectTapGestures(onPress = {
            if (!can) return@detectTapGestures
            down = true; var went = false
            // Held, it goes on by itself: after a pause, then quicker and quicker, until the finger lifts or there is no more.
            val held = scope.launch { var wait = ButtonMotion.HOLD_FIRST; delay(wait); while (can) { went = true; step(); wait = ButtonMotion.holdNext(wait); delay(wait) } }
            val up = try { tryAwaitRelease() } finally { held.cancel(); down = false }
            if (up && !went && can) step()
        })
    }.semantics { contentDescription = trd(label); role = Role.Button; if (enabled) onClick(trd(label)) { step(); true } else disabled() }, Alignment.Center) {
        Box(Modifier.graphicsLayer { val s = 1f + .10f * k; scaleX = s; scaleY = s; alpha = if (enabled) 1f else .35f }.size(38.dp).drawBehind { drawCircle(ink.copy(alpha = .07f + .07f * k.coerceIn(0f, 1f))) }, Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = ink) }
    }
}

/** Less, what it is now, more: in one capsule. The number comes from the side it went to. [order]: grows with what is shown. */
@Composable internal fun AppleStepper(text: String, order: Long, onLess: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier, less: String = "減少", more: String = "增加", canLess: Boolean = true, canMore: Boolean = true, lessIcon: ImageVector = Icons.Rounded.Remove, moreIcon: ImageVector = Icons.Rounded.Add) {
    val ink = LocalWeatherCardPalette.current?.ink ?: MaterialTheme.colorScheme.onSurface; val still = rememberAppleReduceMotion()
    Row(modifier.appleFace(plainFace()).padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
        StepDisc(lessIcon, less, canLess, ink, onLess)
        if (text.length <= 12 && text.any(Char::isDigit)) Box(Modifier.weight(1f, fill = true), Alignment.Center) { RollingText(text, order, ink, 17.sp) }
        else AnimatedContent(order to text, Modifier.weight(1f, fill = true), transitionSpec = {
            val way = if (targetState.first >= initialState.first) 1 else -1
            if (still) fadeIn() togetherWith fadeOut() else ((slideInVertically(spring(.72f, 420f)) { way * it / 2 } + fadeIn(spring(1f, 700f)) + scaleIn(spring(.72f, 420f), .86f)) togetherWith (slideOutVertically(spring(.9f, 520f)) { -way * it / 2 } + fadeOut(spring(1f, 900f)))).using(SizeTransform(clip = false))
        }, contentAlignment = Alignment.Center, label = "stepper") { (_, t) -> AppText(t, Modifier.fillMaxWidth(), color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        StepDisc(moreIcon, more, canMore, ink, onMore)
    }
}

/** Nearer and further on a map: one capsule instead of two loose buttons. */
@Composable internal fun AppleZoom(onNearer: () -> Unit, onFurther: () -> Unit, modifier: Modifier = Modifier, wide: Dp = 48.dp, fill: Color = plainFace(), ink: Color = LocalWeatherCardPalette.current?.ink ?: MaterialTheme.colorScheme.onSurface, dark: Boolean = AppleFace.bright(ink), nearer: String = "放大", further: String = "縮小") {
    Column(modifier.width(wide).appleFace(fill, dark = dark), horizontalAlignment = Alignment.CenterHorizontally) {
        StepDisc(Icons.Rounded.Add, nearer, true, ink, onNearer)
        Spacer(Modifier.width(wide - 20.dp).height(.75.dp).drawBehind { drawRect(ink.copy(alpha = .14f)) })
        StepDisc(Icons.Rounded.Remove, further, true, ink, onFurther)
    }
}
