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

/** Its name: written by hand, or thrown. */
/** What the two are called. [first]: they have just been made, and the game begins after this. */
@Composable internal fun NamePage(house: House, onClose: () -> Unit, first: Boolean = false, done: () -> Unit = onClose) = GamePage(house, if (first) "替你們取名字" else "取名字", onClose, purse = false) {
    var self by rememberSaveable { mutableStateOf(house.save.heroName) }; var text by rememberSaveable { mutableStateOf(house.save.name) }; val me = remember { Puppet().apply { wearFace(BuddyFace.CURIOUS) } }; val two = !Engine3.broken
    if (first) Steps(3); Portrait(house, me, Modifier.fillMaxWidth().height(250.dp).clip(RoundedCornerShape(28.dp)), shot = if (two) Shot3.TALE else Shot3.MATE)
    Body("想叫什麼都可以，之後隨時能改。", Modifier.fillMaxWidth(), align = TextAlign.Center)
    val ideas = listOf("小穹", "小晴", "阿雲", "雷雷", "霧霧", "雪球", "星星", "雨果", "彩彩", "朝朝", "晚風", "毛毛雨"); fun idea(vararg not: String) = BuddyGame.cleanName(trd(ideas.filter { trd(it) !in not }.random()))
    if (two) NameField("旅人的名字", self, "你的名字", "hero-name", { self = it }) { self = idea(self, text); house.play(Fx.CARD) }
    NameField("夥伴的名字", text, "小穹", "buddy-name", { text = it }) { text = idea(self, text); me.play(Act.SPIN); house.play(Fx.CARD) }
    Act(if (first) "開始遊玩" else "就叫這個", { house.change { it.heroName = BuddyGame.cleanName(self); it.name = BuddyGame.cleanName(text) }; house.play(Fx.SUCCESS); house.feel(HapticEngine.Event.SUCCESS); done() }, Modifier.fillMaxWidth().testTag("names-done"))
}
/** One name: written by hand, or thrown with the die. */
@Composable private fun NameField(what: String, now: String, hint: String, tag: String, put: (String) -> Unit, throwDie: () -> Unit) { val p = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(what, color = p.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.surface).padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(now, { put(BuddyGame.cleanName(it)) }, Modifier.weight(1f).padding(vertical = 16.dp).testTag(tag).semantics { contentDescription = trd(what) }, singleLine = true, textStyle = androidx.compose.ui.text.TextStyle(color = p.onSurface, fontSize = 21.sp, fontWeight = FontWeight.Bold), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.primary), decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { if (now.isEmpty()) Text(hint, color = p.onSurfaceVariant.copy(alpha = .5f), fontSize = 21.sp, fontWeight = FontWeight.Bold); inner() } })
            Pressable(throwDie, Modifier.size(46.dp).appleFace(io.atmos.weather.ui.plainFace()), label = "幫我想一個") { Icon(Icons.Rounded.Casino, null, Modifier.align(Alignment.Center).size(24.dp), tint = p.onSurface) } } }
}

/** The buddy on its own, alive, in its place. [near]: 0 whole, 1 a close-up of the face. */
@Composable internal fun Portrait(house: House, me: Puppet, modifier: Modifier, near: Float = 0f, look: Look? = null, wear: Map<Slot, String>? = null, place: String? = null, tick: Int = 0, skin: Skin? = null, hero: HeroStyle? = null, shot: Shot3 = if (near > .5f) Shot3.MATE_FACE else Shot3.MATE) {
    if (Engine3.broken) { FlatPortrait(house, me, modifier, near, look, wear, place, tick, skin); return }
    val w = remember { Stage3World() }; w.shot = shot; house.fill(w, place, look = look, style = hero, wear = wear, tick = tick); val frame = remember { mutableIntStateOf(0) }
    GameLoop(true, frame) { me.update(it); w.mateAct = me.act; w.mateSeq = me.plays; w.mateFeel = me.mien?.key ?: me.feeling?.name ?: if ((look ?: house.save.look).classic) null else "HAPPY"; w.heroFeel = me.mien?.key ?: me.feeling?.name; w.moving = me.face?.name }
    Stage(w, modifier.orbit(w, true).pointerInput(Unit) { detectTapGestures { val a = listOf(Act.WAVE, Act.CHEER, Act.SPIN).random(); me.play(a); w.heroClip = listOf("wave", "cheer", "stretch", "look").random(); w.heroSeq++; house.play(Fx.BUBBLE, .6f) } })
}
@Composable private fun FlatPortrait(house: House, me: Puppet, modifier: Modifier, near: Float, look: Look?, wear: Map<Slot, String>?, place: String?, tick: Int, skin: Skin?) {
    var box by remember { mutableStateOf(IntSize.Zero) }; val where = place ?: house.save.worn[Slot.SCENE] ?: "weather"; val back = rememberPlace(where, house.night, house.sky, box.width, box.height); val frame = remember { mutableIntStateOf(0) }; val pen = remember { Pen() }; var t by remember { mutableFloatStateOf(0f) }; val reduce = rememberAppleReduceMotion(); val k by animateFloatAsState(near, spring(.82f, 120f), label = "near")
    fun step(dt: Float) { house.dress(me); look?.let { me.look = it }; wear?.let { me.worn.clear(); me.worn.putAll(it) }; me.near = k; me.skin = if (k > .5f) skin else null; me.update(dt); t += dt }
    GameLoop(!reduce, frame) { step(it) }; LaunchedEffect(reduce, tick, near) { if (reduce) repeat(20) { step(.05f); frame.intValue++ } }
    Canvas(modifier.onSizeChanged { box = it }.pointerInput(Unit) { detectDragGestures(onDragEnd = { me.lookX = 0f; me.lookY = 0f }) { c, _ -> me.lookX = (c.position.x / size.width * 2f - 1f).coerceIn(-1f, 1f); me.lookY = (c.position.y / size.height * 2f - 1f).coerceIn(-1f, 1f) } }.pointerInput(Unit) { detectTapGestures { me.play(listOf(Act.WAVE, Act.CHEER, Act.SPIN).random()); house.play(Fx.BUBBLE, .6f) } }) {
        frame.intValue; val w = size.width; val h = size.height; with(pen(pen)) { if (back != null) picture(back, 0f, 0f, w, h) else rect(0f, 0f, w, h, 0xFFA9DAFB.toInt()); Scenes.live(this, where, w, h, t, house.night); val form = Form.of(me.look.form.kind(me.kind), me.look); val s0 = min(h * .80f, w * .62f); val s1 = min(w, h) * 1.95f; val s = mix(s0, s1, k); val g = mix(h * .90f, h * .5f + s1 * (.88f - form.eyeY / 100f) * me.look[Trait.BODY_TALL], k); me.draw(this, w * .5f, g, s) } }
}

@Composable internal fun FoodPage(house: House, onClose: () -> Unit, eat: (Food) -> Unit) = GamePage(house, "餵食", onClose) {
    val s = house.save; val want = Food.craving(s.today); Card { Row(verticalAlignment = Alignment.CenterVertically) { FoodPicture(want, 58); Column(Modifier.weight(1f).padding(start = 12.dp)) { Head("今天特別想吃"); Body(say("{food}，吃到會多得經驗", "food" to trd(want.label))) } }; Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { Body("飽足"); Bar(s.full / 100f, listOf(Color(0xFFFFC04D), Color(0xFFFF8A3C)), Modifier.weight(1f).padding(horizontal = 10.dp)); Text("${s.full.toInt()}%", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold) } }
    if (s.full >= 99f) Body("牠已經吃飽了，晚一點再餵。", Modifier.fillMaxWidth(), align = TextAlign.Center)
    BoxWithConstraints { val cols = if (maxWidth > 560.dp) 4 else 2; Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Food.entries.chunked(cols).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { f -> val ok = s.coins >= f.price && s.full < 99f; Pressable({ eat(f) }, Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).then(if (f == want) Modifier.border(2.dp, Color(0xFFFF9F0A), RoundedCornerShape(24.dp)) else Modifier), ok) { Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { FoodPicture(f, 72); Text(f.label, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp), maxLines = 1); Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { if (f.price == 0) Text("免費", color = Color(0xFF2FB56B), fontSize = 15.sp, fontWeight = FontWeight.Bold) else { CoinIcon(18.dp); Text(" ${f.price}", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold) }; Text("  +${f.fills.toInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp) } } } }; repeat(cols - row.size) { Spacer(Modifier.weight(1f)) } } } } }
}
@Composable internal fun FoodPicture(f: Food, high: Int) { val pen = remember { Pen() }; Canvas(Modifier.size(high.dp)) { Foods.draw(pen(pen), f, size.width / 2, size.height * .56f, size.height * .36f) } }

/** The bath: rub it until it is all foam, rinse the foam away, then dry it with the towel. Everything happens under the finger. */
internal class Bath(val house: House) {
    enum class Step(val text: String) { RUB("用手指搓一搓，讓牠全身都是泡泡"), RINSE("拿著蓮蓬頭，把泡泡沖乾淨"), DRY("用毛巾把水擦乾"), DONE("香噴噴的！") }
    var step by mutableStateOf(Step.RUB); val me = Puppet(); val sparks = Sparks(); private val foam = ArrayList<FloatArray>(); private val spots = Array(9) { i -> floatArrayOf(-.26f + (i % 3) * .26f, .28f + (i / 3) * .19f, 0f) }; var w = 1f; var h = 1f; var clock = 0f; var at: Offset? = null; private var soundIn = 0f; private var dryness = 0f; var done = 0f
    val size get() = min(h * .62f, w * .74f); private val cx get() = w * .5f; private val ground get() = h * .80f; val progress: Float get() = when (step) { Step.RUB -> spots.sumOf { it[2].toDouble() }.toFloat() / 9f; Step.RINSE -> 1f - foam.size / 60f; Step.DRY -> dryness; Step.DONE -> 1f }
    fun tell(o: BathWorld) { if (h < 2f) return; o.size = size / h; o.act = me.act; o.feel = me.feeling?.name; o.foam = foam.map { Foam3(it[0], it[1], it[2] * back(((clock - it[3]) * 6f).coerceAtMost(1f))) }; o.wet = me.wet; o.stepNo = step.ordinal; o.done = step == Step.DONE; val a = at; o.fingerX = if (a == null) -1f else a.x / w; o.fingerY = if (a == null) 0f else a.y / h }
    fun update(dt: Float) { clock += dt; soundIn -= dt; house.dress(me); me.worn.remove(Slot.HAT); me.worn.remove(Slot.HAND); me.worn.remove(Slot.NECK); me.worn.remove(Slot.GLASSES); me.play(when (step) { Step.DONE -> Act.WIN; else -> if (at != null) Act.SCRUB else Act.IDLE }); me.feeling = if (step == Step.DONE) Feeling.HAPPY else if (at != null) Feeling.LOVE else null; me.dirt = if (step == Step.RUB) (1f - progress) * .8f else 0f; me.wet = if (step == Step.RINSE || step == Step.DRY) 1f - dryness else 0f
        at?.let { a -> val rx = (a.x - cx) / size; val ry = (ground - a.y) / size; when (step) {
            Step.RUB -> { for (s in spots) { val d = hypot(s[0] - rx, s[1] - ry); if (d < .22f) s[2] = (s[2] + dt * 1.5f * (1f - d / .22f)).coerceAtMost(1f) }; if (abs(rx) < .42f && ry in .10f..1.0f && foam.size < 90 && (clock * 60).toInt() % 2 == 0) foam += floatArrayOf(rx + (Random.nextFloat() - .5f) * .16f, ry + (Random.nextFloat() - .5f) * .16f, .035f + Random.nextFloat() * .055f, clock, Random.nextFloat()); if ((clock * 60).toInt() % 5 == 0) sparks.add(Sparks.Kind.BUBBLE, a.x, a.y, (Random.nextFloat() - .5f) * size * .5f, -size * (.25f + Random.nextFloat() * .3f), -1, size * (.015f + Random.nextFloat() * .025f), 1.6f, 0f, .5f); if (soundIn <= 0f) { soundIn = .20f; house.play(Fx.FOAM, .8f, .85f + Random.nextFloat() * .4f); house.feel(HapticEngine.Event.DRAG) }; if (progress > .93f) { step = Step.RINSE; house.play(Fx.SUCCESS); house.feel(HapticEngine.Event.SUCCESS); at = null } }
            Step.RINSE -> { val i = foam.iterator(); while (i.hasNext()) { val f = i.next(); if (abs(f[0] - rx) < .20f && f[1] < ry + .06f) { f[2] -= dt * .11f; f[1] -= dt * .30f; f[0] += (Random.nextFloat() - .5f) * dt * .3f; if (f[2] <= .012f || f[1] < 0f) i.remove() } }; for (k in 0..2) sparks.add(Sparks.Kind.DROP, a.x + (Random.nextFloat() - .5f) * size * .26f, a.y + size * .07f, (Random.nextFloat() - .5f) * size * .25f, size * 1.5f, 0xFF9BDcFF.toInt(), size * .014f, .42f, size * 2f); if (soundIn <= 0f) { soundIn = .52f; house.play(Fx.SPLASH, .55f, .9f + Random.nextFloat() * .2f); house.feel(HapticEngine.Event.DRAG) }; if (foam.isEmpty()) { step = Step.DRY; house.play(Fx.SUCCESS, 1f, 1.1f); house.feel(HapticEngine.Event.SUCCESS); at = null } }
            Step.DRY -> { if (abs(rx) < .5f && ry in 0f..1.1f) { dryness = (dryness + dt * .55f).coerceAtMost(1f); if (soundIn <= 0f) { soundIn = .28f; house.play(Fx.CARD, .5f, .7f); house.feel(HapticEngine.Event.SELECT) } }; if (dryness >= 1f) { step = Step.DONE; at = null; sparks.burst(Sparks.Kind.STAR, cx, ground - size * .5f, 26, size * 2.2f, 0xFFFFF0B0.toInt(), size * .04f, 1.1f, -90f, 360f, size, 1.4f); house.play(Fx.CELEBRATE); house.feel(HapticEngine.Event.CELEBRATE) } }
            Step.DONE -> {} } }
        if (step == Step.DONE) done += dt; me.update(dt); sparks.update(dt) }
    private fun room(p: Pen) = with(p) { rect(0f, 0f, w, h, Pen.down(0f, h, 0xFFCDEBF6.toInt(), 0xFFF2FBFF.toInt())); val t = h * .085f; for (r in 0..8) for (c in 0..(w / t).toInt()) rect(c * t + 1.5f, r * t + 1.5f, c * t + t - 1.5f, r * t + t - 1.5f, if ((r + c) % 7 == 0) 0x59A8DCEE else 0x40FFFFFF, t * .10f); with(w * .83f, h * .24f) { rect(-h * .13f, -h * .13f, h * .13f, h * .13f, 0xFFB98A5E.toInt(), h * .02f); rect(-h * .115f, -h * .115f, h * .115f, h * .115f, Pen.down(-h * .115f, h * .115f, 0xFF8FD0F6.toInt(), 0xFFE2F5FF.toInt()), h * .012f); line(0f, -h * .115f, 0f, h * .115f, h * .012f, 0xFFB98A5E.toInt()); line(-h * .115f, 0f, h * .115f, 0f, h * .012f, 0xFFB98A5E.toInt()) }; rect(0f, h * .765f, w, h, Pen.down(h * .765f, h, 0xFFE3C9A6.toInt(), 0xFFC9A67C.toInt())) }
    fun draw(p: Pen) = with(p) { room(this); val s = size; val tub = ground + s * .02f
        oval(cx, tub - s * .30f, s * .62f, s * .10f, 0xFFDCEBF4.toInt()); me.draw(this, cx, ground - s * .06f, s, shadow = false)
        for (f in foam) { val x = cx + f[0] * s; val y = ground - f[1] * s; val pop = back(((clock - f[3]) * 6f).coerceAtMost(1f)); val r = f[2] * s * pop * (1f + .05f * wave(clock, 1.3f, f[4])); dot(x, y + r * .12f, r, 0xFFC9E0EE.toInt()); dot(x, y, r * .95f, -1); dot(x - r * .3f, y - r * .34f, r * .24f, 0xFFEAF7FF.toInt()); arc(x, y, r * .6f, r * .6f, 20f, 80f, r * .09f, 0x669FC8E0) }
        shape(Pen.down(tub - s * .30f, tub + s * .16f, -1, 0xFFC4D6E4.toInt())) { moveTo(cx - s * .62f, tub - s * .28f); cubicTo(cx - s * .60f, tub + s * .10f, cx - s * .45f, tub + s * .15f, cx - s * .38f, tub + s * .15f); lineTo(cx + s * .38f, tub + s * .15f); cubicTo(cx + s * .45f, tub + s * .15f, cx + s * .60f, tub + s * .10f, cx + s * .62f, tub - s * .28f); quadTo(cx, tub - s * .16f, cx - s * .62f, tub - s * .28f); close() }; arc(cx, tub - s * .29f, s * .62f, s * .10f, 0f, 180f, s * .035f, -1); for (q in intArrayOf(-1, 1)) oval(cx + q * s * .33f, tub + s * .18f, s * .06f, s * .035f, 0xFFE0B25C.toInt()); oval(cx - s * .30f, tub - s * .08f, s * .16f, s * .05f, 0x80FFFFFF.toInt())
        with(cx + s * .42f, tub - s * .30f, wave(clock, 2.6f) * 5f) { oval(0f, 0f, s * .10f, s * .07f, 0xFFFFD34D.toInt()); dot(s * .06f, -s * .08f, s * .052f, 0xFFFFD34D.toInt()); shape(0xFFFF8A2E.toInt()) { moveTo(s * .10f, -s * .09f); lineTo(s * .15f, -s * .075f); lineTo(s * .10f, -s * .055f); close() }; dot(s * .075f, -s * .095f, s * .009f, 0xFF2A2438.toInt()) }
        sparks.draw(this)
        tools(this) }
    /** What the finger holds: a sponge, the shower, a towel. */
    fun tools(p: Pen) = with(p) { val s = size
        at?.let { a -> when (step) { Step.RUB -> with(a.x, a.y, wave(clock, .3f) * 14f) { rect(-s * .10f, -s * .065f, s * .10f, s * .065f, 0xFFFFC94D.toInt(), s * .03f); rect(-s * .10f, -s * .065f, s * .10f, -s * .01f, 0xFFFFE08A.toInt(), s * .03f); for (i in 0..5) dot(-s * .075f + i * s * .03f, s * .02f * (if (i % 2 == 0) 1 else -1), s * .009f, 0x66B07A10) }
            Step.RINSE -> with(a.x, a.y) { line(0f, -s * .02f, s * .22f, -s * .34f, s * .035f, 0xFFB9C6D4.toInt()); shape(Pen.down(-s * .06f, s * .06f, 0xFFF4F9FD.toInt(), 0xFFA9BACB.toInt())) { moveTo(-s * .14f, s * .05f); quadTo(-s * .12f, -s * .07f, 0f, -s * .07f); quadTo(s * .12f, -s * .07f, s * .14f, s * .05f); close() }; oval(0f, s * .05f, s * .14f, s * .022f, 0xFF8FA3B6.toInt()) }
            Step.DRY -> with(a.x, a.y, wave(clock, .35f) * 10f) { rect(-s * .16f, -s * .12f, s * .16f, s * .12f, Pen.down(-s * .12f, s * .12f, 0xFFFFB9CC.toInt(), 0xFFFF8FB0.toInt()), s * .035f); for (i in -1..1) rect(-s * .16f, i * s * .07f - s * .008f, s * .16f, i * s * .07f + s * .008f, 0x66FFFFFF) }; else -> {} } } }
}
@Composable internal fun BathPage(house: House, onClose: () -> Unit) = GamePage(house, "洗澡", onClose, purse = false, scroll = false) {
    val b = remember { Bath(house) }; val frame = remember { mutableIntStateOf(0) }; val pen = remember { Pen() }; val world = remember { BathWorld() }; house.fill(world, "onsen"); val flat = Engine3.broken; GameLoop(true, frame) { b.update(it); b.tell(world) }; var paid by remember { mutableStateOf(false) }; LaunchedEffect(b.step) { if (b.step == Bath.Step.DONE && !paid) { paid = true; house.care(BuddyMood.Care.HUG); delay(500); house.earn(house.change { BuddyGame.bath(it) }) } }
    Text(b.step.text, color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()); Live(frame) { Bar(b.progress, listOf(Color(0xFF7FE0FF), Color(0xFF4A8CFF)), Modifier.fillMaxWidth()) }
    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(30.dp)).onSizeChanged { b.w = it.width.toFloat(); b.h = it.height.toFloat() }.testTag("buddy-bath").pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(); b.at = d.position; while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; c.consume(); b.at = c.position }; b.at = null } }) { if (!flat) Stage(world, Modifier.matchParentSize()); Canvas(Modifier.matchParentSize()) { frame.intValue; if (flat) b.draw(pen(pen)) else b.tools(pen(pen)) } }
    if (b.step == Bath.Step.DONE) Act("好了", onClose, Modifier.fillMaxWidth())
}
/** Recomposes a small part a few times a second while a game runs (a bar, a number), never the page. */
@Composable internal fun Live(frame: MutableIntState, content: @Composable (Int) -> Unit) { var beat by remember { mutableIntStateOf(0) }; LaunchedEffect(Unit) { while (true) { delay(100); if (beat != frame.intValue) beat = frame.intValue } }; content(beat) }
