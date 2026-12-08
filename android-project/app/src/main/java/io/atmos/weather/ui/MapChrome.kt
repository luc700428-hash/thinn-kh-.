package io.atmos.weather.ui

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
import androidx.compose.material3.Text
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
        .clickable(enabled = enabled, onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White.copy(alpha = if (enabled) 1f else .4f), modifier = Modifier.size(21.dp))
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
    Row(modifier.fillMaxWidth().height(MapChrome.PillHeight).clip(RoundedCornerShape(99.dp)).background(MapChrome.Glass)
        .border(.6.dp, Color.White.copy(alpha = .12f), RoundedCornerShape(99.dp)).padding(3.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val bg by animateColorAsState(if (on) MapChrome.Blue else Color.Transparent, tween(220), label = "pill")
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(bg)
                .clickable(onClickLabel = label) { if (!on) onSelect(i) }
                .semantics { this.selected = on; this.role = androidx.compose.ui.semantics.Role.Tab }, contentAlignment = Alignment.Center) {
                Text(label, color = Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else null, maxLines = 1, textAlign = TextAlign.Center)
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
    Canvas(modifier.pointerInput(total, enabled) {
        if (enabled) detectTapGestures { onSeek(at(it.x, size.width)) }
    }.pointerInput(total, enabled) {
        if (enabled) detectHorizontalDragGestures { change, _ -> onSeek(at(change.position.x, size.width)) }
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
