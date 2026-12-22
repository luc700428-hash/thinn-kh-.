package io.atmos.weather.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.widgets.CardTheme
import io.atmos.weather.ui.AppText as Text

/** The brush a set of card colours paints with (also used for the little swatches). */
private fun cardBrush(colors: List<Color>, blend: CardTheme.Blend): Brush {
    val stops = if (colors.size == 1) listOf(colors[0], colors[0]) else colors
    return when (blend) {
        CardTheme.Blend.DIAGONAL -> Brush.linearGradient(stops)
        CardTheme.Blend.VERTICAL -> Brush.verticalGradient(stops)
        CardTheme.Blend.GLOW -> Brush.radialGradient(stops, Offset(12f, 8f), 260f)
    }
}

/** A swatch that looks like a little lit card: the colours, a sheen across the top and a soft edge. */
@Composable
private fun Swatch(colors: List<Color>, blend: CardTheme.Blend, modifier: Modifier, corner: Dp = 16.dp, shimmer: Boolean = false) {
    // One sheen passes over when the colours change (not a loop: the page stays still and light).
    val sheen = remember { Animatable(-2f) }
    val key = colors.map { it.value }.toString() + blend
    LaunchedEffect(key, shimmer) {
        if (shimmer) { sheen.snapTo(-1f); sheen.animateTo(2f, tween(1100, delayMillis = 120, easing = FastOutSlowInEasing)); sheen.snapTo(-2f) }
    }
    val sweep = sheen.value
    Box(modifier.shadow(6.dp, RoundedCornerShape(corner)).clip(RoundedCornerShape(corner)).background(cardBrush(colors, blend))
        .drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent), 0f, size.height * .55f))
            if (sweep > -1f) drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = .28f), Color.Transparent),
                Offset(size.width * sweep - size.width * .4f, 0f), Offset(size.width * sweep + size.width * .4f, size.height)))
        }
        .border(1.dp, Color.White.copy(alpha = .14f), RoundedCornerShape(corner)))
}

/**
 * The card looks as tiles: each shows what it paints, the chosen one lifts with a ring and a check.
 * 自訂配色 shows your own colours with a slow sheen passing over them.
 */
@Composable
internal fun CardModeTiles(card: CardTheme.Settings, onPick: (CardTheme.Mode) -> Unit) {
    val palette = MaterialTheme.colorScheme
    // Two rows of three, so every look (自訂配色 included) is always in view.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    CardTheme.Mode.entries.chunked(3).forEach { row ->
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        row.forEach { mode ->
            val on = mode == card.mode
            val lift by animateFloatAsState(if (on) 1f else 0f, spring(.55f, 420f), label = "lift")
            val ring by animateColorAsState(palette.primary.copy(alpha = if (on) 1f else 0f), tween(220), label = "ring")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                .clickable(role = Role.RadioButton, onClickLabel = mode.label) { onPick(mode) }.padding(vertical = 4.dp).testTag("card-mode-${mode.name}"),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(60.dp).graphicsLayer { val s = 1f + .06f * lift; scaleX = s; scaleY = s; translationY = -3f * lift }
                    .border(2.5.dp, ring, RoundedCornerShape(20.dp)).padding(4.dp)) {
                    val fill = Modifier.fillMaxSize()
                    val edge = Modifier.border(1.dp, palette.onSurface.copy(alpha = .14f), RoundedCornerShape(16.dp))
                    when (mode) {
                        CardTheme.Mode.SYSTEM -> Box(fill.shadow(6.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(Color.White).then(edge)) {
                            Canvas(Modifier.fillMaxSize()) {
                                drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, Color(0xFF2C2C2E))
                            }
                        }
                        CardTheme.Mode.LIGHT -> Swatch(listOf(Color.White, Color(0xFFF1F3F6)), CardTheme.Blend.VERTICAL, fill.then(edge))
                        CardTheme.Mode.DARK -> Swatch(listOf(Color(0xFF2C2C2E), Color(0xFF1F1F21)), CardTheme.Blend.VERTICAL, fill)
                        CardTheme.Mode.SKY -> Swatch(listOf(Color(0xFF3C86D8), Color(0xFF86BEEE)), CardTheme.Blend.VERTICAL, fill)
                        CardTheme.Mode.CLEAR -> Box(fill.clip(RoundedCornerShape(16.dp)).border(1.5.dp, palette.onSurface.copy(alpha = .35f), RoundedCornerShape(16.dp))) {
                            Canvas(Modifier.fillMaxSize()) {
                                val cell = size.width / 6
                                for (i in 0 until 6) for (j in 0 until 6) if ((i + j) % 2 == 0)
                                    drawRect(Color.Gray.copy(alpha = .18f), Offset(i * cell, j * cell), androidx.compose.ui.geometry.Size(cell, cell))
                            }
                        }
                        CardTheme.Mode.CUSTOM -> Swatch(card.colors.map { Color(it) }, card.blend, fill, shimmer = true)
                    }
                    androidx.compose.animation.AnimatedVisibility(on, Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp),
                        enter = scaleIn(spring(.45f, 600f)) + fadeIn(), exit = scaleOut(tween(120)) + fadeOut(tween(120))) {
                        Box(Modifier.size(20.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(palette.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, null, Modifier.size(14.dp), tint = palette.onPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(mode.label, fontSize = 14.sp, maxLines = 1, color = if (on) palette.onSurface else palette.onSurfaceVariant,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
    }
    }
}

/**
 * 自訂配色: ready-made palettes (單色・雙色・三色) and a mixer for your own one to three colours,
 * with how they blend. Every change slides and fades; the card preview above follows at once.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CustomColorStudio(card: CardTheme.Settings, onChange: (CardTheme.Settings) -> Unit) {
    val palette = MaterialTheme.colorScheme
    var group by remember { mutableIntStateOf((card.colors.size - 1).coerceIn(0, 2)) }
    var slot by remember { mutableIntStateOf(0) }
    if (slot >= card.colors.size) slot = card.colors.size - 1
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("精選配色", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
        IOSSegmentedControl(listOf("單色", "雙色", "三色"), group, { group = it })
        AnimatedContent(group, transitionSpec = {
            val dir = if (targetState > initialState) 1 else -1
            (slideInHorizontally(spring(.9f, 380f)) { it / 3 * dir } + fadeIn(tween(220))) togetherWith
                (slideOutHorizontally(tween(180)) { -it / 3 * dir } + fadeOut(tween(140)))
        }, label = "palettes") { g ->
            val list = when (g) { 0 -> CardTheme.Palettes.solo; 1 -> CardTheme.Palettes.duo; else -> CardTheme.Palettes.trio }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                list.forEach { p ->
                    val on = p.colors == card.colors
                    val lift by animateFloatAsState(if (on) 1f else 0f, spring(.55f, 420f), label = "preset")
                    Column(Modifier.width(86.dp).clickable(role = Role.RadioButton, onClickLabel = p.name) {
                        onChange(card.copy(mode = CardTheme.Mode.CUSTOM, colors = p.colors)); slot = 0
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(86.dp, 58.dp).graphicsLayer { val s = 1f + .05f * lift; scaleX = s; scaleY = s }) {
                            Swatch(p.colors.map { Color(it) }, card.blend, Modifier.fillMaxSize(), 16.dp)
                            androidx.compose.animation.AnimatedVisibility(on, Modifier.align(Alignment.Center),
                                enter = scaleIn(spring(.45f, 600f)) + fadeIn(), exit = scaleOut(tween(120)) + fadeOut(tween(120))) {
                                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = .35f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color.White)
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(p.name, fontSize = 14.sp, maxLines = 1, color = if (on) palette.onSurface else palette.onSurfaceVariant)
                    }
                }
            }
        }

        GlassDivider()
        Text("自己調配", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.onSurface)
        // The blend as it will look, each stop easing to its new colour.
        val animated = card.colors.mapIndexed { i, c -> animateColorAsState(Color(c), tween(420, easing = FastOutSlowInEasing), label = "stop$i").value }
        Swatch(animated, card.blend, Modifier.fillMaxWidth().height(54.dp), 18.dp, shimmer = true)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            card.colors.forEachIndexed { i, c ->
                val on = i == slot
                val color by animateColorAsState(Color(c), tween(320), label = "slot$i")
                val ring by animateColorAsState(if (on) palette.primary else palette.onSurface.copy(alpha = .15f), tween(200), label = "slotRing$i")
                val grow by animateFloatAsState(if (on) 1.12f else 1f, spring(.5f, 500f), label = "slotGrow$i")
                Box {
                    Box(Modifier.size(44.dp).graphicsLayer { scaleX = grow; scaleY = grow }.border(2.5.dp, ring, CircleShape).padding(4.dp)
                        .shadow(3.dp, CircleShape).clip(CircleShape).background(color)
                        .clickable(onClickLabel = "顏色 ${i + 1}") { slot = i })
                    if (card.colors.size > 1) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(18.dp).clip(CircleShape)
                        .background(palette.surfaceVariant).clickable(onClickLabel = "移除顏色 ${i + 1}") {
                            onChange(card.copy(mode = CardTheme.Mode.CUSTOM, colors = card.colors.filterIndexed { j, _ -> j != i })); slot = 0
                        }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Close, null, Modifier.size(12.dp), tint = palette.onSurfaceVariant)
                    }
                }
            }
            AnimatedVisibility(card.colors.size < 3, enter = fadeIn() + expandHorizontally(spring(.8f, 400f)), exit = fadeOut() + shrinkHorizontally()) {
                Box(Modifier.size(40.dp).clip(CircleShape).border(1.5.dp, palette.onSurface.copy(alpha = .3f), CircleShape)
                    .clickable(onClickLabel = "加一個顏色") {
                        val next = CardTheme.Palettes.swatches[(card.colors.size * 7 + 9) % CardTheme.Palettes.swatches.size]
                        onChange(card.copy(mode = CardTheme.Mode.CUSTOM, colors = card.colors + next)); slot = card.colors.size
                    }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = palette.onSurfaceVariant)
                }
            }
        }
        IOSSegmentedControl(CardTheme.Blend.entries.map { it.label }, card.blend.ordinal,
            { onChange(card.copy(mode = CardTheme.Mode.CUSTOM, blend = CardTheme.Blend.entries[it])) })
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CardTheme.Palettes.swatches.forEach { c ->
                val picked = card.colors.getOrNull(slot) == c
                val pop by animateFloatAsState(if (picked) 1f else 0f, spring(.45f, 520f), label = "swatch")
                Box(Modifier.size(34.dp).graphicsLayer { val s = 1f + .14f * pop; scaleX = s; scaleY = s }
                    .shadow(2.dp, CircleShape).clip(CircleShape).background(Color(c))
                    .border(1.dp, Color.Black.copy(alpha = .08f), CircleShape)
                    .clickable(onClickLabel = "選這個顏色") {
                        val colors = card.colors.toMutableList().also { it[slot.coerceIn(0, it.lastIndex)] = c }
                        onChange(card.copy(mode = CardTheme.Mode.CUSTOM, colors = colors))
                    }, contentAlignment = Alignment.Center) {
                    if (pop > .01f) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp).graphicsLayer { alpha = pop; scaleX = pop; scaleY = pop },
                        tint = if (CardTheme.luminance(c) > .5) Color.Black else Color.White)
                }
            }
        }
    }
}
