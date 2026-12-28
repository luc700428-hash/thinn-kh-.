package io.atmos.weather.ui
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import io.atmos.weather.ui.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * One design for every map page (降雨雷達, 衛星雲圖): a full-bleed map under a floating glass bar,
 * round buttons that are all the same size, pill rows that are all the same height, a timeline
 * card at the bottom and a layers sheet. Both viewers are built only from these pieces, so they
 * look and move the same.
 */
object MapChrome {
    val Blue = Color(0xFF2F7CF6)
    val Sky = Color(0xFF7CC4FF)
    val Gold = Color(0xFFFFD479)
    val Glass = Color(0xB3141A22)
    val Card = Color(0xE6121820)
    val Back = Color(0xFF05080D)
    val ButtonSize: Dp = 46.dp
    val PillHeight: Dp = 44.dp
    val TileHeight: Dp = 92.dp
}

/** Haze at the top and bottom so the floating controls always read over the map. */
@Composable fun BoxScope.MapHaze() {
    Box(Modifier.fillMaxWidth().height(170.dp).align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color(0xCC05080D), Color.Transparent))))
    Box(Modifier.fillMaxWidth().height(230.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE605080D)))))
}

@Composable fun MapRoundButton(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, enabled: Boolean = true, fill: Color = MapChrome.Glass) {
    val bg by animateColorAsState(if (active) MapChrome.Blue else fill, tween(220), label = "round")
    Box(Modifier.size(MapChrome.ButtonSize).clip(CircleShape).background(bg)
        .border(.6.dp, Color.White.copy(alpha = .18f), CircleShape)
        .clickable(enabled = enabled, onClickLabel = trd(label), onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, trd(label), tint = Color.White.copy(alpha = if (enabled) 1f else .4f), modifier = Modifier.size(21.dp))
    }
}

/** The floating title bar: back · title over the animated time · one action. */
@Composable fun MapTopBar(title: String, subtitle: String, highlight: Boolean, onBack: () -> Unit, action: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        MapRoundButton(androidx.compose.material.icons.Icons.Rounded.ArrowBackIosNew, "返回", onBack)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            AnimatedContent(subtitle, transitionSpec = {
                (fadeIn(tween(180)) + slideInVertically { it / 3 }) togetherWith (fadeOut(tween(120)) + slideOutVertically { -it / 3 })
            }, label = "subtitle") { s ->
                Text(s, color = if (highlight) MapChrome.Gold else Color.White.copy(alpha = .78f), fontSize = 14.sp, maxLines = 1)
            }
        }
        action()
    }
}

/** A row of equal pills (same height everywhere), the chosen one filled; the fill slides by colour. */
@Composable fun MapPills(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    LiquidSegments(options, selected, onSelect, modifier.fillMaxWidth().height(MapChrome.PillHeight))
}

/** Where the parts of a switch lie when a long word gets more room than a short one: all measures are parts of its width. */
internal class SegmentRoom(needs: FloatArray) {
    private val n = needs.size; private val share = needs.sum().let { all -> FloatArray(n) { (needs[it] / all).coerceAtLeast(.001f) } }
    private val from = FloatArray(n).also { f -> for (i in 1 until n) f[i] = f[i - 1] + share[i - 1] }
    private fun between(p: Float, of: (Int) -> Float): Float { val i = p.toInt().coerceIn(0, n - 1); val j = (i + 1).coerceAtMost(n - 1); return of(i) + (of(j) - of(i)) * (p - i) }
    /** Between two parts the drop has a width between theirs. */
    fun wide(p: Float) = between(p) { share[it] }
    fun middle(p: Float) = between(p) { from[it] + share[it] / 2 }
    fun under(x: Float): Int { for (i in n - 1 downTo 1) if (x >= from[i]) return i; return 0 }
    /** The place of the drop, in parts, for a finger at [x]. */
    fun at(x: Float): Float { for (i in 0 until n - 1) { val a = middle(i.toFloat()); val b = middle(i + 1f); if (x < b) return (i + (x - a) / (b - a)).coerceIn(0f, n - 1f) }; return n - 1f }
}

/**
 * A segmented switch that moves like the Dock: tap a segment, or press the glass and drag it
 * across. While held the lens lifts, clears and catches the light under the finger; it follows
 * the finger almost one to one, stretches along its motion and springs onto the nearest segment
 * when let go. Every map page and the earthquake page use this one control.
 */
@Composable fun LiquidSegments(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
                               fill: Color = MapChrome.Blue, track: Color = MapChrome.Glass, ink: Color = Color.White, inkOn: Color = Color.White,
                               darkGlass: Boolean = true, /** How much room each word needs; null: all the same. */ needs: FloatArray? = null) {
    val n = options.size.coerceAtLeast(1)
    val room = remember(n, needs?.toList()) { SegmentRoom(needs?.takeIf { it.size == n } ?: FloatArray(n) { 1f }) }
    val head = remember { androidx.compose.animation.core.Animatable(selected.toFloat()) }
    val tail = remember { androidx.compose.animation.core.Animatable(selected.toFloat()) }
    val energy = remember { androidx.compose.animation.core.Animatable(0f) }
    var held by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf<Offset?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val current by androidx.compose.runtime.rememberUpdatedState(selected)
    val pick by androidx.compose.runtime.rememberUpdatedState(onSelect)
    val light = GlassLight.current(false)
    fun settle(to: Int) {
        scope.launch { head.animateTo(to.toFloat(), spring(.72f, 420f)) }
        scope.launch { tail.animateTo(to.toFloat(), spring(.86f, 240f)) }
    }
    LaunchedEffect(selected) { if (!held) settle(selected) }
    val shown by remember { derivedStateOf { head.value.roundToInt().coerceIn(0, n - 1) } }
    Box(modifier.clip(RoundedCornerShape(99.dp)).background(track).border(.6.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(99.dp))
        .pointerInput(room) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                held = true; finger = down.position
                scope.launch { energy.animateTo(1f, spring(.6f, 520f)) }
                var moved = false
                while (true) {
                    val event = awaitPointerEvent()
                    val c = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) break
                    if (!moved && kotlin.math.abs(c.position.x - down.position.x) > viewConfiguration.touchSlop) moved = true
                    if (moved) {
                        c.consume()
                        finger = c.position
                        val at = room.at(c.position.x / size.width)
                        scope.launch { head.animateTo(at, spring(LiquidGlassKit.FOLLOW_DAMPING, LiquidGlassKit.FOLLOW_STIFFNESS)) }
                        scope.launch { tail.animateTo(at, spring(.9f, 260f)) }
                    }
                }
                val target = if (moved) head.value.roundToInt().coerceIn(0, n - 1) else room.under(down.position.x / size.width)
                held = false; finger = null
                scope.launch { energy.animateTo(0f, spring(.7f, 300f)) }
                settle(target)
                if (target != current) pick(target)
            }
        }
        ) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val slot = size.width * room.wide(head.value)
            val e = energy.value
            val st = LiquidGlassKit.stretch(head.value - tail.value)
            val pad = 3.dp.toPx()
            val w = (slot - pad * 2) * (1f + st + .10f * e)
            val h = (size.height - pad * 2) * (1f - st * .3f + .08f * e)
            val cx = size.width * room.middle(head.value); val cy = size.height / 2f
            val rect = androidx.compose.ui.geometry.Rect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2)
            val path = LiquidGlassKit.capsule(rect)
            // At rest a solid coloured pill; held, it clears into glass so the labels show through.
            drawPath(path, fill.copy(alpha = 1f - .62f * e.coerceIn(0f, 1f)))
            liquidGlassEdge(path, light, e, darkGlass, finger, rect)
        }
        Row(Modifier.matchParentSize()) {
            options.forEachIndexed { i, label ->
                val on = i == shown
                Box(Modifier.weight(room.wide(i.toFloat())).fillMaxHeight().semantics(mergeDescendants = true) {
                    this.selected = i == selected; this.role = androidx.compose.ui.semantics.Role.Tab
                    onClick(trd(label)) { if (i != current) { settle(i); pick(i) }; true }
                }.graphicsLayer {
                    // Labels under the lifted lens grow a touch, like the Dock icons.
                    val near = (1f - kotlin.math.abs(head.value - i)).coerceIn(0f, 1f)
                    val z = 1f + (LiquidGlassKit.MAGNIFY - 1f + .04f) * energy.value * near
                    scaleX = z; scaleY = z
                }, contentAlignment = Alignment.Center) {
                    val c by androidx.compose.animation.animateColorAsState(if (on && energy.value < .5f) inkOn else ink, tween(180), label = "segment-ink")
                    Text(label, color = c, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else null, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** An equal-size chip for the timeline card (現在／明天… or 前一張／最新…). */
@Composable fun MapChip(label: String, on: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) MapChrome.Blue else Color.White.copy(alpha = .08f), tween(220), label = "chip")
    Box(modifier.height(38.dp).clip(RoundedCornerShape(99.dp)).background(bg).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else .4f), fontSize = 14.sp, maxLines = 1)
    }
}

/** The bottom card: play, the timeline, then a row of chips. */
@Composable fun MapTimelineCard(playing: Boolean, canPlay: Boolean, onPlay: () -> Unit, timeline: @Composable (Modifier) -> Unit, chips: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    // Tablets and unfolded foldables: the controls keep a phone-like width instead of stretching.
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MapChrome.Card)
        .border(.6.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(24.dp)).padding(horizontal = 10.dp, vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MapRoundButton(if (playing) androidx.compose.material.icons.Icons.Rounded.Pause else androidx.compose.material.icons.Icons.Rounded.PlayArrow,
                if (playing) "暫停動畫" else "播放動畫", onPlay, active = playing, enabled = canPlay, fill = MapChrome.Blue)
            Spacer(Modifier.width(8.dp))
            timeline(Modifier.weight(1f).height(44.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), content = chips)
    }
}

/**
 * The time bar: observations (blue) then forecast (gold), the "now" mark between them and a thumb
 * that follows the finger. [value] may be fractional (the radar glides between frames).
 */
@Composable fun MapTimeline(value: Float, total: Int, observed: Int, onSeek: (Float) -> Unit, modifier: Modifier, snap: Boolean = true, enabled: Boolean = true) {
    if (total <= 0) { Box(modifier); return }
    val shown by animateFloatAsState(value, if (snap) spring(.9f, 600f) else spring(1f, 10_000f), label = "thumb")
    fun at(x: Float, w: Int): Float { val v = (x / w).coerceIn(0f, 1f) * (total - 1); return if (snap) v.roundToInt().toFloat() else v }
    // The gesture handlers live as long as the bar; they must call the CURRENT onSeek, not the one
    // from when the bar first appeared (that one saw an older state of the page).
    val seek by androidx.compose.runtime.rememberUpdatedState(onSeek)
    Canvas(modifier.pointerInput(total, enabled) {
        if (enabled) detectTapGestures { seek(at(it.x, size.width)) }
    }.pointerInput(total, enabled) {
        if (enabled) detectHorizontalDragGestures(onDragStart = { seek(at(it.x, size.width)) }) { change, _ -> change.consume(); seek(at(change.position.x, size.width)) }
    }) {
        val mid = size.height / 2; val h = 6.dp.toPx()
        fun x(i: Float) = if (total <= 1) 0f else i / (total - 1) * size.width
        val nowX = x((observed - 1).coerceAtLeast(0).toFloat())
        drawRoundRect(Color.White.copy(alpha = .16f), Offset(0f, mid - h / 2), androidx.compose.ui.geometry.Size(size.width, h), CornerRadius(h))
        drawRoundRect(MapChrome.Sky.copy(alpha = .75f), Offset(0f, mid - h / 2), androidx.compose.ui.geometry.Size(nowX, h), CornerRadius(h))
        if (total > observed) drawRoundRect(MapChrome.Gold.copy(alpha = .35f), Offset(nowX, mid - h / 2), androidx.compose.ui.geometry.Size(size.width - nowX, h), CornerRadius(h))
        if (total > observed) {
            var i = observed + 3
            while (i < total) { val tx = x(i.toFloat()); drawLine(Color.White.copy(alpha = .35f), Offset(tx, mid - h), Offset(tx, mid + h), 1.dp.toPx()); i += 4 }
            drawLine(Color.White, Offset(nowX, mid - h * 1.6f), Offset(nowX, mid + h * 1.6f), 2.dp.toPx(), StrokeCap.Round)
        }
        val tx = x(shown)
        drawCircle(Color.Black.copy(alpha = .35f), 11.dp.toPx(), Offset(tx, mid + 1.dp.toPx()))
        drawCircle(Color.White, 10.dp.toPx(), Offset(tx, mid))
        drawCircle(if (value >= observed) Color(0xFFFFB800) else MapChrome.Blue, 5.dp.toPx(), Offset(tx, mid))
    }
}

/** A square layer switch; every tile is the same size whether or not it carries a note. */
@Composable fun MapLayerTile(icon: ImageVector, label: String, on: Boolean, note: String?, modifier: Modifier, onToggle: () -> Unit) {
    val bg by animateColorAsState(if (on) MapChrome.Blue.copy(alpha = .32f) else Color.White.copy(alpha = .06f), label = "tile")
    val edge by animateColorAsState(if (on) MapChrome.Sky else Color.White.copy(alpha = .12f), label = "edge")
    Column(modifier.height(MapChrome.TileHeight).clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, edge, RoundedCornerShape(18.dp))
        .clickable(onClickLabel = label, onClick = onToggle).padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = if (on) Color.White else Color.White.copy(alpha = .7f), modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 14.sp, maxLines = 1)
        // The note keeps its line even when empty, so all tiles line up.
        Text(note.orEmpty(), color = MapChrome.Gold, fontSize = 14.sp, maxLines = 1, lineHeight = 16.sp)
    }
}

/** A grid of equal tiles, [columns] per row. */
@Composable fun <T> MapTileGrid(items: List<T>, columns: Int = 3, tile: @Composable (T, Modifier) -> Unit) {
    items.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { tile(it, Modifier.weight(1f)) }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The sheet that slides up over the bottom of the map. */
@Composable fun BoxScope.MapSheet(visible: Boolean, title: String, onDone: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, modifier = Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(spring(.88f, 420f)) { it } + fadeIn(),
        exit = slideOutVertically(tween(220)) { it } + fadeOut()) {
        Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Color(0xF2121820))
            .navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("完成", color = MapChrome.Sky, fontSize = 16.sp, modifier = Modifier.clickable(onClick = onDone).padding(6.dp))
            }
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

/** The status line over the map (loading, failures), a small glass label. */
@Composable fun MapNote(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Color.White, fontSize = 14.sp, modifier = modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xCC121820)).padding(horizontal = 10.dp, vertical = 6.dp))
}

/** The top area: status bar inset, the bar, then the switches below it. */
@Composable fun MapTopArea(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
