package io.atmos.weather.melt

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.ui.appleFace
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.haptics.LocalHapticEngine
import io.atmos.weather.ui.ThinnOpticalMaterial
import io.atmos.weather.ui.languageFamily
import io.atmos.weather.ui.trd
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import io.atmos.weather.ui.AppText as Text

internal val meltInk @Composable get() = MaterialTheme.colorScheme.onSurface
internal val meltSoft @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
internal val meltDark @Composable get() = MaterialTheme.colorScheme.background.red < .5f

/** Colours that mean the same on every page: how warm, how wet, how strong. */
internal object MeltTone {
    private val hot = listOf(-2f to Color(0xFF665CFF), 7f to Color(0xFF2E9EFF), 14f to Color(0xFF29C9A4), 20f to Color(0xFFB9CF3A), 25f to Color(0xFFFFA824), 32f to Color(0xFFFF5233))
    fun heat(t: Float): Color { var i = 0; while (i < hot.size - 2 && hot[i + 1].first < t) i++; val (a, c) = hot[i]; val (b, d) = hot[i + 1]; return androidx.compose.ui.graphics.lerp(c, d, ((t - a) / (b - a)).coerceIn(0f, 1f)) }
    fun rain(dbz: Float) = when { dbz < 12 -> Color(0xFF7AA7C9); dbz < 23 -> Color(0xFF2F8CFF); dbz < 33 -> Color(0xFF1FC2D6); dbz < 42 -> Color(0xFFF5C93C); else -> Color(0xFFFF5A3C) }
    val blue = Color(0xFF1F7BE0); val green = Color(0xFF23A96F); val red = Color(0xFFE5404F); val orange = Color(0xFFFF7A2F); val amber = Color(0xFFF0A020); val violet = Color(0xFF5856D6); val teal = Color(0xFF18A3A0)
}

/**
 * The time of one page. It runs in shares of the strip, 0…1; [time] says which moment that is. A finger holds it, a
 * push lets it run on, a tap sends it, play moves it by itself; all of it is one spring, so it can be caught any time.
 */
@Stable internal class Bar(start: Float, /** Shares of the strip in a second while it plays. */ val speed: Float, val once: Boolean = false, /** Where a finger feels a click. */ val clicks: Int = 24, /** The moment of a share. */ val time: (Float) -> Double) {
    var at by mutableDoubleStateOf(start.toDouble()); private set
    var playing by mutableStateOf(false); private var goal = start; private var v = 0f; private var wait = 0f; var held = false; private set
    val now get() = at.toFloat(); val moving get() = playing || held || abs(goal - at.toFloat()) > .0004f || abs(v) > .0008f
    fun jump(u: Float) { goal = u; at = u.toDouble(); v = 0f; wait = 0f }
    /** When a finger or the play button last chose the moment; for a while the strip keeps it, after that it is at now again. */ private var asked = Long.MIN_VALUE
    val chosen get() = playing || held || asked != Long.MIN_VALUE && System.nanoTime() - asked < KEPT
    /** Takes over from the strip that was here before, whose hours have moved on. */ fun after(o: Bar?): Bar { if (o != null && o !== this) asked = o.asked; return this }
    /** The present has moved on: whoever did not choose a moment goes with it. */ fun rest(u: Float) { if (!chosen) goal = u.coerceIn(0f, 1f) }
    fun go(u: Float) { asked = System.nanoTime(); playing = false; goal = u.coerceIn(0f, 1f) }
    fun hold(u: Float) { asked = System.nanoTime(); held = true; playing = false; goal = u.coerceIn(0f, 1f) }
    fun let(speed: Float) { held = false; goal = (goal + speed * .16f).coerceIn(0f, 1f) }
    fun play() { asked = System.nanoTime(); if (!playing && goal > .985f && !(once && at < .985)) { goal = 0f; if (once) { at = 0.0; v = 0f } }; wait = 0f; playing = !playing }
    /** Once a frame. True while it moves. */
    fun step(dt: Float): Boolean { if (!moving) return false
        if (playing) { if (goal < 1f) goal = min(1f, goal + speed * dt) else if (once) playing = false else { wait += dt; if (wait > .9f) { wait = 0f; goal = 0f } } }
        // Followed closely under the finger, softly on its own way; the strip turns back in one sweep.
        val w = if (held) 46f else if (playing && abs(goal - now) < .06f) 30f else 11f; val x = now - goal; val e = exp(-w * dt); val a = v + w * x; val y = (x + a * dt) * e; v = (v - w * a * dt) * e; at = (goal + y).toDouble().coerceIn(-.02, 1.02); if (!playing && !held && abs(y) < .0004f && abs(v) < .0008f) { at = goal.toDouble(); v = 0f }
        return true }
    companion object { /** Ten minutes. */ const val KEPT = 600_000_000_000L }
}

/** The moment that was chosen on this strip; null when nobody chose one, and it is simply now. */
internal fun Bar?.kept(): Double? = this?.takeIf { it.chosen }?.let { it.time(it.now) }

/** Thirty-three heights that flow into the next ones instead of being swapped. */
@Stable internal class Curve { val now = FloatArray(33); private val goal = FloatArray(33); private var rest = false; var turn by mutableStateOf(0); private set; private var born = false
    fun to(v: FloatArray) { v.copyInto(goal); if (!born) { v.copyInto(now); born = true }; rest = false; turn++ }
    fun step(dt: Float) { if (rest) return; val k = 1f - exp(-dt * 8f); var far = 0f; for (i in now.indices) { val d = goal[i] - now[i]; now[i] += d * k; far = max(far, abs(d)) }; if (far < .0008f) { goal.copyInto(now); rest = true }; turn++ }
    fun read(u: Float): Float { val x = u.coerceIn(0f, 1f) * 32; val i = min(31, x.toInt()); return now[i] + (now[i + 1] - now[i]) * (x - i) } }

/** Draws [c] as one smooth line with its colour under it. */
internal fun DrawScope.curve(c: Curve, path: Path, fill: Path, foot: Float, tone: (Float) -> Color) { c.turn; val w = size.width; val h = size.height; val base = h - foot; val top = 6.dp.toPx(); fun x(i: Int) = i / 32f * w
    fun y(i: Int) = base - 3.dp.toPx() - c.now[i.coerceIn(0, 32)].coerceIn(0f, 1f) * (base - top - 6.dp.toPx())
    path.rewind(); path.moveTo(0f, y(0)); for (i in 0 until 32) { val d = w / 32 / 3; path.cubicTo(x(i) + d, y(i) + (y(i + 1) - y(i - 1)) / 6, x(i + 1) - d, y(i + 1) - (y(i + 2) - y(i)) / 6, x(i + 1), y(i + 1)) }
    val b = Brush.horizontalGradient(List(17) { (it / 16f) to tone(c.now[it * 2]) }.map { it.second }); fill.rewind(); fill.addPath(path); fill.lineTo(w, base); fill.lineTo(0f, base); fill.close(); drawPath(fill, b, alpha = .16f); drawPath(path, b, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }

/** The time strip every page has: a picture of the whole time, a line where it is now with the moment on it, and the ends under it. */
@Composable internal fun MeltBar(bar: Bar, label: (Float) -> String, ends: List<Pair<Float, String>>, modifier: Modifier = Modifier, tag: String = "", draw: DrawScope.() -> Unit) {
    val haptics = LocalHapticEngine.current; val ink = meltInk; val soft = meltSoft; val paper = MaterialTheme.colorScheme.background; val measure = rememberTextMeasurer(24); val style = rollStyle(14.sp, FontWeight.SemiBold); val small = rollStyle(14.sp, FontWeight.Normal); val say by rememberUpdatedState(label); val b by rememberUpdatedState(bar); val words = remember(bar) { derivedStateOf { trd(say(b.now)) } }
    // One click for every hour (or ten minutes) that passes under the finger.
    LaunchedEffect(bar) { var last = -1; snapshotFlow { (bar.now * bar.clicks + .001f).toInt() }.collect { n -> if (last >= 0 && n != last && bar.held) haptics?.play(if (n % 6 == 0) HapticEngine.Event.SELECT else HapticEngine.Event.DRAG); last = n } }
    Column(modifier.fillMaxWidth().testTag("melt-bar-$tag")) {
        Box(Modifier.fillMaxWidth().height(76.dp).semantics { contentDescription = trd("時間"); stateDescription = words.value; progressBarRangeInfo = ProgressBarRangeInfo(bar.now, 0f..1f); setProgress { bar.go(it); true } }
            .pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); d.consume(); val s = VelocityTracker(); s.addPosition(d.uptimeMillis, d.position); b.hold(d.position.x / size.width); haptics?.play(HapticEngine.Event.TAP); val up = horizontalDrag(d.id) { s.addPosition(it.uptimeMillis, it.position); it.consume(); b.hold(it.position.x / size.width) }; b.let(if (up) (s.calculateVelocity().x / size.width).coerceIn(-6f, 6f) else 0f); haptics?.play(HapticEngine.Event.RELEASE) } }
            .drawBehind { translate(0f, 26.dp.toPx(), Size(size.width, size.height - 26.dp.toPx())) { draw() }
                val x = (b.now * size.width).coerceIn(0f, size.width); val t = measure.measure(words.value, style, maxLines = 1); val pw = t.size.width + 18.dp.toPx(); val ph = 24.dp.toPx(); val px = (x - pw / 2).coerceIn(0f, max(0f, size.width - pw)); drawLine(ink, Offset(x, ph), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round); drawRoundRect(ink, Offset(px, 0f), Size(pw, ph), CornerRadius(ph / 2)); drawText(t, paper, Offset(px + 9.dp.toPx(), (ph - t.size.height) / 2)) })
        Box(Modifier.fillMaxWidth().height(22.dp).drawBehind { var free = -1f; ends.forEachIndexed { i, (u, s) -> val t = measure.measure(trd(s), small, maxLines = 1); val x = (u * size.width - t.size.width / 2f).coerceIn(0f, max(0f, size.width - t.size.width)); if (x > free || i == ends.lastIndex) { if (i == ends.lastIndex && x < free) return@forEachIndexed; drawText(t, soft, Offset(x, 3.dp.toPx())); free = x + t.size.width + 10.dp.toPx() } } })
    }
}
private inline fun DrawScope.translate(x: Float, y: Float, s: Size, block: DrawScope.() -> Unit) { drawContext.transform.translate(x, y); val was = drawContext.size; drawContext.size = s; try { block() } finally { drawContext.size = was; drawContext.transform.translate(-x, -y) } }

@Composable internal fun rollStyle(size: TextUnit, weight: FontWeight): TextStyle = LocalTextStyle.current.merge(TextStyle(fontSize = size, fontWeight = weight, fontFamily = languageFamily(null), fontFeatureSettings = "tnum", lineHeight = size * 1.2f))

/**
 * Words and numbers that roll: what changed leaves upward and the new comes from below, what stayed stands still. All of
 * it is drawn, nothing is composed again but the size. [text] may read anything that changes.
 */
@Composable internal fun Roll(size: TextUnit, weight: FontWeight, color: Color, modifier: Modifier = Modifier, widest: Dp = 330.dp, text: () -> String) {
    val measure = rememberTextMeasurer(16); val base = rollStyle(size, weight); val now by rememberUpdatedState(text); val words by remember { derivedStateOf { trd(now()) } }; val still = io.atmos.weather.ui.rememberAppleReduceMotion()
    val p = remember { Animatable(1f) }; val shown = remember { arrayOf("", "") }; if (shown[1] != words) { shown[0] = if (p.value > .45f || shown[1].isEmpty()) shown[1] else shown[0]; shown[1] = words }; LaunchedEffect(words) { if (shown[0].isEmpty() || still) p.snapTo(1f) else { p.snapTo(0f); p.animateTo(1f, spring(.86f, 620f)) } }
    // A word that is too long for its place becomes smaller instead of being cut.
    Layout(modifier.semantics { contentDescription = words }.drawBehind { val fit = Fit.of(measure, words, base, this.size.width.toInt() + 1); val old = shown[0].takeIf { it.isNotEmpty() && p.value < 1f }?.let { Fit.of(measure, it, base, widest.roundToPx()) }; val k = p.value.coerceIn(0f, 1f); val lift = fit.size.height * .55f
        if (old == null) { drawText(fit, color); return@drawBehind }; val plain = words.all { it.code < 0x250 || it.code in 0x3000..0x9FFF } && shown[0].all { it.code < 0x250 || it.code in 0x3000..0x9FFF }
        if (!plain) { drawText(old, color, Offset(0f, -lift * k), 1f - k); drawText(fit, color, Offset(0f, lift * (1 - k)), k); return@drawBehind }
        val a = shown[0]; val b = words; fun piece(t: TextLayoutResult, i: Int, y: Float, alpha: Float) { if (alpha <= .01f) return; val r = t.getBoundingBox(i); drawContext.canvas.save(); drawContext.canvas.clipRect(r.left - 1f, y - lift, r.right + 1f, t.size.height + y + lift); drawText(t, color, Offset(0f, y), alpha.coerceIn(0f, 1f)); drawContext.canvas.restore() }
        val end = b.length - a.length; for (i in b.indices) { val j = i - end; val same = a.getOrNull(j) == b[i]; if (same) { val dx = old.getBoundingBox(j).left - fit.getBoundingBox(i).left; drawContext.transform.translate(dx * (1 - k), 0f); piece(fit, i, 0f, 1f); drawContext.transform.translate(-dx * (1 - k), 0f) } else piece(fit, i, lift * (1 - k), k) }
        for (j in a.indices) if (b.getOrNull(j + end) != a[j]) piece(old, j, -lift * k, 1 - k) }) { _, c -> val t = Fit.of(measure, words, base, min(c.maxWidth, widest.roundToPx())); layout(t.size.width, t.size.height) {} }
}
private object Fit { fun of(m: TextMeasurer, s: String, style: TextStyle, wide: Int): TextLayoutResult { val t = m.measure(s, style, maxLines = 1, softWrap = false); if (t.size.width <= wide || wide <= 0) return t; val k = (wide / t.size.width.toFloat()).coerceIn(.55f, 1f); return m.measure(s, style.copy(fontSize = style.fontSize * k, lineHeight = style.lineHeight * k), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, constraints = Constraints(maxWidth = wide)) } }

/** Which card a jump from elsewhere wants to land on. */
internal val LocalMeltControl = staticCompositionLocalOf<MeltControl?> { null }

/** Whose turn it is to be made: a page that comes up has its first card in the next picture of the display, the second in the one after. */
@Stable internal class MeltTurn(all: Boolean) { var shown by mutableIntStateOf(if (all) Int.MAX_VALUE else 0); private var next = 0; fun take() = next++ }
internal val LocalMeltTurn = androidx.compose.runtime.staticCompositionLocalOf<MeltTurn?> { null }

/** A card of the strip: the surface of the app's other pages, with light along its upper rim. Reached by its [id] it comes into view and lights up once. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun MeltCard(id: String, modifier: Modifier = Modifier, tint: Color? = null, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val turn = LocalMeltTurn.current; if (turn != null) { val mine = remember(turn) { turn.take() }; val here by remember(turn) { derivedStateOf { turn.shown > mine } }; if (!here) { Spacer(Modifier); return } }
    val dark = meltDark; val ink = meltInk; val control = LocalMeltControl.current; val into = remember { BringIntoViewRequester() }; val glow = remember { Animatable(0f) }; val shape = RoundedCornerShape(26.dp); val accent = MaterialTheme.colorScheme.primary
    LaunchedEffect(control?.wanted) { val w = control?.wanted ?: return@LaunchedEffect; if (w.card == id) { kotlinx.coroutines.delay(if (w.far) 420 else 60); into.bringIntoView(); control.wanted = null; glow.animateTo(1f, tween(260)); glow.animateTo(0f, tween(900)) } }
    Column(modifier.fillMaxWidth().bringIntoViewRequester(into).testTag("melt-$id").clip(shape).background(ThinnOpticalMaterial.surface).drawBehind { if (tint != null) drawRect(Brush.radialGradient(listOf(tint.copy(alpha = if (dark) .24f else .15f), Color.Transparent), Offset(size.width * .94f, -size.height * .04f), size.width * .8f)); val g = glow.value; if (g > 0f) drawRect(accent.copy(alpha = .16f * g)) }
        .border(.75.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .18f else .8f), ink.copy(alpha = if (dark) .05f else .06f))), shape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(pad), content = content)
}
@Composable internal fun CardTitle(text: String, trailing: String? = null, action: (() -> Unit)? = null) { Row(Modifier.fillMaxWidth().then(if (action != null) Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = action) else Modifier).padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(text, Modifier.weight(1f), color = meltInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold); if (trailing != null) Text(trailing, color = meltSoft, fontSize = 14.sp, maxLines = 1); if (action != null) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = meltSoft) } }

/** One line that opens something: its picture, what it is, what it says now. */
@Composable internal fun MeltRow(icon: ImageVector, tint: Color, title: String, detail: String? = null, value: String? = null, valueTint: Color? = null, onClick: (() -> Unit)? = null, last: Boolean = false, below: (@Composable ColumnScope.() -> Unit)? = null) { val line = meltInk.copy(alpha = .08f)
    Column(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick) else Modifier).drawBehind { if (!last) drawLine(line, Offset(46.dp.toPx(), size.height), Offset(size.width, size.height), .75.dp.toPx()) }.padding(vertical = 10.dp)) { Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.CenterVertically) { io.atmos.weather.ui.IOSIconTile(icon, tint, 34.dp); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(title, color = meltInk, fontSize = 16.sp, fontWeight = FontWeight.Medium); if (detail != null) Text(detail, color = meltSoft, fontSize = 14.sp, lineHeight = 19.sp) }
        if (value != null) Text(value, Modifier.padding(start = 10.dp).widthIn(max = 170.dp), color = valueTint ?: meltInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.End); if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = meltSoft) }; below?.invoke(this) } }

/** A small square with one number; [on] while the strip shows its curve. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable internal fun MeltTile(label: String, value: String, caption: String?, modifier: Modifier = Modifier, on: Boolean = false, tint: Color = MaterialTheme.colorScheme.primary, icon: ImageVector? = null, onLong: (() -> Unit)? = null, onClick: (() -> Unit)? = null) { val ink = meltInk; val dark = meltDark; val k = androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, spring(.8f, 420f), label = "tile"); val haptics = LocalHapticEngine.current
    Column(modifier.clip(RoundedCornerShape(18.dp)).drawBehind { drawRect(Brush.verticalGradient(listOf(ink.copy(alpha = if (dark) .085f else .05f), ink.copy(alpha = if (dark) .04f else .022f)))); if (k.value > 0f) { drawRect(tint.copy(alpha = .16f * k.value)); drawRoundRect(tint.copy(alpha = k.value), style = Stroke(2.dp.toPx()), cornerRadius = CornerRadius(18.dp.toPx())) } }.then(if (onClick != null || onLong != null) Modifier.combinedClickable(onLongClick = onLong?.let { f -> { haptics?.play(HapticEngine.Event.OPEN); f() } }, onClick = onClick ?: {}) else Modifier).padding(horizontal = 12.dp, vertical = 11.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = tint); Spacer(Modifier.width(5.dp)) }; Text(label, color = meltSoft, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Roll(21.sp, FontWeight.Bold, ink, Modifier.padding(top = 2.dp)) { value }; if (!caption.isNullOrEmpty()) Text(caption, color = meltSoft, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) } }

/** Lays its children in as many equal columns as fit, each row as high as its highest. */
@Composable internal fun TileGrid(least: Dp = 104.dp, gap: Dp = 8.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Layout(content, modifier.fillMaxWidth()) { m, c -> val g = gap.roundToPx(); val w = c.maxWidth; val n = ((w + g) / (least.roundToPx() + g)).coerceIn(1, max(1, m.size)); val one = (w - g * (n - 1)) / n; val heights = IntArray((m.size + n - 1) / n); m.forEachIndexed { i, q -> heights[i / n] = max(heights[i / n], q.minIntrinsicHeight(one).coerceAtLeast(0)) }
    val p = m.mapIndexed { i, q -> q.measure(Constraints(one, one, heights[i / n], Constraints.Infinity)) }; p.forEachIndexed { i, q -> heights[i / n] = max(heights[i / n], q.height) }; val tops = IntArray(heights.size); for (i in 1 until tops.size) tops[i] = tops[i - 1] + heights[i - 1] + g; layout(w, if (heights.isEmpty()) 0 else tops.last() + heights.last()) { p.forEachIndexed { i, q -> q.placeRelative(i % n * (one + g), tops[i / n]) } } }

/** The cards under a picture: one column, two where there is room, each card into the shorter one. */
@Composable internal fun MeltColumns(modifier: Modifier = Modifier, gap: Dp = 12.dp, content: @Composable () -> Unit) = Layout(content, modifier.fillMaxWidth()) { m, c -> val g = gap.roundToPx(); val two = c.maxWidth >= 640.dp.roundToPx() && m.size > 1; val w = if (two) (c.maxWidth - g) / 2 else c.maxWidth; val p = m.map { it.measure(Constraints.fixedWidth(w)) }; val h = IntArray(2); val at = p.map { q -> if (q.height == 0) return@map 0 to h[0]; val k = if (two && h[1] < h[0]) 1 else 0; val y = h[k]; h[k] += q.height + g; k * (w + g) to y }; layout(c.maxWidth, max(0, max(h[0], h[1]) - g)) { p.forEachIndexed { i, q -> q.placeRelative(at[i].first, at[i].second) } } }

/** A small round button on the picture. */
@Composable internal fun MeltKnob(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 44.dp, tint: Color = MaterialTheme.colorScheme.primary, solid: Boolean = false, onClick: () -> Unit) { val dark = meltDark; io.atmos.weather.widgets.game.Pressable(onClick, modifier.size(size), label = trd(label)) { Box(Modifier.size(size).appleFace(if (solid) tint else io.atmos.weather.ui.AppleFace.plain(MaterialTheme.colorScheme.surface, meltInk), solid, dark), Alignment.Center) { Icon(icon, null, Modifier.size(size * .5f), tint = io.atmos.weather.ui.inkWithFace(if (solid) (if (tint.red * .3f + tint.green * .59f + tint.blue * .11f > .6f) Color(0xFF10201C) else Color.White) else meltInk)) } } }

/** A word to press that stands on a card. */
@Composable internal fun MeltPill(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier, on: Boolean = false, tint: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) { val ink = meltInk; val k = androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0f, spring(.8f, 420f), label = "pill"); io.atmos.weather.widgets.game.Pressable(onClick, modifier) { Row(Modifier.appleFace(if (on) tint else io.atmos.weather.ui.AppleFace.plain(MaterialTheme.colorScheme.surface, ink), on, meltDark).heightIn(min = 40.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { val c = androidx.compose.ui.graphics.lerp(ink, if (tint.red * .3f + tint.green * .59f + tint.blue * .11f > .6f) Color(0xFF10201C) else Color.White, k.value); if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = c); Spacer(Modifier.width(7.dp)) }; Text(text, color = c, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1) } } }

/** A switch with its name; what it does stands under it. */
@Composable internal fun MeltSwitch(title: String, detail: String?, on: Boolean, icon: ImageVector? = null, tint: Color = MaterialTheme.colorScheme.primary, last: Boolean = false, change: (Boolean) -> Unit) { val line = meltInk.copy(alpha = .08f); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Switch) { change(it) }.drawBehind { if (!last) drawLine(line, Offset(if (icon != null) 46.dp.toPx() else 0f, size.height), Offset(size.width, size.height), .75.dp.toPx()) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) { if (icon != null) { io.atmos.weather.ui.IOSIconTile(icon, tint, 34.dp); Spacer(Modifier.width(12.dp)) }; Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, color = meltInk, fontSize = 16.sp, fontWeight = FontWeight.Medium); if (detail != null) Text(detail, color = meltSoft, fontSize = 14.sp, lineHeight = 19.sp) }; io.atmos.weather.ui.GlassSwitch(on, change, Modifier.clearAndSetSemantics {}) } }
