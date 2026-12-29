package io.atmos.weather.widgets.game

import io.atmos.weather.ui.appleFace
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.atmos.weather.haptics.Fx
import io.atmos.weather.haptics.HapticEngine
import io.atmos.weather.ui.AppText as Text
import io.atmos.weather.ui.rememberAppleReduceMotion
import io.atmos.weather.ui.trd
import io.atmos.weather.widgets.BuddyExpression
import io.atmos.weather.widgets.BuddyFace
import io.atmos.weather.widgets.BuddyMood
import io.atmos.weather.widgets.game.three.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** A small picture of one item: worn by the companion, or the place itself. Taken in the world. */
@Composable internal fun ItemPicture(house: House, item: Item, modifier: Modifier, dark: Boolean = false) { val name = when (item.slot) { Slot.SCENE -> "place_" + Weather3.place(item.id, house.sky); Slot.HAT -> "hat_${item.id}"; Slot.GLASSES -> "glasses_${item.id}"; Slot.NECK -> "neck_${item.id}"; Slot.HAND -> "hold_${item.id}"; Slot.AURA -> "aura_${item.id}" }
    Picture3(name, modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFFE7E0F6)), dim = if (dark) .36f else 1f) }
@Composable internal fun RarityTag(r: Rarity, modifier: Modifier = Modifier) = Box(modifier.clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(androidx.compose.ui.graphics.lerp(Color(r.color), Color.White, .25f), Color(r.color)))).padding(horizontal = 7.dp, vertical = 1.dp)) { Text(r.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black, maxLines = 1) }

@Composable internal fun ClosetPage(house: House, onClose: () -> Unit) = GamePage(house, "衣櫃", onClose, scroll = false, widest = 1180.dp) {
    val s = house.save; var slot by rememberSaveable { mutableStateOf(BuddyItems.all.firstOrNull { it.id in s.fresh }?.slot ?: Slot.HAT) }; val news = remember { s.fresh.toSet() }; DisposableEffect(Unit) { onDispose { if (house.save.fresh.isNotEmpty()) house.change { it.fresh.clear() } } }; val me = remember { Puppet().apply { wearFace(BuddyFace.SPARKLE_EYES) } }; var ask by remember { mutableStateOf<Item?>(null) }
    Studio(.36f, picture = { at -> Portrait(house, me, at.clip(RoundedCornerShape(28.dp))) }) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Slot.entries.forEach { x -> Box { Pill(x.label, slot == x) { slot = x; house.play(Fx.TAP) }; if (slot != x && BuddyItems.all.any { it.slot == x && it.id in news && it.id in s.fresh }) Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(10.dp).clip(CircleShape).background(Color(0xFFFF3B30))) } } }
    val list = BuddyItems.all.filter { it.slot == slot }.sortedWith(compareBy({ it.id !in s.owned }, { -it.rarity.ordinal })); Body(say("已經有 {n} / {all} 件", "n" to s.owned.size, "all" to BuddyItems.all.size), size = 14);
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) { val cols = if (maxWidth > 560.dp) 5 else if (maxWidth > 430.dp) 4 else 3; Column(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) { list.chunked(cols).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { item -> val mine = item.id in s.owned; val on = s.worn[item.slot] == item.id || item.id == "weather" && s.worn[Slot.SCENE] == null
        Pressable({ if (mine) { house.change { BuddyGame.wear(it, item) }; house.play(Fx.CARD); house.feel(HapticEngine.Event.SELECT); me.play(Act.SPIN) } else ask = item }, Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface).border(2.5.dp, if (on) Color(0xFF7A5CFF) else Color.Transparent, RoundedCornerShape(22.dp)), label = item.name) { Column(Modifier.fillMaxWidth().padding(9.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box { ItemPicture(house, item, Modifier.fillMaxWidth().aspectRatio(1.08f), !mine); RarityTag(item.rarity, Modifier.align(Alignment.TopStart)); if (item.id in s.fresh) Box(Modifier.align(Alignment.TopEnd).size(11.dp).clip(CircleShape).background(Color(0xFFFF3B30))); if (!mine) Icon(Icons.Rounded.Lock, null, Modifier.align(Alignment.Center).size(24.dp), tint = Color.White.copy(alpha = .9f)) }; Text(item.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 5.dp)) } } }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } } }
    }
    ask?.let { item -> Sheet({ ask = null }) { ItemPicture(house, item, Modifier.size(180.dp)); Row(verticalAlignment = Alignment.CenterVertically) { RarityTag(item.rarity); Spacer(Modifier.width(8.dp)); Head(item.name) }
        Body(when { item.level > 0 -> say("夥伴升到 Lv.{n} 就會得到", "n" to item.level); item.event != null -> say("「{event}」期間限定，用活動道具兌換", "event" to trd(item.event.label)); else -> trd("可以從扭蛋得到，或用碎片換") }, align = TextAlign.Center)
        if (item.fromCapsule) Act(say("用 {n} 個碎片換", "n" to item.rarity.price), { if (house.change { BuddyGame.exchange(it, item) }) { house.play(if (item.rarity >= Rarity.SSR) Fx.REVEAL_SSR else Fx.REVEAL_SR); house.feel(HapticEngine.Event.CELEBRATE); ask = null } }, enabled = BuddyGame.canExchange(s, item)) } }
}
@Composable internal fun Pill(label: String, on: Boolean, go: () -> Unit) { val p = MaterialTheme.colorScheme; Pressable(go, Modifier.heightIn(min = 40.dp).appleFace(if (on) Color(0xFF6A5CF0) else io.atmos.weather.ui.plainFace(), on).padding(horizontal = 16.dp, vertical = 9.dp)) { Text(label, color = io.atmos.weather.ui.inkWithFace(if (on) Color.White else p.onSurface), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } }
/** A card that comes up in the middle of a page. */
@Composable internal fun Sheet(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = io.atmos.weather.ui.ThinnDialog(onClose) { val k = remember { Animatable(.8f) }; LaunchedEffect(Unit) { k.animateTo(1f, spring(.6f, 420f)) }; Column(Modifier.graphicsLayer { scaleX = k.value; scaleY = k.value; alpha = ((k.value - .8f) * 6f).coerceIn(0f, 1f) }.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surface).verticalScroll(rememberScrollState()).padding(22.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally, content) }

/** Colours to choose from, each with its name for those who listen. */
@Composable internal fun Swatches(all: List<Pair<String, Int>>, now: Int, pick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { all.forEachIndexed { i, x -> Pressable({ pick(i) }, Modifier.size(44.dp).clip(CircleShape).background(Color(0xFF000000 or x.second.toLong())).border(if (i == now) 3.5.dp else 1.dp, if (i == now) Color(0xFF7A5CFF) else Color.White.copy(alpha = .5f), CircleShape), label = x.first) { if (i == now) Icon(Icons.Rounded.Check, null, Modifier.align(Alignment.Center).size(22.dp), tint = if (Color(0xFF000000 or x.second.toLong()).red > .75f) Color(0xFF3A2A5A) else Color.White) } } }
/** A plain slider from 0 to 1. */
/**
 * A slider that has to be meant: a finger that moves up or down scrolls the page and one that only touches
 * changes nothing. Pulled sideways the value goes along with the finger from where it stands – it never jumps
 * to where it was touched. Twice quickly on the same spot: [usual].
 */
internal fun Modifier.meant(key: Any?, pad: androidx.compose.ui.unit.Dp, value: () -> Float, begin: () -> Unit, usual: (() -> Unit)?, change: (Float) -> Unit): Modifier = pointerInput(key) { var last = 0L
    awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val slop = viewConfiguration.touchSlop; var going = false; var at = 0f; var x = d.position.x; val long = (size.width - 2 * pad.toPx()).coerceAtLeast(1f)
        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: return@awaitEachGesture; val dx = c.position.x - d.position.x; val dy = c.position.y - d.position.y
            if (!c.pressed) { if (!going && abs(dx) < slop && abs(dy) < slop) { if (usual != null && c.uptimeMillis - last < 320) { begin(); usual(); last = 0L } else last = c.uptimeMillis }; return@awaitEachGesture }
            if (!going) { if (c.isConsumed || abs(dy) > slop) return@awaitEachGesture; if (abs(dx) > slop && abs(dx) > 1.8f * abs(dy)) { going = true; begin(); at = value().coerceIn(0f, 1f); x = c.position.x; c.consume() } }
            else { at = (at + (c.position.x - x) / long).coerceIn(0f, 1f); x = c.position.x; c.consume(); change(at) } } } }
/** A little less, a little more: a tap for those who tap. The track itself only listens to a pull to the side, so that nothing moves by mistake while the page is scrolled. */
@Composable internal fun StepBy(up: Boolean, tag: String, go: () -> Unit) = Pressable(go, Modifier.size(40.dp).appleFace(io.atmos.weather.ui.plainFace()).testTag(tag), label = if (up) "增加" else "減少") { Icon(if (up) Icons.Rounded.Add else Icons.Rounded.Remove, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface) }
@Composable internal fun Slide(label: String, k: Float, start: () -> Unit, change: (Float) -> Unit) { val p = MaterialTheme.colorScheme; val now by rememberUpdatedState(change); val begin by rememberUpdatedState(start); val here by rememberUpdatedState(k); Column(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(label, color = p.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text((k * 100).toInt().toString(), color = p.onSurfaceVariant, fontSize = 15.sp) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { StepBy(false, "step-down") { begin(); now((here - .04f).coerceIn(0f, 1f)) }; Canvas(Modifier.weight(1f).height(44.dp).semantics { contentDescription = trd(label) }.meant(Unit, 14.dp, { here }, { begin() }, null) { now(it) }) { val pad = 14.dp.toPx(); val y = size.height / 2; val hh = 5.dp.toPx(); val w = size.width - 2 * pad; val r = androidx.compose.ui.geometry.CornerRadius(hh); drawRoundRect(p.onSurface.copy(alpha = .10f), Offset(pad, y - hh), Size(w, hh * 2), r); drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFB9C0F8), Color(0xFF7A5CFF)), pad, pad + w), Offset(pad, y - hh), Size((w * k).coerceAtLeast(1f), hh * 2), r); val c = Offset(pad + w * k, y); drawCircle(Color.Black.copy(alpha = .16f), 13.5.dp.toPx(), c + Offset(0f, 1.5.dp.toPx())); drawCircle(Color.White, 12.5.dp.toPx(), c); drawCircle(Color(0xFFB9A8FF), 8.dp.toPx(), c) }
            StepBy(true, "step-up") { begin(); now((here + .04f).coerceIn(0f, 1f)) } } } }
@Composable internal fun Round(icon: ImageVector, label: String, on: Boolean = true, go: () -> Unit) = Pressable(go, Modifier.size(44.dp).appleFace(Color.White, dark = false), on, label) { Icon(icon, null, Modifier.size(24.dp), tint = GameInk) }
@Composable internal fun <T> Choice(all: List<T>, now: T, name: (T) -> String, pick: (T) -> Unit) = Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { all.forEach { x -> val on = x == now; Pressable({ pick(x) }, Modifier.heightIn(min = 38.dp).appleFace(if (on) Color(0xFF6A5CF0) else io.atmos.weather.ui.plainFace(), on).padding(horizontal = 14.dp, vertical = 8.dp)) { Text(name(x), color = io.atmos.weather.ui.inkWithFace(if (on) Color.White else MaterialTheme.colorScheme.onSurface), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) } } }
@Composable internal fun SwitchLine(title: String, detail: String, on: Boolean, change: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold); Body(detail, size = 14) }; io.atmos.weather.ui.GlassSwitch(on, change, Modifier.semantics { contentDescription = trd(title) }) }
/** The capsule machine: coins in, the crank turns, the capsules tumble, one rolls out, and it opens in the light of what is in it. */
internal class CapsuleShow(val house: House) {
    var pulls: List<Pull> = emptyList(); var phase by mutableIntStateOf(0); var at by mutableIntStateOf(0); private var t = 0f; private var clock = 0f; val sparks = Sparks(500); var w = 1f; var h = 1f; private val me = Puppet(); private var flash = 0f; private var told = false; private val best get() = pulls.maxOf { it.item.rarity }
    fun start(p: List<Pull>) { pulls = p; phase = 1; at = 0; t = 0f; told = false; house.play(Fx.CAPSULE); house.feel(HapticEngine.Event.GEAR) }
    /** The next thing now: past the tumbling, to the next capsule, or out. */
    fun next() { when (phase) { 1 -> if (t > .35f) { phase = 2; t = 0f; told = false } ; 2 -> if (told) { if (at + 1 < pulls.size) { at++; t = 0f; told = false; sparks.clear() } else phase = 3 } else t = max(t, .62f) } }
    fun skip() { if (phase == 1 || phase == 2) { phase = 3; sparks.clear() } }
    fun tell(o: CapsuleWorld) { o.phase = phase; o.time = t; if (pulls.isNotEmpty()) { o.top = best.ordinal; val x = pulls[at.coerceAtMost(pulls.lastIndex)].item; o.rarity = x.rarity.ordinal; o.color = (x.rarity.color and 0xFFFFFF).toInt(); o.glow = (x.rarity.glow and 0xFFFFFF).toInt(); o.thing = when (x.slot) { Slot.HAT -> "hat_${x.id}"; Slot.GLASSES -> "glasses_${x.id}"; Slot.NECK -> "neck_${x.id}"; Slot.HAND -> "hold_${x.id}"; else -> null } }; o.opened = opened }
    private var opened = 0
    fun update(dt: Float) { clock += dt; t += dt; flash = (flash - dt * 2.6f).coerceAtLeast(0f); sparks.update(dt); if (phase == 1) { if ((t * 8).toInt() != ((t - dt) * 8).toInt() && t < 1.0f) house.feel(HapticEngine.Event.GEAR); if (t > 1.45f) { phase = 2; t = 0f; told = false } }
        if (phase == 2) { val r = pulls[at].item.rarity; if (t < .62f && r >= Rarity.SR && (clock * 60).toInt() % 2 == 0) { val a = Random.nextFloat() * 6.28f; val d = h * .30f; sparks.add(Sparks.Kind.EMBER, w / 2 + cos(a) * d, h * .46f + sin(a) * d, -cos(a) * d * 2f, -sin(a) * d * 2f, r.glow.toInt(), h * .008f, .45f) }
            if (t >= .62f && !told) { told = true; opened++; flash = if (r >= Rarity.SSR) 1f else .55f; house.play(when (r) { Rarity.R -> Fx.REVEAL_R; Rarity.SR -> Fx.REVEAL_SR; else -> Fx.REVEAL_SSR }); house.feel(if (r >= Rarity.SR) HapticEngine.Event.CELEBRATE else HapticEngine.Event.SUCCESS); val n = 12 + 22 * r.ordinal; sparks.burst(Sparks.Kind.STAR, w / 2, h * .46f, n, h * .9f, r.glow.toInt(), h * .016f, 1.2f, -90f, 360f, h * .3f, 1.4f); sparks.burst(Sparks.Kind.SPARK, w / 2, h * .46f, n, h * 1.3f, r.color.toInt(), h * .005f, .7f, -90f, 360f, 0f, 2f); if (r >= Rarity.SSR) for (k in 0 until 44) sparks.add(Sparks.Kind.CONFETTI, Random.nextFloat() * w, -h * .05f, (Random.nextFloat() - .5f) * h * .1f, h * (.2f + Random.nextFloat() * .3f), listOf(0xFFFF5C8A, 0xFFFFD34D, 0xFF5CD0FF, 0xFF9B7BFF)[k % 4].toInt(), h * .012f, 2.6f, h * .1f) } } }
    fun draw(p: Pen) = with(p) { val top = if (phase == 2 && t > .3f) pulls[at].item.rarity else if (phase == 1 && pulls.isNotEmpty() && t > .7f) best else Rarity.R; rect(0f, 0f, w, h, Pen.down(0f, h, 0xFF1B1450.toInt(), mixColor(0xFF4A2F8E.toInt(), top.color.toInt(), .45f))); for (i in 0 until 40) star(chance(i, 441) * w, chance(i, 442) * h, h * .004f * (1f + wave(clock, 2f + chance(i, 443), chance(i, 444)) * .5f), 0x99FFFFFF.toInt(), 4, .25f)
        if (phase <= 1) machine(this) else if (phase == 2) reveal(this); sparks.draw(this); if (flash > 0f) rect(0f, 0f, w, h, ((230 * flash.coerceAtMost(1f)).toInt() shl 24) or 0xFFFFFF) }
    private fun machine(p: Pen) = with(p) { val on = phase == 1; val s = min(w * .40f, h * .30f); val cx = w / 2 + (if (on && t < 1.1f) sin(clock * 47f) * s * .018f else 0f); val cy = h * .40f; haze(w / 2, h * .82f, s * 1.1f, s * .16f, 0xFF0A0628.toInt(), .7f)
        rect(cx - s * .82f, cy + s * .62f, cx + s * .82f, h * .81f, Pen.down(cy + s * .6f, h * .81f, 0xFFFF8FB9.toInt(), 0xFFD6447E.toInt()), s * .16f); rect(cx - s * .82f, cy + s * .62f, cx + s * .82f, cy + s * .74f, 0x59FFFFFF, s * .06f); dot(cx, cy, s * .98f, 0xFFF4EEFF.toInt()); dot(cx, cy, s * .92f, Pen.round(cx - s * .3f, cy - s * .3f, s * 1.5f, 0xFFBFE4FF.toInt(), 0xFF6A8CF0.toInt(), 0xFF3A3FA0.toInt()))
        val n = c.save(); path.rewind(); path.addCircle(cx, cy, s * .91f, android.graphics.Path.Direction.CW); c.clipPath(path); val cols = intArrayOf(0xFFFF6B8E.toInt(), 0xFFFFD34D.toInt(), 0xFF5CD0FF.toInt(), 0xFF9B7BFF.toInt(), 0xFF6EDB8F.toInt()); for (i in 0 until 19) { val a = i * 2.4f; val d = s * .72f * kotlin.math.sqrt((i + .5f) / 19f); val swirl = if (on && t < 1.2f) t * 9f + i * .3f else 0f; val bx = cx + cos(a + swirl) * d; val by = cy + s * .30f + sin(a + swirl) * d * (if (on && t < 1.2f) 1f else .62f) + (if (on && t < 1.2f) -s * .24f else 0f); ball(this, bx, by, s * .19f, cols[i % 5], a * 57f + swirl * 60f) }; c.restoreToCount(n)
        arc(cx, cy, s * .76f, s * .76f, 200f, 56f, s * .05f, 0x99FFFFFF.toInt()); with(cx, cy + s * 1.10f, if (on) 360f * ease(t / .95f) else wave(clock, 3f) * 3f) { dot(0f, 0f, s * .24f, 0xFFFFE9B0.toInt()); dot(0f, 0f, s * .19f, 0xFFF0B23C.toInt()); rect(-s * .20f, -s * .055f, s * .20f, s * .055f, 0xFFFFF6DC.toInt(), s * .05f) }; rect(cx - s * .30f, cy + s * 1.44f, cx + s * .30f, h * .80f, 0xFF7A1F4E.toInt(), s * .08f)
        if (on && t > .95f) { val u = (t - .95f) / .5f; ball(this, cx + s * .1f * u, mix(cy + s * 1.48f, h * .83f, easeIn(u * 1.4f)) - abs(sin(u * 6f)) * s * .12f * (1f - u), s * .22f, best.color.toInt(), u * 200f); glow(cx, h * .81f, s * .7f, best.glow.toInt(), u) } }
    private fun ball(p: Pen, x: Float, y: Float, r: Float, col: Int, turn: Float) = p.with(x, y, turn) { dot(0f, 0f, r, 0xFFF6F2FF.toInt()); shape(col) { addArc(-r, -r, r, r, 180f, 180f); close() }; line(-r, 0f, r, 0f, r * .10f, 0x40201040); oval(-r * .35f, -r * .45f, r * .24f, r * .16f, 0xB3FFFFFF.toInt()) }
    private fun reveal(p: Pen) = with(p) { val pull = pulls[at]; val r = pull.item.rarity; val cx = w / 2; val cy = h * .46f; val s = min(w * .36f, h * .24f); if (t < .62f) { val u = t / .62f; val shake = sin(t * 70f) * s * .05f * u; for (i in 0 until 10) with(cx, cy, i * 36f + clock * 26f) { shape(((70 * u).toInt() shl 24) or (r.glow.toInt() and 0xFFFFFF)) { moveTo(-s * .05f, 0f); lineTo(-s * .24f, -h * .5f * u); lineTo(s * .24f, -h * .5f * u); lineTo(s * .05f, 0f); close() } }; glow(cx, cy, s * (1.2f + u), r.glow.toInt(), .5f + .5f * u); ball(this, cx + shake, cy, s * .62f * (1f + .14f * u), r.color.toInt(), shake * 2f) }
        else { val u = ((t - .62f) / .5f).coerceIn(0f, 1f); val k = back(u, 2.2f); for (i in 0 until 14) with(cx, cy, i * 25.7f + clock * 15f) { shape(((if (r >= Rarity.SR) 74 else 36) shl 24) or (r.glow.toInt() and 0xFFFFFF)) { moveTo(-s * .06f, 0f); lineTo(-s * .20f, -h * .7f); lineTo(s * .20f, -h * .7f); lineTo(s * .06f, 0f); close() } }; glow(cx, cy, s * 2.3f, r.glow.toInt(), .75f); house.dress(me); me.worn.clear(); if (pull.item.slot != Slot.SCENE) me.worn[pull.item.slot] = pull.item.id; me.play(if (r >= Rarity.SSR) Act.WIN else Act.CHEER); me.feeling = Feeling.HAPPY; me.update(1 / 60f); if (pull.item.slot != Slot.SCENE) me.draw(this, cx, cy + s * .80f, s * 1.75f * k, shadow = false) else me.draw(this, cx, cy + s * .80f, s * 1.3f * k, shadow = false) } }
}
/** Two buttons beside each other, or one above the other where they would be too narrow to read. */
@Composable private fun Two(tight: Boolean, buttons: @Composable (Modifier) -> Unit) = if (tight) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) { buttons(Modifier.fillMaxWidth()) } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { buttons(Modifier.weight(1f)) }
@Composable internal fun CapsulePage(house: House, onClose: () -> Unit) {
    val show = remember { CapsuleShow(house) }; val s = house.save; var odds by remember { mutableStateOf(false) }; var box by remember { mutableStateOf(IntSize.Zero) }; val frame = remember { mutableIntStateOf(0) }; val pen = remember { Pen() }; val world = remember { CapsuleWorld() }; house.fill(world, "space"); GameLoop(true, frame) { show.w = box.width.toFloat(); show.h = box.height.toFloat(); if (box.width > 0) { show.update(it); show.tell(world) } }
    fun go(n: Int) { val got = house.change { BuddyGame.pull(it, n) }; if (got.isNotEmpty()) show.start(got) }
    PlayField(house, "扭蛋", { if (show.phase in 1..2) show.skip() else if (show.phase == 3) show.phase = 0 else onClose() }, box, { box = it }, frame, Modifier.pointerInput(Unit) { detectTapGestures { show.next() } }, { frame.intValue; if (box.width > 0) show.draw(pen(pen)) }, if (Engine3.broken) null else world) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { Purse({ CoinIcon() }, s.coins); Purse({ TicketIcon() }, s.tickets); Purse({ ShardIcon() }, s.shards) }
        if (show.phase == 0) BoxWithConstraints(Modifier.align(Alignment.BottomCenter).padding(end = 52.dp).widthIn(max = 520.dp)) { val tight = maxWidth < 330.dp; Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { Note(say("再轉 {n} 次內，一定會出 SSR 以上", "n" to (BuddyGame.SSR_AT - s.sinceSsr).coerceAtLeast(1)))
            Two(tight) { Act(if (s.tickets > 0) trd("用扭蛋券轉 1 次") else say("轉 1 次 · {n}", "n" to BuddyGame.PRICE), { go(1) }, it, BuddyGame.canPull(s, 1), listOf(Color(0xFF4A8CFF), Color(0xFF7FC4FF))); Act(if (s.tickets >= 10) trd("用扭蛋券轉 10 次") else say("轉 10 次 · {n}", "n" to BuddyGame.TEN), { go(10) }, it, BuddyGame.canPull(s, 10), listOf(Color(0xFFFF6B8E), Color(0xFFFFB45C))) }
            Pressable({ odds = true }, Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp)) { Text("機率與規則", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline) } } }
        if (show.phase == 2) key(show.at) { val pull = show.pulls[show.at]; val k = remember { Animatable(0f) }; LaunchedEffect(Unit) { delay(720); k.animateTo(1f, spring(.6f, 300f)) }; Column(Modifier.align(Alignment.BottomCenter).padding(end = 52.dp, bottom = 40.dp).graphicsLayer { alpha = k.value.coerceIn(0f, 1f); translationY = (1f - k.value) * 40f }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { RarityTag(pull.item.rarity); Text(pull.item.name, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center); Text(if (pull.again) say("已經有了，換成 {n} 個碎片", "n" to pull.shards) else trd("新造型！"), color = Color(0xFFFFE9A8), fontSize = 16.sp, fontWeight = FontWeight.Bold); if (show.pulls.size > 1) Text("${show.at + 1} / ${show.pulls.size}", color = Color.White.copy(alpha = .8f), fontSize = 15.sp); Text("點一下繼續", color = Color.White.copy(alpha = .75f), fontSize = 14.sp) } }
        if (show.phase == 3) Column(Modifier.align(Alignment.Center).padding(end = 52.dp).widthIn(max = 560.dp).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surface).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { Head("這次的結果"); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { show.pulls.chunked(5).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { x -> Column(Modifier.weight(1f, false).widthIn(max = 110.dp).clip(RoundedCornerShape(16.dp)).background(Color(x.item.rarity.glow).copy(alpha = if (gameDark()) .22f else .7f)).padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) { ItemPicture(house, x.item, Modifier.fillMaxWidth().aspectRatio(1f)); RarityTag(x.item.rarity); Text(x.item.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center, maxLines = 2) } } } } }; Act("收下", { show.phase = 0 }) } }
    if (odds) Sheet({ odds = false }) { Head("機率與規則"); BuddyGame.odds.forEach { (r, n) -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { RarityTag(r); Spacer(Modifier.weight(1f)); Text("${n / 10}.${n % 10}%", color = MaterialTheme.colorScheme.onSurface, fontSize = 17.sp, fontWeight = FontWeight.Bold) } }; Body(say("每 {a} 次至少一個 SR，每 {b} 次至少一個 SSR。同一個稀有度裡，還沒有的造型比較容易出現。", "a" to BuddyGame.SR_AT, "b" to BuddyGame.SSR_AT)); Body("重複的造型會換成碎片，碎片可以在衣櫃直接換想要的造型。"); Body("只使用遊戲裡賺到的金幣和扭蛋券，不能用真錢購買。"); Act("知道了", { odds = false }) }
}
